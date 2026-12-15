#!/bin/sh
# External emulator-only host-death gate. Runtime execution is opt-in and never a device test.
set -eu

field() { sed -n "s/^$2=//p" "$1" | sed -n '1p'; }
valid_pid() {
  case "$1" in ''|*[!0-9]*) return 1;; esac
  [ "$1" -gt 1 ]
}
valid_run_id() {
  [ "${#1}" -eq 32 ] || return 1
  case "$1" in *[!a-f0-9]*) return 1;; esac
}
valid_test_identity() {
  pid=$1 worker=$2 uid=$3 expected_uid=$4 cmdline=$5 target=$6 test=$7
  valid_pid "$pid" && [ "$pid" != "$worker" ] && [ "$uid" = "$expected_uid" ] || return 1
  [ "$cmdline" = "$target" ] || [ "$cmdline" = "$test" ]
}
valid_worker_identity() {
  pid=$1 uid=$2 expected_uid=$3 cmdline=$4 target=$5
  valid_pid "$pid" && [ "$uid" = "$expected_uid" ] && [ "$cmdline" = "$target:flowhost" ]
}

if [ "${1:-}" = "--self-test" ]; then
  fixture=$(mktemp "${TMPDIR:-/tmp}/lsprivilege-gate-marker.XXXXXX")
  trap 'rm -f "$fixture"' EXIT HUP INT TERM
  cat >"$fixture" <<'MARKER'
nonce=0123456789abcdef
state=STAGED
runId=0123456789abcdef0123456789abcdef
testPid=1234
workerPid=2345
targetPackage=org.lsposed.lsprivilege
testPackage=org.lsposed.lsprivilege.test
targetUid=10123
testUid=10123
testCmdline=org.lsposed.lsprivilege
MARKER
  [ "$(field "$fixture" nonce)" = 0123456789abcdef ]
  valid_run_id "$(field "$fixture" runId)"
  valid_test_identity "$(field "$fixture" testPid)" "$(field "$fixture" workerPid)" \
    "$(field "$fixture" testUid)" "$(field "$fixture" targetUid)" "$(field "$fixture" testCmdline)" \
    "$(field "$fixture" targetPackage)" "$(field "$fixture" testPackage)"
  valid_worker_identity "$(field "$fixture" workerPid)" 10123 10123 org.lsposed.lsprivilege:flowhost org.lsposed.lsprivilege
  if valid_test_identity 1 2345 10123 10123 org.lsposed.lsprivilege org.lsposed.lsprivilege org.lsposed.lsprivilege.test; then exit 1; fi
  if valid_test_identity 1234 1234 10123 10123 org.lsposed.lsprivilege org.lsposed.lsprivilege org.lsposed.lsprivilege.test; then exit 1; fi
  if valid_test_identity 1234 2345 10124 10123 org.lsposed.lsprivilege org.lsposed.lsprivilege org.lsposed.lsprivilege.test; then exit 1; fi
  if valid_worker_identity 2345 10123 10123 org.lsposed.lsprivilege org.lsposed.lsprivilege; then exit 1; fi
  echo "HOST_DEATH_GATE_SELF_TEST=PASS pidParsing=PASS uidAndCmdlineChecks=PASS"
  exit 0
fi

serial=${ANDROID_SERIAL:?set ANDROID_SERIAL to an AVD serial}
nonce=${LSPRIVILEGE_HOST_DEATH_NONCE:?set a fresh 16-80 character nonce}
target_package=${LSPRIVILEGE_TARGET_PACKAGE:?set the target application package}
test_package=${LSPRIVILEGE_TEST_PACKAGE:?set the instrumentation test package}
case "$serial" in emulator-*) ;; *) echo "refusing non-emulator serial: $serial" >&2; exit 2;; esac
case "$nonce" in *[!A-Za-z0-9_-]*|'') echo "invalid nonce" >&2; exit 2;; esac
[ "${#nonce}" -ge 16 ] && [ "${#nonce}" -le 80 ] || { echo "invalid nonce length" >&2; exit 2; }
case "$target_package:$test_package" in *[!A-Za-z0-9._:]*|:*|*:) echo "invalid package arguments" >&2; exit 2;; esac
runner=androidx.test.runner.AndroidJUnitRunner
test_class=org.lsposed.lsprivilege.data.runhost.CompositeExecutionInstrumentationTest
normal_method=normalLoadedProfileUsesOneCompositeExecutionAndClosesFreshHost
stage_method=stageHostDeathEvidenceForExternalGateOnly
timeout_seconds=${LSPRIVILEGE_HOST_DEATH_TIMEOUT_SECONDS:-90}
temp_dir=$(mktemp -d "${TMPDIR:-/tmp}/lsprivilege-host-death.XXXXXX")
stage_client_pid=
normal_client_pid=
test_pid=
worker_pid=
normal_test_pid=
normal_worker_pid=
normal_test_uid=
normal_test_cmdline=
stage_started=0
gate_passed=0
emulator_verified=0

