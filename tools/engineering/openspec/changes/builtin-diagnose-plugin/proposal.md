## Why

The first real bundled Diagnose v2 vertical now connects packaging, installer, exact Attack, Host UI, ResourceLibrary, App UID Container and final result. Its Android product composition still names Diagnose in bootstrap, binding storage and run-panel APIs, and its Provider lives in the same package. That proves one product path but not a reusable Host or cross-plugin contribution.

## What Changes

- Reopen this existing change as the current authority for a real `bundled-plugins/diagnose` API-v2 product plugin. Preserve the v1 lineage only as history; no v1 entry point, package shape, wire field, semantic content root, special loader or compatibility facade returns.
- Deliver one coherent safe-diagnostics journey: choose the exact Diagnose Attack installation, prepare a typed diagnostic plan from an existing resource, import or live Provider, optionally attach an Artifact, run through the Host-selected App UID or Shizuku Container, answer a plugin-owned runtime decision, and receive one final typed report.
- Grow public SDK/Host capability through the real Diagnose consumer. The first runnable increment closes only AttackDefinition/AttackSession, one typed Document committed/selected through ResourceLibrary, one Provider contribution with embedded UI, one typed Operation through Container, the Host Run button/runtime overlay and final R. Later increments in the same active plan add the other Operation shapes, SINGLE/MULTIPLE points, richer resource/artifact hooks, Payload/Finish, Fluent, settings/files/storage, logging, Shizuku and multi-version controls as Diagnose production code begins to use each one.
- Put the real package under `bundled-plugins/diagnose`; APK discovery must feed its standard `.glplugin.zip` to the same installer, Registry, activation, classloader and runtime used by imported plugins. Test fixtures may remain under `tools/tests`, but no fixture or Host special case may stand in for the product plugin.
- Generalize the next increment without changing the core coordinate: generated APK archive index, product-neutral Host bootstrap/runtime/panel, one generic exact per-domain activation record, and exact-ref Attack opening. Move the live plan Provider into `bundled-plugins/diagnose-plan-provider` as a second independently installed package with a required core dependency.
- Prove caller/domain Provider selection with the real cross-plugin product path and two-version package fixtures; no Host management UI, external contract publication or device claim is added in this increment. Removal of the legacy business Host and retired diagnostic-v1 product paths is part of the Host-generalization increment.
- Persist the first loop's exact Attack/default-domain choice in the final Host binding store, then add global/domain enable and exact Operation/Extension multi-version controls through later real Host UI increments. Multiple installed versions remain independently addressable; builtin source is metadata only.
- Treat “broad SDK coverage” as a coverage matrix, not a one-shot prerequisite. No SDK/Host capability is implemented ahead of a named Diagnose production consumer plus fixture, and missing later coverage does not block the first runnable loop.
- Keep Desktop Container, advanced worker-to-UI decision transport, online repositories/signing and a native/JNA probe deferred. Diagnose must run without native code or elevated privilege. The package/loader native-search contract is still verified by fixtures; a production probe may be added only after the portable native producer is closed independently.

## Capabilities

### Added Capabilities

- `bundled-diagnose-v2`: a product-shipped API-v2 Attack and its end-to-end user/developer contract.

### Modified Capabilities

- `runhost-wire`: the ordinary API-v2 Container route carries Diagnose Q and final outcome without any diagnostic-v1 archive or result contract.

## Impact

- Design authorities: `plugin-architecture`, `plugin-sdk-v2-exact-design`, `host-v2-integration-exact-design`, this change, the API-v2 parsed-manifest schema and the active-plan target UML.
- Expected implementation areas: `bundled-plugins/{diagnose,diagnose-plan-provider}`, `shared` Host v2 runtime/resource/UI integration, Android App generated bundled discovery and product UI; public SDK changes are not required by Host generalization.
- The first vertical is implemented; this material L-level revision scopes the next Host-generalization increment. Its implementation remains gated by non-author design review. Android device/AVD, Shizuku, native and Desktop results remain unclaimed.
