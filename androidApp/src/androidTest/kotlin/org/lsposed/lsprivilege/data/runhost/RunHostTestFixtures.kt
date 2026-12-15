package org.lsposed.lsprivilege.data.runhost

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.system.Os
import org.json.JSONObject
import org.lsposed.lsprivilege.core.runhost.RunHostArtifactKind
import org.lsposed.lsprivilege.run.RunHostRequest
import org.lsposed.lsprivilege.run.RunInputArtifactParcel
import java.io.Closeable
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess

/** Public-AIDL fixture built from the packaged immutable Diagnose asset and one read-only profile file. */
internal class RunHostRequestFixture private constructor(
    val request: RunHostRequest,
    private val profile: File,
    private val archive: File,
) : Closeable {
    override fun close() {
        runCatching { request.pluginArchiveFd.close() }
        request.artifacts.forEach { artifact -> runCatching { artifact.fd.close() } }
        profile.delete()
        archive.delete()
    }

    companion object {
        fun create(context: Context): RunHostRequestFixture {
            val runId = UUID.randomUUID().toString().replace("-", "")
            val index = context.assets.open("lsprivilege-plugins/builtin-index.json").bufferedReader().use {
                JSONObject(it.readText())
            }
            val assetPath = index.getJSONArray("records").getJSONObject(0).getString("assetPath")
            val archive = File(context.cacheDir, "$runId.glplugin.zip")
            context.assets.open(assetPath).use { input ->
                archive.outputStream().use(input::copyTo)
            }
            val profile = File(context.cacheDir, "$runId-profile-v3.json")
            val bytes = "{\"backend_key\":\"DIAGNOSE\",\"schema_version\":3}\n"
                .toByteArray(Charsets.UTF_8)
            profile.writeBytes(bytes)
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString(separator = "") { byte ->
                    (byte.toInt() and 0xff).toString(16).padStart(2, '0')
                }
            val artifact = RunInputArtifactParcel().also { parcel ->
                parcel.logicalId = "profile"
                parcel.kind = RunHostArtifactKind.PROFILE.wireValue
                parcel.byteCount = bytes.size.toLong()
                parcel.sha256 = digest
                parcel.fd = ParcelFileDescriptor.open(profile, ParcelFileDescriptor.MODE_READ_ONLY)
            }
            val request = RunHostRequest().also { parcel ->
                parcel.runId = runId
                parcel.generation = 1L
                parcel.backendKey = "DIAGNOSE"
                parcel.pluginArchiveFd = ParcelFileDescriptor.open(archive, ParcelFileDescriptor.MODE_READ_ONLY)
                parcel.profileArtifactId = "profile"
                parcel.payloadItems = emptyList()
                parcel.finishItems = emptyList()
                parcel.artifacts = listOf(artifact)
            }
            return RunHostRequestFixture(request, profile, archive)
        }
    }
}

/** Narrow device-test probe for one-shot process identity and death. */
internal object RunHostProcessProbe {
    /** Returns the sole live one-shot UserService PID before plugin preparation starts. */
    fun captureShizukuRunHostPid(context: Context): Int {
        val result = runShizuku(
            arrayOf(
                "/system/bin/sh",
                "-c",
                FIND_RUNHOST_PID_SCRIPT,
                "lsprivilege-runhost-pid",
                context.packageName + ":rh",
            ),
        )
        require(result.exitCode == 0) {
            "Shizuku PID probe failed: exit=${result.exitCode}; stderr=${result.stderr.take(256)}"
        }
        val lines = result.stdout.lineSequence().filter(String::isNotBlank).toList()
        require(lines.size == 1) { "Shizuku PID probe returned ${lines.size} lines" }
        return lines.single().toInt().also { pid -> require(pid > 0) }
    }

    /** Waits briefly for the already-observed App-UID process to leave `/proc`. */
    fun awaitAppProcessGone(pid: Int): Boolean = awaitProcessGone {
        !File("/proc/$pid").exists()
    }

    /** Waits briefly for the already-observed shell-UID process to leave `/proc`. */
    fun awaitShizukuProcessGone(pid: Int): Boolean = awaitProcessGone {
        runCatching {
            runShizuku(
                arrayOf(
                    "/system/bin/sh",
                    "-c",
                    PID_GONE_SCRIPT,
                    "lsprivilege-runhost-pid-gone",
                    pid.toString(),
                ),
            ).exitCode == 0
        }.getOrDefault(false)
    }

    private inline fun awaitProcessGone(predicate: () -> Boolean): Boolean {
        val deadline = SystemClock.elapsedRealtime() + PROCESS_GONE_TIMEOUT_MS
        do {
            if (predicate()) return true
            SystemClock.sleep(PROCESS_GONE_POLL_MS)
        } while (SystemClock.elapsedRealtime() < deadline)
        return predicate()
    }

    /** Executes one bounded shell probe through the already-authorized Shizuku service. */
    private fun runShizuku(command: Array<String>): ShellProbeResult {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        ).apply { isAccessible = true }
        val process = method.invoke(null, command, null, null) as ShizukuRemoteProcess
        val exitCode = awaitShizukuProcess(process)
        return ShellProbeResult(
            exitCode = exitCode,
            stdout = process.inputStream.bufferedReader().use { it.readText() },
            stderr = process.errorStream.bufferedReader().use { it.readText() },
        )
    }

    private fun awaitShizukuProcess(process: ShizukuRemoteProcess): Int {
        val deadline = SystemClock.elapsedRealtime() + TimeUnit.SECONDS.toMillis(PROBE_TIMEOUT_SECONDS)
        do {
            try {
                return process.exitValue()
            } catch (problem: IllegalArgumentException) {
                if (problem.message != SHIZUKU_PROCESS_RUNNING_MESSAGE) throw problem
            } catch (_: IllegalThreadStateException) {
                // java.lang.Process uses this exception for the same still-running state.
            }
            SystemClock.sleep(PROCESS_GONE_POLL_MS)
        } while (SystemClock.elapsedRealtime() < deadline)
        process.destroyForcibly()
        error("Shizuku shell probe timed out")
    }

    private data class ShellProbeResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
    )

    private const val PROCESS_GONE_TIMEOUT_MS = 3_000L
    private const val PROCESS_GONE_POLL_MS = 50L
    private const val PROBE_TIMEOUT_SECONDS = 3L
    private const val SHIZUKU_PROCESS_RUNNING_MESSAGE = "process hasn't exited"
    private const val PID_GONE_SCRIPT = "[ ! -e \"/proc/\$1\" ]"

    private val FIND_RUNHOST_PID_SCRIPT = listOf(
        "set -eu",
        "expected=\$1",
        "found=",
        "for cmdline in /proc/[0-9]*/cmdline; do",
        "  [ -r \"\$cmdline\" ] || continue",
        "  command=\$(tr '\\000' '\\n' < \"\$cmdline\" | head -n 1)",
        "  case \"\$command\" in",
        "    \"\$expected\"*) ;;",
        "    *) continue ;;",
        "  esac",
        "  [ -z \"\$found\" ] || exit 3",
        "  found=\${cmdline#/proc/}",
        "  found=\${found%/cmdline}",
        "done",
        "[ -n \"\$found\" ] || exit 4",
        "printf '%s\\n' \"\$found\"",
    ).joinToString("\n")
}