getprop() { adb -s "$serial" shell getprop "$1" | tr -d '\r'; }
remote_exists() { adb -s "$serial" shell run-as "$target_package" test -e "/proc/$1"; }
remote_status() { adb -s "$serial" shell run-as "$target_package" cat "/proc/$1/status" 2>/dev/null; }
remote_uid() { remote_status "$1" | awk '/^Uid:/ { print $2; exit }'; }
remote_cmdline() { adb -s "$serial" shell run-as "$target_package" cat "/proc/$1/cmdline" 2>/dev/null | tr -d '\000\r'; }
remote_target_uid() { adb -s "$serial" shell run-as "$target_package" id -u 2>/dev/null | tr -d '\r'; }
remote_kill() { adb -s "$serial" shell run-as "$target_package" kill -9 "$1"; }

verify_test_process() {
  candidate=$1 worker=$2 recorded_uid=$3 recorded_cmdline=$4
  valid_pid "$candidate" || return 1
  [ "$candidate" != "$worker" ] || return 1
  actual_uid=$(remote_uid "$candidate") || return 1
  actual_cmdline=$(remote_cmdline "$candidate") || return 1
  valid_test_identity "$candidate" "$worker" "$actual_uid" "$target_uid" "$actual_cmdline" "$target_package" "$test_package" || return 1
  [ "$recorded_uid" = "$actual_uid" ] && [ "$recorded_cmdline" = "$actual_cmdline" ]
}
verify_worker_process() {
  candidate=$1
  valid_pid "$candidate" || return 1
  actual_uid=$(remote_uid "$candidate") || return 1
  actual_cmdline=$(remote_cmdline "$candidate") || return 1
  valid_worker_identity "$candidate" "$actual_uid" "$target_uid" "$actual_cmdline" "$target_package"
}

wait_for_absence() {
  candidate=$1 description=$2 limit=${3:-$timeout_seconds}
  elapsed=0
  while [ "$elapsed" -lt "$limit" ]; do
    if ! remote_exists "$candidate"; then return 0; fi
    sleep 1
    elapsed=$((elapsed + 1))
  done
  echo "timeout waiting for $description" >&2
  return 1
}

cleanup() {
  result=$?
  trap - EXIT HUP INT TERM
  if [ "$gate_passed" -ne 1 ] && [ "$emulator_verified" -eq 1 ]; then
    if [ -f "$temp_dir/marker" ]; then
      [ -n "$test_pid" ] || test_pid=$(field "$temp_dir/marker" testPid)
      [ -n "$worker_pid" ] || worker_pid=$(field "$temp_dir/marker" workerPid)
      [ -n "$test_uid" ] || test_uid=$(field "$temp_dir/marker" testUid)
      [ -n "$test_cmdline" ] || test_cmdline=$(field "$temp_dir/marker" testCmdline)
    fi
    if [ -f "$temp_dir/normal-marker" ]; then
      [ -n "$normal_test_pid" ] || normal_test_pid=$(field "$temp_dir/normal-marker" testPid)
      [ -n "$normal_worker_pid" ] || normal_worker_pid=$(field "$temp_dir/normal-marker" workerPid)
      [ -n "$normal_test_uid" ] || normal_test_uid=$(field "$temp_dir/normal-marker" testUid)
      [ -n "$normal_test_cmdline" ] || normal_test_cmdline=$(field "$temp_dir/normal-marker" testCmdline)
    fi
    echo "HOST_DEATH_GATE=FAIL remote cleanup started" >&2
    if [ -n "$normal_test_pid" ]; then
      if verify_test_process "$normal_test_pid" "$normal_worker_pid" "$normal_test_uid" "$normal_test_cmdline"; then
        remote_kill "$normal_test_pid" >/dev/null 2>&1 || true
      else
        adb -s "$serial" shell am force-stop "$test_package" >/dev/null 2>&1 || true
      fi
    elif [ -n "$normal_client_pid" ]; then
      adb -s "$serial" shell am force-stop "$test_package" >/dev/null 2>&1 || true
    fi
    if [ -n "$test_pid" ]; then
      if verify_test_process "$test_pid" "$worker_pid" "$test_uid" "$test_cmdline"; then
        remote_kill "$test_pid" >/dev/null 2>&1 || true
      else
        adb -s "$serial" shell am force-stop "$test_package" >/dev/null 2>&1 || true
      fi
    fi
    for candidate in "$normal_worker_pid" "$worker_pid"; do
      valid_pid "$candidate" || continue
      if verify_worker_process "$candidate"; then
        if ! wait_for_absence "$candidate" "worker cleanup PID $candidate" 10; then
          # This is failure cleanup on a verified emulator only; it can never produce gate PASS.
          remote_kill "$candidate" >/dev/null 2>&1 || true
          adb -s "$serial" shell am force-stop "$target_package" >/dev/null 2>&1 || true
          echo "HOST_DEATH_GATE=FAIL forced cleanup of worker PID $candidate" >&2
        fi
      fi
    done
    if [ "$stage_started" -eq 1 ] && [ -z "$test_pid" ]; then
      adb -s "$serial" shell am force-stop "$test_package" >/dev/null 2>&1 || true
    fi
  fi
  if [ -n "$stage_client_pid" ]; then kill "$stage_client_pid" 2>/dev/null || true; wait "$stage_client_pid" 2>/dev/null || true; fi
  if [ -n "$normal_client_pid" ]; then kill "$normal_client_pid" 2>/dev/null || true; wait "$normal_client_pid" 2>/dev/null || true; fi
  rm -rf "$temp_dir"
  [ "$gate_passed" -eq 1 ] || result=1
  exit "$result"
}
trap cleanup EXIT
trap 'exit 130' HUP INT TERM

