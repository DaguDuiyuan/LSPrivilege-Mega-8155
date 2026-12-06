## ADDED Requirements

### Requirement: Runtime behavior uses ordinary plugin contributions

Tool, Source, Repository and AttackDefinition SHALL be ordinary Plugin contributions. Host SHALL own the shared task shell, source flow, AttackRun, outer retry, Session and product terminal. No universal Consumer runtime/page or parallel definition registry SHALL exist.

#### Scenario: One plugin contributes extraction and attack behavior

- **WHEN** a plugin publishes a UI-free Tool Operation and an AttackDefinition
- **THEN** Host composes each contribution through its ordinary point while retaining run and product ownership

### Requirement: SDK responsibilities have four explicit layers

Public Core SHALL contain typed author contracts. Public Advanced SHALL contain dynamic Operation, configuration-owner and native-bridge contracts. Generated SPI SHALL contain JVM-public generated descriptors/codecs/clients/dispatchers/hydration needed across ClassLoaders. Registry, frozen resources, facts, physical storage, AttackRun/Session and transport SHALL remain Host internal.

#### Scenario: An ordinary Operation author compiles a plugin

- **WHEN** the author declares one typed surface and method
- **THEN** author source does not import OperationValue, Dispatcher, Registry, Binder, RunResources, Facts, RPC or storage transaction types

### Requirement: Q is the complete product execution input

Host SHALL assemble one typed Q from completed source-slot refs, typed parameters, PayloadDefinition and FinishDefinition. One generated binding SHALL validate, encode, collect refs, freeze and hydrate Q. Host SHALL NOT create a product envelope, duplicate ref list or Q-external Payload/Finish authority.

#### Scenario: Payload uses a selected script

- **WHEN** Host ingests the script and constructs Q
- **THEN** Q contains its ArtifactRef and the generated collector is the only run-ref authority

### Requirement: Attack roots remain ordinary Operations

An AttackDefinition SHALL associate one ordinary root `method(Q): OperationOutcome<R>` with typed parameter/request and UI contributions. Custom or another ordinary caller MAY invoke that Operation with a complete Q and SHALL receive only OperationOutcome; it SHALL NOT create AttackRun.

#### Scenario: Custom invokes the 43499 root

- **WHEN** its complete request passes Registry and generated guards
- **THEN** the plugin Operation runs and no Host product terminal is created for that direct call

### Requirement: Host runtime cleanup never rewrites a received outcome

Payload, Finish and plugin domain cleanup SHALL execute inside the Operation and be expressed through the plugin-selected OperationOutcome/result/UI/logs. Host runtime cleanup SHALL be best-effort internal work and SHALL only log diagnostics. RunCleanupFact, per-owner cleanup RPC/assertion/verdict and cleanup-based outcome replacement SHALL NOT exist.

#### Scenario: Decoder close fails after the root returns

- **WHEN** Host has received a valid OperationOutcome and later runtime close fails
- **THEN** the received outcome remains unchanged and the failure appears only in Host diagnostics

#### Scenario: No result survives transport loss

- **WHEN** Host never receives a valid OperationOutcome
- **THEN** Host may record conservative UNKNOWN without fabricating plugin success or failure

### Requirement: Stop, decision and progress are high-level entries

Plugin code SHALL receive narrow stop, Continue/Stop decision and progress entries without transport/session types. Dismiss, unavailable UI, deadline, direct non-AttackRun call or Host loss SHALL resolve an unanswered decision to Stop. Progress SHALL only drive presentation.

#### Scenario: RunPage detaches while a decision is pending

- **WHEN** Host can no longer present the decision
- **THEN** the high-level decision resolves Stop without exposing or transferring transport ownership to Compose

### Requirement: Artifact access is generated and frozen

Before any Provider/service/native construction, Generated SPI SHALL validate every ArtifactRef against Q and the frozen run, reject any ref absent from Q or not matching its declared artifact contract, and forcibly hydrate admitted refs into read-only run handles, streams or controlled paths. Derived paths SHALL remain controlled by Generated SPI. SDK SHALL NOT add a general AttackExecutionContext artifact service, and plugin code SHALL NOT open refs absent from Q.

#### Scenario: Operation requests an unfrozen artifact

- **WHEN** a ref was not collected from Q
- **THEN** Host/generated admission refuses before service or native construction

### Requirement: SDK and Host provide a shared JNA runtime

