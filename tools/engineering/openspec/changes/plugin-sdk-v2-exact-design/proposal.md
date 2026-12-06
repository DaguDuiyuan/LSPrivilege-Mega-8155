## Why

The SDK-R1 implementation established usable Plugin/Module, Repository, Source, Operation, KSP, PluginSet and file-storage contracts. Its former Consumer bean/full-run-page and execution-lifecycle wording was superseded by the 2026-12-05 Host-owned AttackRun and bounded Session authority. This change keeps the implemented SDK foundation while ensuring its current API/spec references do not freeze that superseded business model.

## What Changes

- Retain Plugin/Content Module, dependency, ExtensionArea/ServiceContainer, Operation/KSP, Repository/Source, fixed PluginSet, native ownership and controlled file/lease responsibilities.
- Treat former `ghostlock.consumer` bean and full Consumer page references as SDK-R1 implementation/migration history, not the final AttackDefinition manifest or page contract. The exact contribution mapping remains in Host H6 exact mapping.
- Host owns AttackRun and bounded Session. Session Finished seals only its own attempt/resource facts; AttackRun retains per-session root/Payload/Finish/cleanup/carrier facts and publishes exactly one product terminal after deciding no successor will be created.
- A retry success may supersede a retryable business failure in the final projection but never erases prior facts. Unknown access cutoff or unsafe cleanup blocks successors and final success.
- Each carrier must prove the worker/plugin stop path can safely clean up and self-terminate, with an owner that can observe exit. Host loss requires that safe self-termination; an external owner may observe actual exit/death. Crash/death observation can prove cutoff while cleanup remains UNKNOWN/FAILED. Forced termination, if separately triggered, is abnormal, potentially unsafe and non-success; it does not prove cleanup safety or qualify a carrier as supported. Until cutoff is confirmed, keep Session Cleaning and retain resource/file/PluginSet leases and slot isolation.
- The current H5 `method(Q)` path has no reachable plugin-side DecisionRequest entry. DecisionRequest/Response remain target messages on the existing per-Session Transport, but this plugin-side initiation mapping is a separate exact blocker and `NOT_RUN`; no API or second Operation parameter is implied.
- App UID, Shizuku and Desktop proofs remain exact-mapping gates; missing proof is an exact blocker and `NOT_RUN`. Host restart treats old attempts as UNKNOWN history without Session recovery, snapshot reconciliation, reconnect or replay.

## Impact

This proposal aligns the SDK's current requirements with the Host authority change; it does not reopen or alter the closed SDK-R1 approval, establish AttackDefinition's final schema, or authorize production source changes.
