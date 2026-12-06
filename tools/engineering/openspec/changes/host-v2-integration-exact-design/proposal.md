## Why

Host v2 must consume the 2026-12-06 approved SDK contraction without retaining superseded Consumer, aggregate exact-content identity, public Host SPI, cleanup-fact/result rewriting, recovery/slot-fence or Desktop-gate contracts. Existing Host storage, PluginSet, Operation and logging assets remain useful but are implementation details behind the contracted SDK.

## What Changes

- Host composes ordinary AttackDefinition UI around one complete Q and owns source flow, Run, AttackRun, outer retry, bounded Session and product terminal.
- Host invokes the ordinary root `method(Q): OperationOutcome<R>` through Generated SPI. Custom direct calls remain ordinary and do not create AttackRun.
- Host keeps Registry, dynamic/wire value, binder/dispatcher wiring, frozen resources, physical storage, Session and transport internal.
- Host runtime cleanup is best-effort/logged and never rewrites a received OperationOutcome. Remove RunCleanupFact, cleanup RPC/assertion/verdict and cleanup-success product cohorts.
- Remove aggregate semantic content identity while retaining per-file sha256 integrity.
- Worker-local Host-loss detection, conservative Stop, reachable plugin cleanup and self-exit remain an Android target. Host recovery, restart slot fence, external death owner, force-kill, Desktop/Windows carrier implementation are outside the current target.
- `diagnostic-v1` remains production until the revised Android path and applicable gates are actually implemented and verified.

## Impact

This design-only update changes only Host consumer boundaries. It authorizes no production source, AIDL cutover, 3B-3 changes, carrier implementation, AVD, Desktop or device success evidence.
