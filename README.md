# GhostLock-App

> 中文: [README_ZH.md](README_ZH.md)

## Documentation

- [Development environment](docs/development/development-environment.md) — task-specific setup, pinned dependency sources, official installation links, and known checkout wiring issues (Chinese).

- [Kernel Profile Porting Guide](docs/profile/README.md) - add support for a new kernel. GhostLock matches kernels by exact `uname -r` and rejects unsupported builds, showing the status at the top. Profile authoring/import is currently unavailable after the user-directed removal of the legacy App profile path; see the porting guide status notice.
- [Supported devices](docs/profile/SUPPORTED_DEVICES.md) - the built-in kernel list.
- [Shared execution defaults](docs/profile/defaults.md) - every execution-tuning field, its default, and why.
- [Profile schema](docs/profile/PROFILE_SCHEMA.md) - full profile structure and data flow.
- [Adding a component](docs/development/adding-a-component.md) - developer guide for a new native backend / terminal / route (Chinese).

## Development navigation

- [Current state UML](docs/development/full-process-uml.md#global-current-view) — the authoritative view of structures and behavior present in this checkout.
- [Active plan target UML](docs/development/active-plan-target-uml.md#global-active-plan-target-view) — the merged target from current active plans; it does not describe implemented state.
- [Development environment and planning tools](docs/development/development-environment.md#planning-tools) — setup plus the day-to-day Beads and OpenSpec commands. The [planning tool responsibilities](docs/development/documentation-standards.md#planning-tool-authority) page identifies which source owns plans and execution evidence.
- Engineering scripts and skills live in [`tools/engineering/`](tools/engineering/); their task-specific entry points are listed in the planning-tools guide.

For the complete device-porting workflow, kernel-family template links, and tuning rationale, see the [Kernel Profile Porting Guide](docs/profile/README.md).

## Repository modules

- `androidApp/` owns the Android application, manifest, launcher resources, AIDL, and Android RunHost transport endpoints.
- `shared/` owns the KMP runtime, Android UI/application composition, plugin Host runtime, and Log4j runtime across its Kotlin source sets; its Kotlin package remains `com.ghostlock.app`.
- `plugin-devel/` contains plugin APIs, KSP tooling, shared UI API, and the package Gradle plugin build.
- `bundled-plugins/` contains APK-bundled production plugins.
- `tools/tests/` contains shared test fixtures and host-side support.

Rows explicitly marked **Shizuku required** run through a shell UserService. Start Shizuku with ADB and tap the status card to grant access; all other rows use the app's normal execution path.

## Android application architecture

The current architecture authority is the shared runtime design ([gl-4tt design](tools/engineering/openspec/changes/runtime-foundations/design.md#record-gl-4tt)) plus the active builtin-plugin increment ([gl-dek design](tools/engineering/openspec/changes/builtin-diagnose-plugin/design.md#record-gl-dek)). The canonical current-state diagrams are in [full-process-uml.md](docs/development/full-process-uml.md).

The Kotlin application uses a neutral Clean Architecture boundary. Domain models contain no Android, Compose, concrete-backend, or persistence type. Android storage and platform effects live in data adapters; application wiring lives in AppContainer; screens and ViewModels consume immutable state plus action contracts.

The authenticated plugin catalog is the membership authority. At startup the app verifies the APK-carried builtin package, installs its immutable content-addressed object, and publishes one terminal `READY` or `FAILED` catalog generation. `BackendCatalogProjection` derives each neutral `BackendDescriptor` and exact `PluginObjectRef` from that generation; the Android presentation registry supplies UI only and cannot create membership.

App-process and Shizuku-shell execution use the same typed RunHost request, event, snapshot, and lifecycle contract. `RunInputFreezer` captures the selected catalog object, opens its archive as a read-only PFD, and freezes the profile-v3, Payload, and Finish inputs once. A one-shot RunHost copies and re-verifies the archive, extracts read-only DEX/native files, loads the plugin entry, and owns execution, terminal state, cleanup, and physical process teardown. Product status still comes only from the typed six-layer `RunReport`; raw uid 0, process exit 0, stdout, and diagnostic logs cannot upgrade a run to product success.

Payload and Finish are independent version-3 documents. The common renderer publishes one root script; a concrete backend is responsible only for reaching its root execution point, dispatching that exact artifact, and reporting backend-private cleanup facts. R4 removed the caller-zero legacy SessionPhase. Automatic log export is a product capability, not dead residue: each Host component uses its named Log4j2 Logger in the single App-configured Context. The chain independently projects UI rows, the application-private file, the run-private file, optional MediaStore export, and Android Logcat. Run-private and MediaStore output consume the same run-filtered events with the same encoding rules, while their I/O and failures stay independent. Manual sharing and diagnostics copy only the run-private file's completed stable prefix. Explicit diagnostic-report creation, manual sharing, and automatic export remain diagnostic outputs and never become run-result authorities.

Current membership deliberately contains no selectable production-root backend. The only installed package is the APK builtin, ARM64 `DIAGNOSE` plugin, which remains `DIAGNOSTIC_ONLY` in both build types. Its Kotlin entry, JNA classes, `libjnidispatch.so`, and `libghostlock_diagnose.so` are package-owned and are loaded only inside the selected one-shot RunHost; the host keeps only the shared API, verifier/loader, and generic Flow adapter. CUSTOM, providers, external import, additional ABIs, and real attack backends are not implemented. Legacy App native backends, profile migration assets, and the Rust extractor were removed on 2026-12-02 by explicit user direction; this does not mean plugin replacements are implemented. The pre-removal baseline is available in `/Users/nickji/.codex/worktrees/backup-app-plugin-residue-20261202/ghostlock-app` at commit `23247e414d3b811ea9668ff366396a235a5f43d4`.

## Quick Start

On the current refactor branch, a release build has no selectable production-root backend. Select Diagnose in either build type to inspect the typed App/Shizuku transport, Kotlin/Native/Shell log ingress, and report projection. A completed diagnostic remains non-root and never means that Payload or Finish succeeded.

A real product-root backend becomes selectable only through its own approved carrier plan and target-device gate. Diagnose build and host results prove only the diagnostic mechanism; source presence or an AVD diagnostic PASS is not CVE, root-primitive, or supported-device proof.

## Command-Line Debugging

The retired core CLI and its load-prebuilt-profile, attack-selection, and JNI bridge flags are no longer current entry points. Production execution is initiated through the Android application and the typed RunHost contract; backend choice comes from the authenticated catalog plus persisted selection, never an ad-hoc command-line override.

The retained native executable trees are frozen carrier candidates and are not a supported public CLI. Use Diagnose for in-app transport diagnostics. A future desktop extractor may expose its own CLI, but that interface is independent of backend execution and root-product success.

## Profile tooling status

The App no longer contains the legacy native backend candidates, profile converter/assets, or the Rust image/OTA extractor. No replacement profile authoring or extraction flow is currently implemented. The pre-removal baseline is available at `/Users/nickji/.codex/worktrees/backup-app-plugin-residue-20261202/ghostlock-app` (commit `23247e414d3b811ea9668ff366396a235a5f43d4`).

## Plugins

The current package format is an ordinary, user-inspectable `.glplugin.zip`. Its typed manifest lists every regular payload file and SHA-256, which the Host verifies during installation and workspace materialization. Plugin selection uses publisher/package/version/variant coordinates, and each run holds the archive it opened. ZIP CRC remains a container corruption check.

The APK carries one builtin Diagnose package and index. On first startup the app sends it through the same verified object store, catalog, PFD handoff, and RunHost loader used by the runtime; there is no same-APK backend registry or static execution bypass. Builtin versus future imported packages differs only at admission and policy. External import/update, provider packages, multi-package dependency resolution, Custom/raw-memory components, and non-ARM64 variants remain future work and are not implied by the current loader.

## Credits & License

Based on the following projects, licensed under Apache License 2.0 (see [LICENSE](LICENSE)):

- [NebuSec/CyberMeowfia](https://github.com/NebuSec/CyberMeowfia)
- [JoinChang/ghostlock-oneplus](https://github.com/JoinChang/ghostlock-oneplus)
- [x-spy/CVE-2026-43499-popsicle](https://github.com/x-spy/CVE-2026-43499-popsicle)

### CVE-2026-43284 references

The 43284 backend is an independent rewrite written with reference to the following upstream
projects (consulted, not vendored). Several of them ship **no LICENSE file**, so no upstream code
is redistributed here and reusing it upstream requires their permission:

- [ankitrawatgit/DirtyFrag-Android-Root-Jailbreak](https://github.com/ankitrawatgit/DirtyFrag-Android-Root-Jailbreak) (`de2ab7b`) — IpSec + crash_dump + libc++ sentry + LKM/UMH chain
- [lsposed/lspromise](https://github.com/lsposed/lspromise) (`0258165`) — page-cache splice primitive
- [diabl0w/DFRoot](https://github.com/diabl0w/DFRoot) (`3050d5b`) — LKM/UMH (soft_reboot)
- [polygraphene/DFReroot](https://github.com/polygraphene/DFReroot) (`9edc769`) — minimal SELinux LKM
- [combeng6th/DirtyInit](https://github.com/combeng6th/DirtyInit) (`3409c35`) — unprivileged XFRM/IpSec approach

### Third-party attribution

- [ludocode/mpack](https://github.com/ludocode/mpack) — MessagePack reader/writer, MIT, upstream commit `c9d1820`. MPack was previously vendored at `core/lib/mpack/` and removed from the current tree in commit `2933b838`; it is not a current source or build dependency. Its historical `LICENSE` and attribution are preserved in Git history (`16709005`).
