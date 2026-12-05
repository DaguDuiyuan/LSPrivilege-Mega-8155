## Why

The approved Plugin/Module/Dependency/Extension/Service foundation remains the architecture baseline. Its former Tool/Middleware/Consumer runtime-role model and H6 Consumer-owned full page/RunTransport/snapshot/restart-reconcile target no longer describe current authority. The current target uses ordinary plugin contributions and a Host-owned AttackRun with bounded Sessions.

## What Changes

- Preserve trusted plugin installation, fixed PluginSet, Repository/Source/Operation, KSP, native ownership, file lease and logging contracts.
- Treat Tool, Source/Repository and AttackDefinition as ordinary contributions; no universal Consumer runtime/page owner or new definition registry is implied.
- Host owns AttackRun, frozen Payload/Finish, retry/stop, cleanup, per-attempt facts and one product terminal. A Session Finished seals only that attempt's facts.
- AttackRun publishes its product terminal exactly once after deciding no successor will be created. Retry success may supersede retryable business failure in the final projection but cannot erase attempt history.
- Every platform must prove a living owner that permits natural worker termination or authoritative termination with observed death. On Host loss the worker self-terminates or an external owner terminates it; no reconnect or old-Session recovery.
- Until access cutoff is confirmed, Session remains Cleaning and retains resources, file/PluginSet leases and slot isolation; no resource release, successor or final success.
- App UID, Shizuku and Desktop owner/cutoff proofs remain exact-mapping gates; unproven capability remains an exact blocker/`NOT_RUN`.
- Host restart maps old RunAttempt only to conservative UNKNOWN history and never adopts/resumes/reconciles an old Session. Diagnose remains behind the atomic production cutover.

## Impact

This proposal preserves prior Plugin/Module approvals and aligns current specs/design with the revised H6 direction. AttackDefinition's final schema remains open for exact mapping. This design delta authorizes no production source changes or device/carrier evidence.
