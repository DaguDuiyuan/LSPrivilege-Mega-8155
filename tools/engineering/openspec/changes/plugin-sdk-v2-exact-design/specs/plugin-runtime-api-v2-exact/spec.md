## ADDED Requirements

### Requirement: Public Core contains typed author contracts only

Authors SHALL use typed extensions/services/state, Operation annotations/DTO/outcome, refs, AttackDefinition and high-level entries. Public Core SHALL define the typed root `OperationRef<Q,R>` used by AttackDefinition as the sole Operation/ref authority, allowing A plugins to avoid Public Advanced. It SHALL NOT expose dynamic wire values, descriptor, Dispatcher, Registry, Binder, RunResources, facts, storage transactions or transport.

#### Scenario: Typed Tool author uses the SDK

- **WHEN** its source is compiled
- **THEN** it needs no Host-internal or Generated SPI interface in author code

### Requirement: Logger is the native Log4j API

PluginContext SHALL return `org.apache.logging.log4j.Logger`. Host SHALL bind authenticated plugin/module/run context; NativeLoggerBridge MAY feed caller-owned callback/FD input without retaining it.

#### Scenario: Native callback logs one event

- **WHEN** the plugin forwards it through NativeLoggerBridge
- **THEN** the event reaches the injected Logger and Host does not expose logging transport

### Requirement: AttackDefinition maps one complete Q to one ordinary Operation

AttackDefinition SHALL associate one root OperationRef, typed parameter/request factory and composable UI. Request factory SHALL combine completed slot refs, parameters, PayloadDefinition and FinishDefinition into the root's exact Q. One generated binding SHALL validate/encode/collect/freeze/hydrate Q.

#### Scenario: Host assembles 43499

- **WHEN** profile, options, Payload and Finish are valid
- **THEN** one Q is created and no envelope or second ref authority exists

### Requirement: Attack root retains OperationOutcome R

Root SHALL remain `method(Q): OperationOutcome<R>`. SDK SHALL NOT require AttackResult, projector, AttackExecutionFacts or a second Operation parameter. Payload, Finish and plugin domain cleanup SHALL execute within the Operation.

#### Scenario: Plugin reports business failure

- **WHEN** it returns OperationOutcome.Failed
- **THEN** Host preserves that outcome and does not reinterpret it through a plugin projector

### Requirement: Host runtime cleanup does not rewrite outcome

Runtime close SHALL be Host-internal best-effort work. RunCleanupFact, owner cleanup RPC/assertion/verdict and cleanup cohort SHALL NOT be public or wire contracts. A valid received OperationOutcome SHALL remain unchanged after any Host close failure.

#### Scenario: File lease close fails after Completed

- **WHEN** Completed already reached Host
- **THEN** Completed remains the business outcome and close failure is only diagnostic

### Requirement: Stop decision and progress are high-level

RUN_SESSION SHALL inject narrow StopToken, Continue/Stop DecisionPort and ProgressSink without exposing transport. Unanswered decisions SHALL resolve Stop. Progress SHALL never create an Operation result or product terminal.

#### Scenario: Direct Custom call asks for a decision

- **WHEN** no AttackRun UI owner exists
- **THEN** DecisionPort resolves Stop and the ordinary call returns its OperationOutcome

### Requirement: Generated hydration owns frozen Configuration and Artifact access

Generated SPI SHALL validate Q refs before service/native construction, predecode Configuration Documents and hydrate Artifact refs into read-only run handles/streams/controlled paths. SDK SHALL NOT expose RunResources, ArtifactManager or a general AttackExecutionContext artifact service.

#### Scenario: Q includes a script ArtifactRef

- **WHEN** the ref matches the frozen run
- **THEN** the Operation receives a read-only hydrated handle; an absent ref is refused before provider entry

### Requirement: Public Advanced contains dynamic operation access

