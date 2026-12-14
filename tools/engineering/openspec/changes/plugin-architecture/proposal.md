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
- Establish a real bundled Diagnose v2 as the first API-v2 product vertical and grow SDK/Host foundations from its production call sites. The first runnable increment closes only Attack/session, one typed Document/Provider, one transported Operation/App UID Container, Host Run/overlay and final R; later increments add the remaining resource/artifact, Operation/EP, context/UI/log, Shizuku and multi-version coverage without blocking that loop.

## Impact

This is a breaking replacement of unpublished v2 business APIs. Existing Plugin/Module/Extension/Service, Repository/Source/Operation implementation assets may be reused, but old Consumer/public Host SPI/exact-content/cleanup-fact contracts receive no compatibility layer. The design remains `NOT_RUN`: no production source, test, carrier, Desktop, AVD or device result is authorized or claimed.
