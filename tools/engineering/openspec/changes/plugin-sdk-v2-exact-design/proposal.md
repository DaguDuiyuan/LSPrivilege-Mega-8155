## Why

SDK-R1 created reusable Plugin/Module, Repository, Source, Operation, KSP and file-runtime assets, but its unpublished public API mixes author contracts with generated and Host execution machinery. The 2026-12-06 approved contraction must replace Consumer, aggregate exact-content identity, public Host SPI and cleanup-fact semantics before the first production v2 plugin or ABI freeze.

## What Changes

- Establish Public Core, Public Advanced, Generated SPI and Host Internal layers.
- Replace Consumer APIs/manifest/UI with ordinary AttackDefinition, typed parameters/request construction and composable UI.
- Preserve ordinary `method(Q): OperationOutcome<R>` and make Q the only business/ref authority. Do not add AttackResult/projector or a second Operation parameter.
- Preserve `org.apache.logging.log4j.Logger`; expose only narrow stop, Continue/Stop decision and progress entries.
- Prefer generated hydration of Configuration/Artifact refs to typed Document/read-only run handles. Do not expose RunResources, ArtifactManager or a general attack artifact service.
- Keep configuration type-owner semantics but hide physical storage, frozen snapshots and run decoders from plugin authors.
- Move dynamic value/catalog/invocation to Public Advanced; generated descriptor/codec/client/dispatcher/hydration to Generated SPI; Registry/wire/facts/storage/session/transport to Host Internal.
- Remove aggregate semantic content identity and cleanup facts/verdicts. Host runtime cleanup never rewrites a received OperationOutcome.

## Impact

This is a breaking replacement of unpublished v2 APIs and generated output. No compatibility layer is required because production remains `diagnostic-v1`. Implementation, API dump changes, Host migration, Android carrier behavior and device proof remain `NOT_RUN`.
