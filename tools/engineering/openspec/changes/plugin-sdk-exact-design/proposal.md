## Why

The unpublished v2 draft still exposes OperationClient/Executor, public Service and state components, ProviderSlot, a mandatory interaction lane and configuration-specific ownership machinery. Those concepts conflict with the user-approved model in which trusted plugins use generated typed proxies, ordinary extension interfaces, core-owned AttackSession, Host-bound Container and a generic Resource Library.

## What Changes

- Replace author-facing OperationClient/Executor/Catalog with generated typed proxies that preserve ordinary and suspend signatures.
- Make an annotated interface the Extension Point and use one @Contribution form for implementations and explicit factories.
- Define PluginContext around Operations, Extensions, ResourceLibrary, ArtifactStore, PluginStorage, PluginFiles, scoped DataStore and Log4j2; Container is intentionally absent.
- Define AttackDefinition/AttackSession and AttackUiProfile. Host owns the run button and binds App/Shizuku Container; the core plugin owns Q, attack orchestration and final R presentation.
- Replace ProviderSlot and configuration-specific sessions with ResourceProvider<T> plus ResourceSelector<T>; Provider only publishes T and Selector persists it before updating preparation.
- Use HOCON plugin.conf per independently installable plugin inside a .glplugin.zip group. files[] is the per-plugin payload authority with open usage, optional target conditions and optional SHA-256.
- Remove public Service, PluginStateComponent/PersistentStateStore, RunCleanupFact, aggregate semanticContentRoot and the SDK-wide interaction lane from the target.
- Keep trusted-plugin freedom for JNA/JNI/native, standard Compose Multiplatform UI, recommended-but-optional Fluent, and Log4j2 with worker RPC/native bridges.
- Use the real product-shipped bundled Diagnose as the first vertical consumer. Its first runnable increment implements only Attack/session, one typed Document/Library commit, one Provider UI, one transported Operation/App UID Container, Host Run/overlay and final R. The same plugin consumes the remaining routes, Operation/EP forms, resource hooks, context/UI/log capabilities, Shizuku and multi-version controls in later increments; broad coverage is not a one-shot prerequisite. Diagnose remains runnable without native or elevated privilege.

## Impact

Implementation status at `f953ab22`: the generation-neutral public SDK API and Android Host mapping to the AppUid Container are implemented, and the bundled Diagnose core plus independent plan Provider are packaged. Android Provider runtime, AVD/device, Shizuku, Desktop and real backend execution remain `NOT_RUN` or deferred. Historic v1/v2 names in this change identify design lineage, not current API/package generations.

Current status (2026-12-15): the Diagnose core and independent Provider → committed `ResourceRef` → AppUid flowhost vertical passed 1/1 on the Android 15 AVD. Shizuku, Desktop, real backend execution, external plugin import and cold-restart selection of an existing resource remain `NOT_RUN`.