The GhostLock SDK Maven artifact SHALL expose fixed JNA `5.19.1` via Java-library `api` / Maven compile scope. Android Host/RunHost SHALL depend on the same SDK/runtime and package matching `jnidispatch`. The parent classloader SHALL provide the shared `com.sun.jna` identity. No separate JNA module, `platformRuntime` DSL, or manifest capability is introduced.

#### Scenario: Plugin compiles a JNA binding through SDK

- **WHEN** a plugin module depends on the GhostLock SDK and declares a `Native.load`, `Pointer`, `Structure`, or `Callback` binding
- **THEN** the SDK's transitive compile dependency resolves the fixed JNA API without an additional plugin-side JNA dependency declaration

#### Scenario: Host parent supplies the shared JNA classes

- **WHEN** an ordinary plugin module is loaded under the Host parent classloader
- **THEN** its ordinary JNA references resolve to the Host/SDK `com.sun.jna` classes, while plugin binding objects and plugin native libraries remain plugin/module-owned

### Requirement: Trusted plugin native use is not sandboxed by package metadata

The ordinary package producer SHALL package project outputs, not fat-jar Maven dependencies by default. Manifest `nativeLibraries` and Gradle native bindings SHALL describe delivered artifacts, not callable names. Host MAY validate/materialize declared artifacts and configure standard JNA search paths, but SHALL NOT sandbox trusted native calls or globally reject plugin-shipped/relocated JNA, JNA types, JNI, or other FFI. Plugin authors own duplicate/relocation conflicts.

#### Scenario: Plugin uses a native library outside package declarations

- **WHEN** a trusted plugin uses JNA or another FFI to access a platform/system library, classpath resource, or plugin-owned library not listed in `nativeLibraries`
- **THEN** package metadata does not reject the call; native resolution and any resulting load failure follow the chosen runtime/Operation behavior

#### Scenario: Plugin deliberately packages or relocates JNA

- **WHEN** a trusted plugin includes or relocates JNA or uses JNA `Pointer`, `Structure`, or `Callback` types in its own same-process code
- **THEN** Host does not reject those classes or values through a global package guard; class identity and version conflicts are the plugin author's responsibility

#### Scenario: Same-process plugin group passes a native reference

- **WHEN** an Operation, Extension Point, Service, or Generated SPI participant passes a JNA/native reference to another participant in the same process
- **THEN** the in-process contract may carry that reference and its owner manages lifetime; no global native-type prohibition applies

#### Scenario: RPC crosses a process boundary

- **WHEN** a value must cross an RPC/process boundary
- **THEN** that transport uses a representation it can carry because an in-process object reference itself cannot cross the boundary; this physical limitation does not constrain same-process contracts

### Requirement: Plugin owns native calls; Host does not bind plugin symbols

Plugin code MAY use standard JNA `Native.load` or another native interface. Host SHALL NOT call `Native.load` for plugin bindings, bind plugin symbols, retain plugin pointers/native references, or return addresses to plugin code. Host supports declared packaged native artifacts through build, validation, materialization, and standard search-path setup. Actual linker, symbol, or version failures follow the existing operation failure semantics.

#### Scenario: Plugin calls its own native binding

- **WHEN** plugin code loads a binding or invokes a native reference
- **THEN** plugin/module code owns the binding and native lifetime while Host does not bind symbols or retain the reference

#### Scenario: Android packages the Host JNA native artifact

- **WHEN** the Android Host target resolves its SDK/runtime dependency
- **THEN** the Host target packages the `jnidispatch` artifact matching the SDK JNA version; plugin manifest does not name its physical path or dependency variant

### Requirement: Logger remains native Log4j

PluginContext SHALL return `org.apache.logging.log4j.Logger`; NativeLoggerBridge MAY feed caller-owned native sources into that Logger.

#### Scenario: Plugin receives its logger

- **WHEN** a plugin requests its logger from PluginContext
- **THEN** it receives the native Log4j Logger API

### Requirement: Host loss is worker-local termination, not recovery

The target worker SHALL detect Host loss, resolve pending decision conservatively, request plugin safe stop/domain cleanup when reachable and exit. Host recovery, reconnect/replay, external death-owner protocol, restart slot fence and force-kill orchestration SHALL NOT be designed as part of this contract. Desktop remains a later TODO and SHALL NOT block Android.

#### Scenario: Android Host disappears during a run

- **WHEN** the worker can still execute its local stop path
- **THEN** it cleans up and exits without waiting for a recovered Host; actual behavior remains NOT_RUN until device evidence exists
