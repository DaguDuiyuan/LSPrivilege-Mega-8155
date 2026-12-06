## Why

H6's former universal Consumer/full-run-page, RunTransport/StartedAck, worker terminal snapshot and startup/reboot-reconcile model was superseded by the 2026-12-05 Host-owned AttackRun and bounded RunHost Session direction. The existing Host/SDK foundation remains useful, but the run authority and lifecycle contracts need exact alignment before production wiring.

## What Changes

- Preserve Repository, Source, Operation, fixed PluginSet, controlled file storage/leases and logging contracts as independent valid responsibilities.
- Host owns AttackRun, Payload/Finish, stop/retry policy, per-attempt fact history, cleanup and exactly one product terminal.
- A Session's Finished seals only its attempt/resource facts. AttackRun publishes product terminal only after deciding no successor Session will be created; retry success may supersede retryable business failure in the final projection without erasing history.
- Product `SUCCESS` requires one selected complete same-attempt/session cohort containing that attempt's root, required Payload, Finish, cleanup and carrier cutoff facts. Earlier-attempt fragments cannot fill later gaps; cross-attempt composition requires a separately approved explicit protocol.
- Every carrier must prove worker/plugin safe cleanup followed by worker self-termination, with an owner that can observe exit. On Host loss the worker self-terminates through its safe stop path; external owners observe actual exit/death only. Crash/death observation leaves cleanup UNKNOWN/FAILED. Forced termination, if separately triggered, is abnormal, potentially unsafe and non-success; it does not prove cleanup safety or carrier support. No reconnect or restart recovery.
- Session reaches Finished only after access cutoff is confirmed and cleanup disposition is sealed; that disposition may be success, failed, unknown or unreachable. Until cutoff is confirmed, Session remains Cleaning and retains resources/file/PluginSet leases/slot. A non-safe cleanup disposition still blocks successor and product `SUCCESS`.
- App UID, Shizuku and Desktop owner/cutoff proofs are exact-mapping gates. A carrier without proof is a later exact blocker and remains `NOT_RUN`; no current implementation is claimed.
- Host restart attributes old RunAttempt conservatively as UNKNOWN history and never adopts, resumes or reconciles an old Session.
- A possibly live old worker fences a distinct AttackRun from the same carrier/domain/resource slot until worker death and old-slot isolation release are proven; this safety admission fence is not Session recovery/reconcile. Unproven slots remain blocked/`NOT_RUN`.
- Diagnose remains behind an atomic production cutover; `diagnostic-v1` remains the sole production runtime until all applicable mappings and gates pass.

## Impact

The change is design-only. The design and affected OpenSpec requirements, SDK/architecture references, target UML and Beads notes must agree on these contracts. It authorizes no production source, AIDL cutover, carrier implementation, AVD or device success evidence.