Advanced SHALL add a read-only dynamic catalog, dynamic descriptor/value and a registry-mediated invoker, reusing the Public Core `OperationRef<Q,R>` without defining a second Operation/ref authority. It SHALL not expose Dispatcher, provider service or reflection. Same-process Operation/extension/service contracts MAY use JNA/native values according to their local owner contract.

#### Scenario: Custom invokes a public native-backed operation

- **WHEN** descriptor/domain/ref guards pass
- **THEN** Registry reaches the same plugin-owned implementation as typed callers

### Requirement: Direct attack calls never create AttackRun

Custom or another ordinary caller MAY invoke a public attack root with complete Q but SHALL receive only OperationOutcome. AttackRun, outer retry and product terminal remain Host product behavior.

#### Scenario: Lua invokes attack root

- **WHEN** the dynamic request is valid
- **THEN** the call completes ordinarily and creates no AttackRun

### Requirement: SDK supplies a shared JNA dependency

The GhostLock SDK Maven artifact SHALL expose fixed JNA `5.19.1` through Java-library `api` / Maven compile scope. Android Host/RunHost SHALL depend on the same SDK/runtime and package matching `jnidispatch`. The module parent SHALL supply the shared Host/SDK `com.sun.jna` identity. No `platformRuntime` DSL, manifest capability or separate JNA module is required.

#### Scenario: Plugin compiles binding through SDK dependency

- **WHEN** a plugin module depends only on the GhostLock SDK and refers to JNA APIs in its binding
- **THEN** the fixed JNA compile API is available transitively

#### Scenario: Android Host provides matching runtime

- **WHEN** the Android Host target resolves SDK runtime dependencies
- **THEN** Host packages the matching-version `jnidispatch` artifact and plugin modules resolve the shared `com.sun.jna` identity from their parent loader

### Requirement: Trusted native usage is not restricted to manifest names

The default package producer SHALL package project outputs and SHALL NOT fat-jar Maven dependencies. `nativeLibraries` and Gradle bindings SHALL describe delivered artifacts, not callable names. Host MAY validate/materialize declared artifacts and configure standard JNA search paths; it SHALL NOT sandbox trusted plugins or globally reject JNA/JNI/other FFI. Plugin authors own duplicate, relocation and version conflicts.

#### Scenario: Plugin uses a platform or private library

- **WHEN** trusted plugin code uses standard JNA or another FFI for a platform/system, classpath, or plugin-owned library not listed in `nativeLibraries`
- **THEN** manifest metadata does not reject the call; native load errors follow the selected interface and existing Operation failure behavior

#### Scenario: Same-process contract carries native values

- **WHEN** same-process Operation, Extension Point, Service, Plugin group or Generated SPI code passes a Pointer, Memory, Structure, Callback, binding or native reference
- **THEN** its local contract may carry that value and the owning plugin/module manages its lifetime

#### Scenario: Reference reaches RPC

- **WHEN** a value crosses a process/RPC boundary
- **THEN** the concrete transport uses a representation it can carry because an object reference cannot cross processes directly; this limitation does not prohibit native references in same-process contracts

### Requirement: Plugin owns native binding; Host does not bind symbols

Plugin code MAY use standard JNA or another FFI. Host SHALL NOT invoke plugin `Native.load`, bind plugin symbols, retain plugin pointers/native references, or return addresses. Host supports packaged native artifacts through build, validation, materialization, and standard search-path setup; linker/symbol/version failures follow existing Operation failure semantics.

#### Scenario: Plugin-owned binding executes

- **WHEN** plugin code calls a packaged native binding
- **THEN** plugin/module owns the binding and native lifetime while Host does not bind symbols or retain the reference

### Requirement: Generated SPI is not author API

Generated descriptor/codec/client/dynamic adapter/ref collector/guard/hydration/dispatcher MAY be JVM public for ClassLoader access but SHALL live in generated SPI and be created by KSP. Author implementations SHALL not manually implement them.

#### Scenario: Host loads generated dispatcher

- **WHEN** admission resolves its declared generated class
- **THEN** Host supplies internal adapters and the dispatcher calls the typed author method
