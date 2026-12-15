## Why

The approved IntelliJ-style Plugin/Module/Dependency/Extension/Service foundation remains the architecture baseline, but the unpublished v2 SDK still exposes Host execution machinery and retains superseded Consumer, aggregate exact-content identity, cleanup-fact and carrier-recovery concepts. The 2026-12-06 user-approved contraction keeps the real A/B/C plugin journeys while reducing the author-facing contract to typed plugin capabilities.

## What Changes

- Keep trusted Plugin installation, fixed PluginSet, Content Modules, typed extensions/services, Repository/Source/Operation, KSP, plugin-owned native execution and Host-owned physical storage.
- Replace the unpublished `Consumer` business role with an ordinary `AttackDefinition` contribution that associates typed parameters/UI with one ordinary root Operation. Host owns the shared task shell, source selection, Run button, AttackRun, outer retry, Session and product terminal.
- Make one typed `Q` the complete and only business input: plugin parameters, Configuration/Artifact refs, Payload and Finish are assembled once and processed by one generated binding. No Host envelope or second ref authority exists.
- Split the SDK into Public Core, Public Advanced, Generated SPI and Host Internal. Operation value/wire, dispatcher, binder, Registry, frozen resources, facts, storage transaction and transport details are not ordinary author APIs.
- Remove aggregate `semanticContentRoot` and every propagation of aggregate exact-content identity. Per-file `files[].sha256` remains an installation/workspace integrity check and is not an identity.
- Remove `RunCleanupFact`, per-owner cleanup RPC/assertion/verdict and cleanup-based rewriting of a returned Operation outcome. Plugin domain cleanup remains inside the Operation; Host runtime cleanup is best-effort/logged internal work.
- Keep `org.apache.logging.log4j.Logger` as the SDK logger. Stop, Continue/Stop decision and progress use narrow high-level entries; RPC/AIDL/kotlinx-rpc remain Host internal.
- Host loss target behavior is worker-local detection, plugin safe stop/domain cleanup and worker exit. Host recovery, reconnect, force-kill orchestration, external death-owner protocols and restart slot fences are not part of this target. Desktop remains a later TODO and does not block Android.
- Establish the real bundled Diagnose product as the first SDK/Host vertical and grow foundations from its production call sites. The first runnable increment now covers Attack/session, one typed Document/Provider, one transported Operation/App UID Container, Host Run/overlay and final R; later increments add remaining resource/artifact, Operation/EP, context/UI/log, Shizuku and multi-version coverage without blocking that loop.
- After that first vertical, generalize only the Host seams it proved: a generated bundled archive index, one product-neutral bootstrap/runtime/panel, one generic exact per-domain activation record and exact-ref Attack opening. Move the real Diagnose Provider into an independently installed plugin to prove cross-plugin contribution and version binding before migrating a real exploit backend.
- Make the exact Attack/domain/binding record the sole product run authority. The old business catalog/run selector and RunViewModel fallback, plus the retired diagnostic-v1 loader/API/assets/gates and tests serving those paths, have been removed. Keep generic RunHost/IRunHost physical carrier, Binder/PFD/workspace, RPC and logging infrastructure only where the current Container path uses it.

## Impact

Implementation status at `f953ab22`: the generation-neutral SDK/Host path, generic Host activation, independent Diagnose plan Provider package and AppUid prepared execution through composite KRPC are implemented. Android Provider runtime, AVD/device, Shizuku, native product execution and Desktop remain `NOT_RUN` or deferred. See the current UML and Host integration design for evidence.

Current status (2026-12-15): the Diagnose core and independent Provider → committed `ResourceRef` → AppUid flowhost vertical passed 1/1 on the Android 15 AVD. Shizuku, Desktop, real backend execution, external plugin import and cold-restart selection of an existing resource remain `NOT_RUN`.
