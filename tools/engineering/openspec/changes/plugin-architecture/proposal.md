## Why

The approved Plugin/Module/Dependency/Extension/Service foundation remains the architecture baseline. Its former Tool/Middleware/Consumer runtime-role model and H6 Consumer-owned full page/RunTransport/snapshot/restart-reconcile target no longer describe current authority. The current target uses ordinary plugin contributions and a Host-owned AttackRun with bounded Sessions.

## What Changes

- Preserve trusted plugin installation, fixed PluginSet, Repository/Source/Operation, KSP, native ownership, file lease and logging contracts.
- Treat Tool, Source/Repository and AttackDefinition as ordinary contributions; no universal Consumer runtime/page owner or new definition registry is implied.
- Host owns AttackRun, frozen Payload/Finish, retry/stop, cleanup, per-attempt facts and one product terminal. A Session Finished seals only that attempt's facts.
- AttackRun publishes its product terminal exactly once after deciding no successor will be created. Retry success may supersede retryable business failure in the final projection but cannot erase attempt history.
- Product `SUCCESS` must use one complete successful attempt/session cohort with same-attempt root, required Payload, Finish, cleanup and carrier cutoff facts; earlier fragments cannot fill a later attempt's gap. Cross-attempt composition requires a separately approved explicit protocol.
- Every platform must prove worker/plugin safe cleanup followed by worker self-termination and owner-observed exit. On Host loss the worker self-terminates through its safe stop path; external owners observe actual exit/death only. Crash/death observation leaves cleanup UNKNOWN/FAILED. Forced termination, if separately triggered, is abnormal, potentially unsafe and non-success; it does not prove cleanup safety or carrier support. No reconnect or old-Session recovery.
- Until access cutoff is confirmed, Session remains Cleaning and retains resources, file/PluginSet leases and slot isolation; no resource release, successor or final success.
- App UID, Shizuku and Desktop owner/cutoff proofs remain exact-mapping gates; unproven capability remains an exact blocker/`NOT_RUN`.
- Host restart maps old RunAttempt only to conservative UNKNOWN history and never adopts/resumes/reconciles an old Session. Diagnose remains behind the atomic production cutover.
- If an old worker may remain active, a distinct AttackRun is fenced from its same carrier/domain/resource slot until worker death and isolation release are proven; this safety admission fence is not old-Session recovery. An unproven slot remains blocked/`NOT_RUN`.

## Impact

This proposal preserves prior Plugin/Module approvals and aligns current specs/design with the revised H6 direction. AttackDefinition's final schema remains open for exact mapping. This design delta authorizes no production source changes or device/carrier evidence.