qemu=$(getprop ro.kernel.qemu)
hardware=$(getprop ro.hardware)
[ "$qemu" = 1 ] || { echo "refusing target: ro.kernel.qemu=$qemu" >&2; exit 2; }
case "$hardware" in ranchu|goldfish|qemu|ranchu64) ;; *) echo "refusing target: ro.hardware=$hardware" >&2; exit 2;; esac
emulator_verified=1
target_uid=$(remote_target_uid)
valid_pid "$target_uid" || { echo "cannot resolve target package UID" >&2; exit 1; }

marker="host-death-gate-$nonce.marker"
normal_marker="host-death-gate-$nonce-normal.marker"
adb -s "$serial" shell run-as "$target_package" rm -f "no_backup/$marker" "no_backup/$normal_marker"
adb -s "$serial" logcat -c
adb -s "$serial" shell am instrument -w \
  -e lsprivilege.host.deathGate true -e lsprivilege.host.deathGateNonce "$nonce" \
  -e class "$test_class#$stage_method" "$test_package/$runner" >"$temp_dir/stage.out" 2>&1 &
stage_client_pid=$!
stage_started=1

read_stage_marker() {
  adb -s "$serial" shell run-as "$target_package" cat "no_backup/$marker" >"$temp_dir/marker" 2>/dev/null || return 1
  [ "$(field "$temp_dir/marker" nonce)" = "$nonce" ] || return 1
  [ "$(field "$temp_dir/marker" targetPackage)" = "$target_package" ] || return 1
  [ "$(field "$temp_dir/marker" testPackage)" = "$test_package" ] || return 1
  run_id=$(field "$temp_dir/marker" runId)
  test_pid=$(field "$temp_dir/marker" testPid)
  worker_pid=$(field "$temp_dir/marker" workerPid)
  test_uid=$(field "$temp_dir/marker" testUid)
  marker_target_uid=$(field "$temp_dir/marker" targetUid)
  test_cmdline=$(field "$temp_dir/marker" testCmdline)
  valid_run_id "$run_id" && valid_pid "$test_pid" || return 1
  [ "$marker_target_uid" = "$target_uid" ] || return 1
  verify_test_process "$test_pid" "$worker_pid" "$test_uid" "$test_cmdline" || return 1
  [ "$(field "$temp_dir/marker" state)" = STAGED ] || return 1
  valid_pid "$worker_pid" || return 1
  verify_worker_process "$worker_pid"
}
wait_until_stage_marker() {
  elapsed=0
  while [ "$elapsed" -lt "$timeout_seconds" ]; do
    if read_stage_marker; then return 0; fi
    if ! kill -0 "$stage_client_pid" 2>/dev/null; then
      cat "$temp_dir/stage.out" >&2
      echo "staging instrumentation exited before STAGED" >&2
      return 1
    fi
    sleep 1
    elapsed=$((elapsed + 1))
  done
  echo "timeout waiting for fresh nonce-scoped STAGED marker" >&2
  return 1
}
wait_until_stage_marker
[ "$test_pid" != "$worker_pid" ] || { echo "stage PID equals worker PID" >&2; exit 1; }

