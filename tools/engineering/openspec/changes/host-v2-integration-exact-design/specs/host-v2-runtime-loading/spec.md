## ADDED Requirements

### Requirement: H5 mechanisms remain internal migration assets

Dependency closure, materializer, loaders, scoped services, internal Registry and finite run session MAY be reused. `PluginPaths` SHALL NOT remain a public SDK interface. These mechanisms SHALL NOT preserve Consumer/semantic-root/cleanup-fact contracts.

#### Scenario: H6 implementation starts

- **WHEN** Host adapts the runtime
- **THEN** typed Core/Generated SPI consume internal Registry/frozen resources without author imports

### Requirement: Runtime invokes one complete Q

Host SHALL invoke the selected root once with AttackRun's frozen complete Q. The Operation SHALL retain `method(Q): OperationOutcome<R>`; no parallel Payload/Finish input, second ref list or second Operation parameter exists.

#### Scenario: Worker hydrates Q

- **WHEN** every ref matches the frozen owner/type/revision/digest
- **THEN** Generated SPI hydrates once and dispatcher enters root once

### Requirement: Host and SDK share the JNA runtime

The GhostLock SDK artifact SHALL expose fixed JNA `5.19.1` transitively for plugin compilation (`java-library` `api` / Maven compile scope). Android Host/RunHost SHALL depend on that same SDK/runtime and provide matching `jnidispatch` for the Android target. Plugin module parent loading SHALL resolve the shared Host/SDK `com.sun.jna` classes. No separate JNA module, `platformRuntime` DSL, or manifest capability SHALL be introduced.

#### Scenario: Plugin compiles using SDK alone

- **WHEN** a plugin module declares only the GhostLock SDK dependency and uses JNA binding types
- **THEN** JNA's fixed API version is available transitively at compile time

#### Scenario: Host loads plugin module

- **WHEN** a module uses the ordinary Host parent classloader
- **THEN** its ordinary `com.sun.jna` references resolve to the Host/SDK class identity, and Android Host packages its matching `jnidispatch` runtime artifact

### Requirement: Host supports packaged native artifacts without sandboxing plugins

Host SHALL validate/materialize declared package-native artifacts and make them available through standard JNA search-path behavior. `nativeLibraries` SHALL describe delivered artifacts, not allowed call names. Host SHALL NOT sandbox trusted plugins or globally reject JNA/JNI/other FFI. The default producer SHALL package project outputs without fat-jarring Maven dependencies; plugin authors own conflicts they introduce.

#### Scenario: Packaged native entry is materialized

- **WHEN** a PluginSet contains a verified native artifact declared by its package
- **THEN** Host validates its declared bytes/facts, materializes it and makes it available through standard search-path setup; physical paths remain Host internal

#### Scenario: Plugin calls an unlisted native name

- **WHEN** trusted plugin code uses any JNA/JNI/FFI path for a library name absent from `nativeLibraries`
- **THEN** Host does not reject the name through a package allowlist; resulting load failures follow plugin/Operation failure semantics

#### Scenario: Plugin supplies or relocates JNA

- **WHEN** a trusted package deliberately contains or relocates JNA, or uses JNA `Pointer`, `Structure` or `Callback`
- **THEN** Host adds no global package scan rejecting those choices; duplicate identity/version behavior is the plugin author's responsibility

#### Scenario: Same-process native reference is passed

- **WHEN** a local Operation, Extension Point, Service, Plugin group or Generated SPI exchanges a native reference
- **THEN** its same-process contract may pass that reference and the owning plugin/module manages it

#### Scenario: Transport crosses a process boundary

- **WHEN** an RPC transports data between processes
- **THEN** it uses a transportable representation because an in-process object reference cannot cross directly; this does not constrain same-process plugin contracts

### Requirement: Plugin owns native bindings; Host does not bind symbols

Plugin code MAY use standard JNA `Native.load` or any other native interface. Host SHALL NOT call plugin `Native.load`, bind plugin symbols, retain plugin pointers/native references, or return addresses. Actual linker/symbol/version failures follow existing Operation failure semantics.

#### Scenario: Plugin-owned binding executes

- **WHEN** plugin code loads or invokes its native binding
- **THEN** plugin/module code owns the binding and native lifetime while Host does not bind symbols or retain native references

### Requirement: Host preserves a received OperationOutcome

Host SHALL not create AttackResult/projector or rewrite a valid received OperationOutcome because logger, decoder, service, file, workspace or PluginSet close fails. Such failures SHALL only be diagnostics.

#### Scenario: Service close throws

- **WHEN** OperationOutcome.Completed was already received
- **THEN** Completed remains the call outcome

### Requirement: Cleanup facts and verdicts are removed

RunCleanupFact, cleanup owner lists, cleanup wire/RPC/assertions, PluginRunVerdict and cleanup-success product cohorts SHALL NOT be runtime contracts. Host runtime close is best-effort internal work.

#### Scenario: Runtime closes multiple owners

- **WHEN** one close fails
- **THEN** Host continues closing reachable owners, logs failures and emits no cleanup fact list

### Requirement: Stop decision and progress map to high-level entries

Internal Session transport MAY carry cancellation, decision and progress, but author code SHALL receive only StopToken, Continue/Stop DecisionPort and ProgressSink. Unanswered decision SHALL resolve Stop.

#### Scenario: Host UI disappears

- **WHEN** worker waits on a decision
- **THEN** internal mapping resolves Stop without exposing transport to plugin UI

### Requirement: Registry routes only published operations

Internal Registry SHALL invoke only generated published descriptors, enforce domain and frozen-ref membership before provider entry, and make Advanced dynamic callers use the same path as typed clients.

#### Scenario: Custom requests private method

- **WHEN** no public descriptor exists
- **THEN** Registry refuses before service/native construction

### Requirement: Aggregate content identity is absent

Runtime identities, workspace descriptors, retention and RPC SHALL not contain semanticContentRoot or replacement aggregate content hash. Per-file sha256 SHALL remain available for materialization integrity.

#### Scenario: Workspace files are copied

- **WHEN** Host verifies them
- **THEN** each file hash is checked independently and no aggregate runtime identity is produced

### Requirement: Android Host loss targets worker self-exit

Android worker SHALL detect Host loss, resolve pending decision Stop, invoke reachable plugin safe stop/domain cleanup and exit. Host SHALL not recover/adopt/reconnect/replay the old Session. External death-owner/slot-fence/force-kill systems are out of scope; Desktop is deferred.

#### Scenario: Host process dies

- **WHEN** worker remains alive
- **THEN** worker follows its local stop/cleanup/exit target; support remains NOT_RUN until instrumentation/device proof

### Requirement: Diagnose remains behind atomic production gate

Until revised Android mapping, caller migration and applicable gates pass, diagnostic-v1 SHALL remain production. Diagnose v2 SHALL use the same ordinary AttackDefinition/Operation path and receive no special result/native/log route.

#### Scenario: Any Android gate remains NOT_RUN

- **WHEN** production cutover is evaluated
- **THEN** v1 stays authoritative
