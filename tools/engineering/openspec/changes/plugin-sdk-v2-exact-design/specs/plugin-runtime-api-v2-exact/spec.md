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

Advanced SHALL add a read-only dynamic catalog, dynamic descriptor/value and a registry-mediated invoker, reusing the Public Core `OperationRef<Q,R>` without defining a second Operation/ref authority. It SHALL not expose Dispatcher, provider service, reflection or JNA object.

#### Scenario: Custom invokes a public native-backed operation

- **WHEN** descriptor/domain/ref guards pass
- **THEN** Registry reaches the same plugin-owned implementation as typed callers

### Requirement: Direct attack calls never create AttackRun

Custom or another ordinary caller MAY invoke a public attack root with complete Q but SHALL receive only OperationOutcome. AttackRun, outer retry and product terminal remain Host product behavior.

#### Scenario: Lua invokes attack root

- **WHEN** the dynamic request is valid
- **THEN** the call completes ordinarily and creates no AttackRun

### Requirement: One-shot worker prepares native search paths

Only a one-shot worker SHALL set `jna.library.path` from verified packaged-native directories before plugin/JNA loading, then exit after one attempt. APK/Host omit JNA; App, long-lived Host and reusable RunHost do not set the property. Standard JNA prioritizes those dirs but retains fallback. Preparation checks packaged artifact integrity/closure only, not all names plugin code may load or final resolved bytes.

#### Scenario: Worker sets an exact all-name search path

- **WHEN** preparation succeeds for the actual materialized native closure
- **THEN** the worker calls `System.setProperty("jna.library.path", exactMaterializedDirsJoinedByFilePathSeparator)` with only unique verified/materialized packaged-native directories, and does not restore or reuse the property; JNA may still resolve platform/system/Android/classpath libraries normally

#### Scenario: Worker sees incomplete dependency closure

- **WHEN** a packaged entry has mismatched SHA/target/ELF facts, a packaged logicalName/SONAME conflict, or a non-platform private `DT_NEEDED` dependency is missing or ambiguous
- **THEN** preparation fails before plugin construction

### Requirement: Plugin owns native binding and load outcome

Plugin code SHALL call `Native.load(logicalName, Binding::class.java)`. Actual linker/symbol/version errors follow existing Operation failure semantics. Android JNA fallback through `System.loadLibrary` cannot locate arbitrary materialized directories, and plugin authors add no fallback. Host SHALL NOT bind symbols or own pointers. Public native capabilities SHALL be formal Operations.

#### Scenario: Plugin requests a platform or classpath library

- **WHEN** a trusted plugin calls `Native.load` for a platform/system library or classpath resource absent from packaged `nativeLibraries`
- **THEN** Host does not reject the name during preparation; ordinary JNA resolution applies, and Host does not inspect the final resolved bytes

#### Scenario: Packaged library falls back after preferred load fails

- **WHEN** a packaged library is tried first but its load fails and standard JNA fallback finds a compatible same-name library
- **THEN** execution follows ordinary JNA behavior without Host post-load identity checks; if all resolution fails, the existing Operation failure path reports it

### Requirement: Generated SPI is not author API

Generated descriptor/codec/client/dynamic adapter/ref collector/guard/hydration/dispatcher MAY be JVM public for ClassLoader access but SHALL live in generated SPI and be created by KSP. Author implementations SHALL not manually implement them.

#### Scenario: Host loads generated dispatcher

- **WHEN** admission resolves its declared generated class
- **THEN** Host supplies internal adapters and the dispatcher calls the typed author method