# The checked process is the target-UID instrumentation process; signal it via run-as target package.
verify_test_process "$test_pid" "$worker_pid" "$test_uid" "$test_cmdline"
remote_kill "$test_pid"
elapsed=0
while kill -0 "$stage_client_pid" 2>/dev/null && [ "$elapsed" -lt "$timeout_seconds" ]; do sleep 1; elapsed=$((elapsed + 1)); done
if kill -0 "$stage_client_pid" 2>/dev/null; then kill "$stage_client_pid" 2>/dev/null || true; fi
wait "$stage_client_pid" 2>/dev/null || true
stage_client_pid=
wait_for_absence "$test_pid" "staged instrumentation PID absence"
test_pid=

log_has() {
  adb -s "$serial" logcat -d -s LSPrivilegeHostFixture:I '*:S' |
    grep -F "runId=$run_id pid=$worker_pid" | grep -F "$1" >/dev/null
}
wait_until_log() {
  marker_text=$1 elapsed=0
  while [ "$elapsed" -lt "$timeout_seconds" ]; do
    if log_has "$marker_text"; then return 0; fi
    sleep 1
    elapsed=$((elapsed + 1))
  done
  echo "timeout waiting for $marker_text from runId=$run_id workerPid=$worker_pid" >&2
  return 1
}
wait_until_log STOP_HANDLER_ENTERED
wait_until_log RUN_SERVICE_CLOSED
wait_for_absence "$worker_pid" "staged worker PID absence"
worker_pid=

adb -s "$serial" logcat -c
adb -s "$serial" shell am instrument -w \
  -e lsprivilege.host.deathGateNonce "$nonce" \
  -e class "$test_class#$normal_method" "$test_package/$runner" >"$temp_dir/normal.out" 2>&1 &
normal_client_pid=$!
elapsed=0
while kill -0 "$normal_client_pid" 2>/dev/null && [ "$elapsed" -lt "$timeout_seconds" ]; do
  if adb -s "$serial" shell run-as "$target_package" cat "no_backup/$normal_marker" >"$temp_dir/normal-marker" 2>/dev/null; then
    if [ "$(field "$temp_dir/normal-marker" nonce)" = "$nonce" ]; then
      normal_test_pid=$(field "$temp_dir/normal-marker" testPid)
      normal_worker_pid=$(field "$temp_dir/normal-marker" workerPid)
      normal_test_uid=$(field "$temp_dir/normal-marker" testUid)
      normal_test_cmdline=$(field "$temp_dir/normal-marker" testCmdline)
    fi
  fi
  sleep 1
  elapsed=$((elapsed + 1))
done
if kill -0 "$normal_client_pid" 2>/dev/null; then
  echo "fresh normal instrumentation timed out" >&2
  exit 1
fi
if ! wait "$normal_client_pid"; then cat "$temp_dir/normal.out" >&2; exit 1; fi
normal_client_pid=
grep -F 'OK (1 test)' "$temp_dir/normal.out" >/dev/null || { cat "$temp_dir/normal.out" >&2; echo "fresh exact normal test did not report PASS" >&2; exit 1; }
adb -s "$serial" shell run-as "$target_package" cat "no_backup/$normal_marker" >"$temp_dir/normal-marker"
[ "$(field "$temp_dir/normal-marker" nonce)" = "$nonce" ]
[ "$(field "$temp_dir/normal-marker" state)" = NORMAL_PASS ]
normal_run_id=$(field "$temp_dir/normal-marker" runId)
normal_test_pid=$(field "$temp_dir/normal-marker" testPid)
normal_worker_pid=$(field "$temp_dir/normal-marker" workerPid)
normal_test_uid=$(field "$temp_dir/normal-marker" testUid)
normal_test_cmdline=$(field "$temp_dir/normal-marker" testCmdline)
normal_target_uid=$(field "$temp_dir/normal-marker" targetUid)
[ "$normal_target_uid" = "$target_uid" ]
valid_test_identity "$normal_test_pid" "$normal_worker_pid" "$normal_test_uid" "$target_uid" \
  "$normal_test_cmdline" "$target_package" "$test_package"
valid_run_id "$normal_run_id" && valid_pid "$normal_test_pid" && valid_pid "$normal_worker_pid"
echo "HOST_DEATH_GATE=PASS nonce=$nonce runId=$run_id workerPid=$worker_pid freshRunId=$normal_run_id freshNormal=PASS"
gate_passed=1
