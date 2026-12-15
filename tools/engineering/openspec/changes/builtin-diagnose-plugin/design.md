# Bundled Diagnose v2 product vertical

## 0. Authority, mode and status

This change is the current vertical-slice authority below:

- [plugin architecture](../plugin-architecture/design.md#p-backend-x-002-decision-06), which owns system boundaries;
- [SDK v2 exact design](../plugin-sdk-v2-exact-design/design.md#sdk-v2-exact-design), which owns public API/generated contracts;
- [Host v2 integration](../host-v2-integration-exact-design/design.md), which owns physical installation, activation, UI hosting and Android carriers.

Mode: **CDA EVOLUTION**. The repository stays in service while a real API-v2 Attack replaces the empty-product state and later retired v1 residues. This document does not create parallel SDK types.

Evidence at `6ca1e64acd61ba631e8a2e9118cbb12bcd8ffd20`:

| ID | Claim | Class | Effect |
|---|---|---|---|
| E1 | User approved creating Diagnose v2 and directed SDK/Host foundations to grow in parallel from its real consumers rather than precede it. | USER-STATED | The first implementation increment includes real bundled source plus only its minimum final contracts/Host path. |
| E2 | `bundled-plugins/diagnose` now builds a real product package and APK assembly carries the same archive bytes through generated assets. | VERIFIED | The first loop is implementation evidence, but its Diagnose-named Host bootstrap/store/panel are not a general Host. |
| E3 | Generated typed Operation contracts, caller/domain activation, Attack/Provider/ResourceLibrary, APP_UID Container and final UI are connected for one package. | VERIFIED | Preserve the working vertical while replacing only its product special cases. |
| E4 | Current public API/Host still contains retired Consumer/configuration/source and name-based extension structures. | VERIFIED | Diagnose v2 consumes the replacement contracts; no compatibility facade is added. |
| E5 | NativeLoggerBridge exists with JVM tests, while a bundled-v2 native producer/runtime probe is absent. | VERIFIED | Native/JNA is optional and non-blocking; real production native search remains unclaimed. |
| E6 | Desktop Container behavior is not implemented. | VERIFIED | Android/JVM is the delivery target; Desktop remains explicit TODO. |
| E7 | `AndroidDiagnoseV2Bootstrap`, `DiagnoseAttackBindingStore`, `DiagnoseV2RunPanel` and the same-package Provider encode one product by name; `UiCompositionOwner` and `LSPrivilegeApp` currently disagree on the panel signature. | VERIFIED | The next increment generalizes bootstrap, activation state and UI composition and must restore fresh compilation. |

Diagnose package/JVM vertical and Android assembly evidence exists at the named commit. Android device/AVD execution, Shizuku, native and Desktop remain `NOT_RUN`; this design update does not upgrade those claims.

Historical lineage: this change previously held the BXP3-B1 `diagnostic-v1` design and `gl-dek/gl-3ki/gl-bvj/gl-xme` evidence pointers. On 2026-12-06 the user retired that target, including its JNA isolation and semantic-content-root gates; on 2026-12-02 the user had already removed the old native/profile residue and retired `gl-aww`. Those events explain the empty source directory, but none of their API, package, loader, wire or acceptance contracts are inherited. Git history and the named Beads records remain the audit trail; this file is the single current Diagnose authority.

## 1. Product capability and simplest baseline

Diagnose v2 is a safe product-shipped Attack used both by users and as the SDK vertical acceptance plugin. The following is the same journey after all active-plan increments; §1.2 identifies the smaller first runnable subset:

1. Host installs the APK-bundled standard package with the ordinary installer.
2. The user selects one exact Diagnose Attack contribution and an isolation domain.
3. The preparation page selects or creates a `DiagnosePlanDocument`, optionally ingests a text/binary attachment, and edits non-privileged checks.
4. The Host run button obtains complete `DiagnoseRequest` Q, binds the global App UID or Shizuku Container and calls the AttackSession.
5. The session performs local formatting/preflight Operations, presents one plugin-owned Continue/Stop decision in the runtime overlay, then invokes the transported root Operation if continued.
6. The worker reads declared package data, referenced resource/artifact, Payload and Finish values, emits Log4j2 events, performs read-only environment checks, and returns one `OperationOutcome<DiagnoseReport>`.
7. The runtime overlay presents logs while running and renders only the final report after the outcome. Host infrastructure failure is shown separately and never fabricated as a report.

The first runnable baseline used one independently installable plugin. The current Host-generalization baseline keeps that core coordinate and moves the plan Provider into one second independently installable plugin in the same product group. Together they provide one Attack, one graphical UI profile, one typed resource type and one transported root Operation. There is no service, ProviderSlot, public state/executor/catalog, compatibility plugin, second installer, second resource authority or mandatory native library. SDK/Host work and plugin work advance with the production consumer they serve.

### 1.1 Explicit non-goals

- no diagnostic-v1 entry point, archive PFD contract, semantic root, legacy result DTO, `DIAGNOSE` special loader/projection or `gl-aww` compatibility;
- no privileged exploit, kernel write, root success claim or device-support claim;
- no requirement for JNA/JNI/native to install, prepare or complete Diagnose;
- no Desktop Container gate;
- no general worker-to-UI decision RPC; the first decision occurs in the Host-process AttackSession before transported execution;
- no online repository, signature/trust redesign, exporter or final plugin marketplace UI.

### 1.2 Capability coverage matrix

“Broad SDK coverage” is the target of this active plan, not a prerequisite that delays the first runnable product loop.

| Boundary | Diagnose production consumer | Minimum SDK/Host work delivered with it | Acceptance boundary |
|---|---|---|---|
| **First runnable loop** | real package skeleton; `AttackDefinition`/`AttackSession`; `DiagnosePlanDocument`; one live Provider UI; one suspend root Operation; preparation page and runtime overlay | standard package/install path; minimum exact Attack/domain selection persisted on the final binding store; ResourceLibrary create/read/select with generated/default codec; one Provider contribution; App UID Container; Host Run button; final `OperationOutcome<DiagnoseReport>` | fresh APK install opens real Diagnose, commits/selects one plan, runs through App UID and renders final R; no fixture substitutes for the package |
| **Host-generalization increment** | unchanged Diagnose core plus a real independently packaged plan Provider | generated bundled-archive index; generic bootstrap/runtime state; one generic per-domain activation store; exact-ref Attack opening; generic App composition/run panel; external Provider dependency/contribution; multi-version provider binding fixtures | no Host production class/path/branch names Diagnose; real Provider class is owned by another installation; restart restores exact Attack/root/UI/Provider selections; ambiguity never uses loading order |
| **Later increments in this active plan** | only where Diagnose gains a named user-visible feature or independent implementation boundary: existing/import, optional Artifact, custom codec/matcher/editor/CRUD hooks, additional Operation/EP shapes, Payload/Finish, Fluent, settings, PluginFiles/Storage, minimal logs/FD bridge, Shizuku and multi-version/domain UI | only the final contracts/Host behavior required by that actual consumer; a focused fixture covers the seam | each capability requires a named production caller, implementation/physical/version boundary, and observable effect; a fixture alone is test coverage, not a production consumer |
| **Deferred non-blocking** | none in the baseline | portable native/JNA probe and native-search runtime proof; Desktop Container; worker-originated decision transport; online repository/signing; full Custom runtime; 43499/Extractor | no API placeholder or gate in the Diagnose loop; reopen only for a real consumer and its own evidence |

The first loop uses a Host-owned generated/default resource codec, a single known exact installation and App UID. Its required path is: real bundled package; Attack/Session; one Live Provider and generated/default codec; `DiagnosePlanDocument` committed and selected through `ResourceLibrary`; one suspend transported root; App UID Container; Host Run/overlay/final R; first-install and restart observation of the exact binding; generated `ResourceRef` sidecar freeze. It does not gate on existing/import routes, hooks, extra Operation forms, EP extensions, Payload/Finish, Fluent/settings/files/logging/decision, Shizuku or multi-version management. Its persisted exact Attack/domain selection is the narrow final storage path that later multi-version UI may edit; it is not a temporary selection authority.

For that loop, generated transport metadata enumerates the ResourceRef values carried by Q without Host reflecting over or interpreting Q fields. Container freezes each declared ref/revision with the encoded request before dispatch. The worker-scoped ResourceLibrary can read only those frozen refs for this invocation. A missing, changed or undecodable ref fails materialization as infrastructure failure before root invocation; it is not a fabricated DiagnoseReport. Later ArtifactRef uses the same generated sidecar/freeze rule.

## 2. Package and installation

Core production source remains at `bundled-plugins/diagnose` with exact coordinate `org.lsposed.lsprivilege.firstparty/diagnose`. The Host-generalization increment adds `bundled-plugins/diagnose-plan-provider` with exact coordinate `org.lsposed.lsprivilege.firstparty/diagnose-plan-provider`. Each builds its own ordinary `.glplugin.zip`, manifest and independently advancing version. Android product assembly supplies both through one generated bundled-archive index; startup passes both to `PluginManager.installBundled`. After installation, source provenance does not change Registry, activation, classloader or runtime semantics.

The core package owns `DiagnosePlanDocument`, its `ResourceType` contract, the Attack, UI profile and provider Extension Point. The provider package owns only its `ProviderDefinition`/`ResourceProvider` implementation and declares a required manifest dependency on the core module. Its build-time contract dependency is not packaged into the provider archive. External contract publication remains a separate future design; this monorepo proof may use a non-runtime Gradle project dependency without copying source or core implementation payload.

Across the active-plan increments, the package grows its manifest `files[]` by real usage rather than declaring empty coverage:

| usage | Diagnose content | Why it is in the scenario |
|---|---|---|
| `code` | plugin JVM/Android code roots | Attack, Provider, hooks and Operations |
| `contract` | generated contract artifact | caller compiles against exact contracts without source copying |
| `module-registration` | generated module registration | one loader route for builtin and imported plugins |
| `resource` | default read-only `DiagnosePlanDocument` | later existing-resource/copy-on-edit increment; first loop stores the live Provider output in the user Library |
| `i18n` | Fluent FTL bundles | later increment when Diagnose switches to generated messages |
| `data` | read-only check definitions | later increment when Diagnose reads PluginFiles |

`native-search` remains a supported standard usage and is covered by package/loader fixtures in this batch. The product package does not declare it until an optional native probe exists. A probe is admissible only if the implementation batch first closes Android/JVM producer, ABI/target packaging and actual loader evidence; removing the probe must leave every Diagnose behavior and gate intact.

Install directories remain authority and the Registry remains rebuildable cache. `groupId + pluginId + versionCode + target` identifies an installation. A bundled version and an externally imported second version may coexist. Updating the APK does not overwrite a user-selected external version or user resources.

## 3. Public contracts used by Diagnose

### 3.1 Attack Q/R

~~~kotlin
data class DiagnoseRequestV1(
    val plan: ResourceRef<DiagnosePlanDocument>,
    val label: String,
    val nonce: String,
)

data class DiagnoseReportV1(
    val installation: PluginInstallationRef,
    val domain: ExecutionDomain,
    val checks: List<DiagnoseCheckResult>,
    val planRevision: String,
    val label: String,
)
~~~

The first runnable root freezes `DiagnoseRequestV1(plan,label,nonce)` and returns `DiagnoseReportV1`; neither predeclares unused optional fields. The later Artifact/Payload/Finish increment publishes a new single-function contract ID with new request/report DTOs, then moves the newer Diagnose Attack contribution to that root; it does not mutate the v1 contract shape or add a compatibility facade. `Payload` and `Finish` in that later Q are immutable SDK values. Host supplies their current selections to preparation, but does not inspect, split or rewrite the completed Q.

The first plugin version contributes one `AttackDefinition<DiagnoseRequestV1, DiagnoseReportV1>`. One `AttackSession` owns preparation values, builds Q and consumes the final outcome. The later decision increment adds plugin-local runtime decision state to the newer session/UI; UI state is never a second Q authority.

### 3.2 Coherent Operation coverage

The first loop uses only the transported root. Later active-plan increments add the other Operation shapes for actual work rather than coverage-only calls:

| form | contract and use | route |
|---|---|---|
| first loop: single transported root, suspend | `runDiagnoseV1(DiagnoseRequestV1)` | `Container.execute(OperationRef, Q)` in App UID worker |
Any additional Operation form is conditional on a named independent caller or implementation boundary and a user-observable effect. No formatter, normalizer, summary, attachment matcher or extra transported contract is introduced solely to exercise generated shapes. A focused fixture may test a generated shape, but it is not a Diagnose production consumer and does not count as product coverage.

Generated proxies preserve declared ordinary/suspend signatures and parameters. Local calls use the caller/domain binding and never pass through Container. Only the complete root Q crosses the physical Container boundary. Generated encoders/dispatchers are the mapping authority; neither Diagnose nor Host manually constructs an OperationClient/Executor/Catalog. Before each later implementation, reapply the same named-caller/boundary/observable-effect test; the first-loop root is unaffected.

### 3.3 Extension Points

The core owns the plan Provider Extension Point but no longer contributes a fallback implementation. `diagnose-plan-provider` owns the one real Live Provider contribution. Additional Diagnose Extension Points are introduced only for a named independent caller/implementation boundary and user-visible behavior. A `DiagnoseFormatter` or other production contract must not exist solely to demonstrate SINGLE/MULTIPLE cardinality. Provider and any later resource hooks remain ordinary flat contributions; no nested registry or Provider-specific manifest kind is introduced.

## 4. Provider, ResourceLibrary and ArtifactStore

`DiagnosePlanDocument` is the one typed indexed document. It contains a schema revision, display name, selected check IDs and optional notes; it contains no file paths or Host storage details.

The first loop embeds the live Provider route and commits its typed output. Later increments add the other Host-owned source routes without replacing that selector:

1. **Existing** queries `ResourceLibrary` by `ResourceType<DiagnosePlanDocument>` and a Diagnose matcher.
2. **Import** asks Host for a user file, decodes it with the active codec and commits it to the Library.
3. **Provider** lists effective `ProviderDefinition<DiagnosePlanDocument>` contributions. The independently installed `diagnose-plan-provider` contributes `LiveDiagnosePlanProvider`, whose Compose UI publishes a plain document.

`ProviderDefinition<T>` is an ordinary contribution with stable identity, display metadata and a factory for an on-demand `ResourceProvider<T>` session. The current plan point remains ONE because the implemented preparation call addresses only the point and the product has one provider route; its exact contribution is nevertheless persisted so a second installed version cannot win by loading order. A later source-selector increment may introduce a MANY point only together with the UI/API that selects one contribution among different provider kinds. The provider only publishes T or cancellation/error. `ResourceSelector` checks its generation, calls `ResourceLibrary.create`, and updates AttackSession only after commit. It owns no persistence, index or current-selection state.

Later increments make the Diagnose type contribute:

- `ResourceCodec<DiagnosePlanDocument>` for deterministic JSON import/export bytes;
- `ResourceMatcher<DiagnosePlanDocument>` for schema/check compatibility used by existing/import selection;
- `ResourceEditor<DiagnosePlanDocument>` for Compose editing that commits through Library update and handles revision conflict;
- `ResourceCrudHooks<DiagnosePlanDocument>` for type-owned validation/normalization before create/update and bounded post-commit observation. Hooks do not own Host transactions, storage paths or delete retries.

The user can create, read, edit and delete a user plan from the same Host resource surface. The package default is read-only and copy-on-edit. Failed decode, validation, commit, delete, cancellation or stale Provider generation leaves the selected ref unchanged and reports a source-local error; it is not an attack outcome.

An optional attachment is ingested through `ArtifactStore`, returned as `ArtifactRef`, matched locally against the plan, and opened/materialized only by the execution owner. Large bytes never become a fake Document or Q byte array.

## 5. Host UI, persistent enable/binding and user flow

### 5.1 Plugin/domain management

The first loop persisted one exact bundled Attack through a Diagnose-named file. The Host-generalization increment replaces it, without compatibility migration, with the generic per-domain activation record defined by Host v2. That record restores the exact Attack, root Operation, selected UI profile and external Provider contribution and shows the selected Attack through the generic run panel. Later increments add a narrow product binding surface that displays every installed Diagnose version and edits:

- global enabled state for the exact installation;
- enabled state for the selected Host isolation domain;
- the exact Attack contribution root;
- per-caller Operation, SINGLE EP, MULTIPLE EP and Resource hook/provider selections where ambiguity exists.

Domain enable and global enable are conjunctive and stored separately. The Host may seed the default APP_UID domain only on true first install and only when exactly one globally enabled Attack candidate exists; it also records the sole eligible root/UI/SINGLE Provider contributions exactly. Later UI and imported versions edit the same generic record; user choices win over bundle updates. Disabling or rebinding affects new sessions/runs, not an active run. Invalid or missing bindings remain visible and block activation; Host does not pick by load order.

This is product state, not a fixture-only JSON. The existing backend-key selection/projection and legacy RunViewModel route are removed; exact Attack contribution/domain selection is the only product run authority. The Host run state distinguishes `NoAttackSelected`, `Loading`, `Ready(exactAttackRef, domainId)` and `Unavailable(reason)`. `NoAttackSelected`, `Loading` and `Unavailable` cannot call an execution action; only `Ready` can. No v2 state falls back to legacy. There is no public Catalog type; installed directory/Registry and Host UI model stay Host-internal.

### 5.2 Preparation and runtime UI

The first loop contributes one `AttackUiProfile` with preparation content for the live plan Provider and a runtime overlay that renders the final report. Later increments add optional attachment controls, plugin-local decision, Fluent messages and the SDK minimal log component to the same profile:

- preparation Compose content for the typed plan selector, later optional attachment, label and safe-check toggles;
- a runtime Compose overlay that shows current phase and final report/infrastructure failure, later adding plugin-owned Continue/Stop;
- later, the SDK minimal log component filtered to this run/plugin logger.

The Host still owns backend/Attack selection, source route chrome, global execution-domain choice and the single Run button. `LocalPluginContext` supplies the same scoped context as core, standard Lifecycle/ViewModel/SavedState owners, theme/window/locale and resources. Diagnose may adopt generated Fluent accessors in a later consumer increment; Fluent remains recommended, not mandatory for other plugins.

In its later control increment, the decision is deliberately not R: after local preflight, AttackSession publishes a plugin-local decision state consumed by its UI profile. Continue invokes Container; Stop finishes as a cancelled business outcome without starting the worker. The first loop invokes Container directly from the Host Run action after valid preparation; it does not wait for the decision feature. No decision request is serialized over RunHost. Final `DiagnoseReport` always comes only from the delivered Operation outcome.

## 6. PluginContext capabilities in the journey

- first loop `operations`: generated transported root reference;
- first loop `extensions`: one effective Provider contribution (multi-contribution/cardinality coverage is later);
- first loop `resourceLibrary`: typed plan create/read/select through generated/default codec;
- later `operations/extensions/resourceLibrary`: additional local proxies, extension points, query/update/delete/copy-on-edit or custom hooks only where the named Diagnose caller/implementation boundary and user-visible effect justify them;
- later `artifacts`: optional attachment ingest/open/materialize;
- later `storage`: write plugin-private bounded last-run diagnostic detail/cache, never the indexed plan authority;
- later `files`: read manifest-declared check data and package resource/i18n inputs by usage/path;
- later `settings`: persist convenience values such as last selected plan and preflight preference;
- later `logger`: ordinary plugin Log4j2 logger and minimal run logs.

The plugin must still complete if storage cache or settings convenience data is absent; indexed resources remain Library-owned. Package files are read-only. None of these capabilities exposes Container before Host accepts a run.

## 7. Container, privilege and failures

`ExecutionDomain` target values for this Android slice are `APP_UID` and `SHIZUKU_SHELL`; current source value `HOST` is migration residue and does not define the exact API target. App UID is the first-loop domain and gate. Shizuku is a later Diagnose increment that requires an actual product consumer and is not required to establish this loop. When added, the same Q and Operation contract applies. Diagnose never asks for root, writes kernel state or changes its success criteria by domain.

Failure ownership:

| failure | owner and observable result |
|---|---|
| invalid preparation or missing committed ref | AttackSession throws `AttackInputException`; Host remains on preparation page and creates no physical run |
| domain/contract/EP/hook binding conflict | Host activation fails before session/provider UI; persisted binding remains available for correction |
| Provider/import/codec/editor/CRUD error | source/resource UI reports it; current selection is unchanged |
| local Operation error | AttackSession reports preparation/preflight error; no Container run starts |
| user chooses Stop before transport | plugin returns cancelled outcome; no worker is created |
| root returns Refused/Failed/Cancelled/Unknown | that exact `OperationOutcome` is final business authority |
| worker panic/death/transport interruption before outcome | Container throws `RunInfrastructureFailure`; AttackSession.execute propagates it; Host catches it at that call boundary, releases occupancy and shows it separately; no R/outcome is fabricated |
| Host cleanup/log flush/storage convenience write fails after outcome | bounded diagnostics only; final outcome remains unchanged |

Cancellation after Container start requests cooperative stop. The root check loop observes cancellation between checks and returns the appropriate non-success terminal with an honest effect. Host does not default-kill or claim rollback.

## 8. Logging and optional native capability

The scoped Log4j2 logger and runtime log component are later capabilities, not first-loop requirements. When a Diagnose production feature adds them, logs never determine `DiagnoseReport` or terminal status.

The later logging increment closes ordinary JVM/worker logging plus `NativeLoggerBridge.emit` and bounded FD-line bridge behavior with a Diagnose caller and API/Host fixtures. Diagnose may exercise the FD bridge using a caller-owned pipe without native code. That proves bridge ownership and formatting, not native loading; none of it blocks the first runnable loop.

A real callback from an optional portable C probe, `native-search` runtime resolution and JNA/JNI packaging remain deferred until the producer and Android ABI toolchain close independently. They are not a condition of package installation, Attack availability, App/Shizuku completion or SDK vertical acceptance.

## 9. Consumer-driven implementation increments and cutover

There is no “finish the SDK/Host foundation, then start the plugin” dependency. Each increment contains four inseparable pieces: real Diagnose production usage, the minimum final SDK contract, the minimum final Host behavior, and a focused fixture. One working tree still has one writer; the parallelism is architectural/work-item parallelism, not competing writes.

1. **Runnable vertical increment（implemented）：** real `bundled-plugins/diagnose`, Attack/session, typed Document/ResourceLibrary, same-package Provider, one transported Operation/App UID Container and Host run/overlay/final R.
2. **Host-generalization increment（current）：** generate a bundled archive index, replace Diagnose bootstrap/store/panel with generic Host components, move Provider into a second real package, open Attack/UI/Provider by persisted exact refs and prove per-domain provider-version selection. Remove the legacy business catalog/run selector and RunPage RunViewModel fallback, plus diagnostic-v1 loader/API/assets/gates and tests serving only these product paths. Preserve generic RunHost physical carrier/RPC/logging only when directly called by v2 Container. Do not add plugin management UI.
3. **Capability increments：** extend the product one capability at a time according to §1.2. The implementing patch must add the Diagnose call site and its fixture with the SDK/Host capability; a fixture without product consumption does not close the row.
4. **Android evidence increments：** prove the runnable App UID loop first, then add Shizuku and failure/device observations when their Diagnose consumer increments land. A later failed row does not revoke the already observed first loop; it blocks only its own claim.

As of 2026-12-14, the legacy RunHost request/callback/snapshot path, v1 loader/API and their dedicated tests have been removed from production. The current AIDL surface is limited to `requestClose=6`, `openKrpcEndpoint=7`, `prepareExecution=8` and `destroy=16777114`. Keep generic physical carrier, composite RPC and logging pieces only where the v2 Container directly calls them. The current-state UML records this implementation; the earlier v1 wire spec is historical.

## 10. Verification and acceptance chain

### 10.1 Current Host-generalized product gates

- real `bundled-plugins/diagnose` source builds a standard package and APK discovery feeds the unified installer;
- the core package contributes one AttackDefinition/AttackSession, one typed plan contract and one suspend transported root; a second real package contributes the live Provider;
- Host commits/selects the plan through ResourceLibrary, exposes its ordinary Run button, binds App UID Container and renders final DiagnoseReport in the runtime overlay;
- generic Host bootstrap/panel/store contain no Diagnose identity, restart uses the same exact Attack/root/UI/Provider/domain binding record, and no full multi-version management UI is required yet;
- one focused fixture accompanies each of those production paths.

### 10.2 Later active-plan gates

- API dumps and forbidden scans prove no public ProviderSlot, Service, State, OperationClient/Executor/Catalog, cleanup fact or semantic root and no Container in PluginContext.
- KSP fixtures cover the generated shapes they name, but only shapes with a justified Diagnose production caller count as product coverage; no formatter/normalizer/summary/matcher contract is added for coverage alone.
- package tests prove HOCON/schema, every declared usage, package file access, target filtering, optional SHA, standard native-search fixture, group/plugin identity and independently installable multi-version packages.
- Later Host JVM gates prove exact multi-version/global+domain persistence, real binding conflicts, additional EP/Operation dispatch, resource hooks/transactions/stale generation, Artifact streaming, settings/storage/files and no load-order selection when the corresponding Diagnose consumer is added.
- Compose tests prove Host selection/run ownership, preparation state preservation, existing/import/provider routes, editor conflicts, Fluent messages, runtime decision separation, minimal logs and final-result rendering.

### 10.3 Product integration gates

These are accumulated gates attached to their matching coverage-matrix rows, not one gate that must all pass before the first runnable loop:

- build the real core and provider archives, inspect both manifests/files/generated registrations and verify the APK generated index carries both exact archive byte streams;
- load Provider only from the provider installation/classloader; verify removing the core dependency or selecting two provider versions without a binding fails activation rather than falling back;
- package it in the APK, fresh-install through the unified installer, rebuild Registry from installed directories and activate the exact Attack contribution;
- import/install a second fixture version, bind different domains/callers to exact versions, restart Host and observe persisted global+domain choices;
- first loop: run the prepared plan through App UID, observing the committed/frozen ResourceRef, one transported outcome and final report; later Shizuku, Payload/Finish, local preflight, decision and logs are gated only with their corresponding real consumer increments;
- inject Provider commit failure, stale result, binding conflict, worker panic/transport loss and cleanup/log failure; observe the failure table without fabricated R.

### 10.4 Device evidence boundary

Android App/Shizuku physical behavior, packaged asset identity, process/uid facts, cooperative stop and actual UI result require emulator/device evidence under the existing device gate. JVM/Compose/AVD evidence cannot mark hardware or exploit support. Diagnose is a diagnostic vertical, not a supported attack backend claim.

## 11. Author self-check walkthrough

Concrete first-loop input: first install, default App UID domain, bundled Diagnose v2 version 1; the user opens Diagnose, completes the embedded Live plan Provider with label `sdk`, and presses the Host Run button.

1. Installer expands the real standard package; Registry finds its generated Attack, Provider and transported Operation. First-install policy records that exact installation/default domain in the final binding store.
2. Host activates the minimum bindings, creates AttackSession and embeds the Provider UI in the preparation page.
3. Provider publishes `DiagnosePlanDocument`. Selector validates generation and commits it with the generated/default codec; only the returned ResourceRef updates session. Commit failure leaves the old selection.
4. Host Run calls `getQ()`. Q contains the committed ResourceRef and the root request values. Invalid/missing input remains on preparation without a worker.
5. Host enters the runtime overlay, binds App UID Container and session invokes the single root Operation/Q.
6. Generated transport metadata enumerates Q's ResourceRef; Container freezes that exact revision with the request. Worker resolves the frozen binding and its scoped ResourceLibrary reads only that frozen plan before returning exactly one outcome.
7. Delivered outcome reaches `onResult` and the overlay renders `DiagnoseReport`. A transport break produces only `RunInfrastructureFailure`; no R is fabricated.
8. Restart rebuilds/reads installation and the same exact Attack/domain binding; the resource remains Library-owned.

Counterexample checked: even if Provider, Library and root Operation each succeed, the first-loop promise would still fail if Host ran a fixture package or forgot persisted exact binding after restart. Therefore real APK bundled installation plus restart/binding observation are first-loop gates. Conversely, missing Fluent, Artifact, local Operation shapes or a multi-version UI does not falsify that narrower loop; each remains a named later row rather than an accidental prerequisite.

## 12. Unknowns, invalidation and deferred work

| item | disposition |
|---|---|
| Exact Kotlin package/type/function names beyond the contracts named here | implementation mapping; reversible inside the approved ownership, must match API dump |
| Existing App Payload/Finish domain values versus new SDK immutable values | close in the later Payload/Finish consumer increment; it does not block the first-loop Q, and Host must not expose App internals or add a second authority |
| Fluent library/version and generated accessor tool | keep reversible; choose from current Compose-compatible evidence in the Fluent consumer increment |
| Android worker access to ArtifactRef bytes | later Artifact consumer increment; does not block first loop |
| Optional portable native probe | safe to defer; only reopen after producer/ABI/loader evidence, never make Diagnose depend on it |
| Desktop Container | safe to defer; UI/JVM compilation may work, execution reports explicit TODO |
| Advanced decision after worker dispatch | safe to defer; requires a separate transport design when a real Attack needs it |

The architecture is invalidated if the vertical requires privileged side effects, if Resource/Artifact materialization cannot be frozen for Container without a new public storage authority, or if a real runtime decision must originate inside the worker. Those changes require revisiting the relevant SDK/Host authority rather than smuggling a special Diagnose wire into this change.
