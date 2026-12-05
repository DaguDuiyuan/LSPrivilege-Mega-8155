## Why

The SDK-R1 implementation established usable Plugin/Module, Repository, Source, Operation, KSP, PluginSet and file-storage contracts. Its former Consumer bean/full-run-page and execution-lifecycle wording was superseded by the 2026-12-05 Host-owned AttackRun and bounded Session authority. This change keeps the implemented SDK foundation while ensuring its current API/spec references do not freeze that superseded business model.

## What Changes

- Retain Plugin/Content Module, dependency, ExtensionArea/ServiceContainer, Operation/KSP, Repository/Source, fixed PluginSet, native ownership and controlled file/lease responsibilities.
- Treat former `ghostlock.consumer` bean and full Consumer page references as SDK-R1 implementation/migration history, not the final AttackDefinition manifest or page contract. The exact contribution mapping remains in Host H6 exact mapping.
- Host owns AttackRun and bounded Session. Session Finished seals only its own attempt/resource facts; AttackRun retains per-session root/Payload/Finish/cleanup/carrier facts and publishes exactly one product terminal after deciding no successor will be created.
- A retry success may supersede a retryable business failure in the final projection but never erases prior facts. Unknown access cutoff or unsafe cleanup blocks successors and final success.
- Each carrier must prove a surviving owner can allow natural worker termination or authoritatively terminate and observe death. Host loss requires worker self-termination or external-owner termination. Until cutoff is confirmed, keep Session Cleaning and retain resource/file/PluginSet leases and slot isolation.
- App UID, Shizuku and Desktop proofs remain exact-mapping gates; missing proof is an exact blocker and `NOT_RUN`. Host restart treats old attempts as UNKNOWN history without Session recovery, snapshot reconciliation, reconnect or replay.

## Impact

This proposal aligns the SDK's current requirements with the Host authority change; it does not reopen or alter the closed SDK-R1 approval, establish AttackDefinition's final schema, or authorize production source changes.
