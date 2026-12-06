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

### Requirement: One-shot worker configures native search paths before plugin code

Only a one-shot worker for one attempt/frozen set SHALL set process `jna.library.path` before plugin/JNA class loading and exit after the attempt. APK/Host runtime SHALL omit JNA; App, long-lived Host and reusable RunHost SHALL NOT set the property. Its value SHALL contain only verified/materialized packaged-native directories from the actual frozen closure, which standard JNA resolution prioritizes without disabling ordinary fallback.

#### Scenario: Worker configures exact materialized directories

- **WHEN** preparation succeeds for a frozen closure whose verified native entries occupy unique materialized directories
- **THEN** the worker calls `System.setProperty("jna.library.path", exactMaterializedDirsJoinedByFilePathSeparator)`; plugin-supplied JNA reads it on uncached lookup and prioritizes those packaged dirs, then may use ordinary platform/system/Android/classpath lookup; the property contains only those packaged dirs, is not restored/reused, and does not prove final resolved bytes or linker/symbol success

#### Scenario: Worker rejects incomplete packaged native preparation

- **WHEN** a materialized entry has a mismatched file SHA/target/ELF fact, logicalName/SONAME is ambiguous, or a non-platform `DT_NEEDED` dependency is missing or ambiguous
- **THEN** preparation fails before plugin/JNA class loading

#### Scenario: Standard JNA fallback remains available

- **WHEN** a trusted plugin calls `Native.load` for a platform/system library or classpath resource that is not a packaged native binding
- **THEN** Host does not reject the name during preparation; standard JNA resolution may load it, while any final load failure follows existing Operation failure semantics and Host does not inspect resolved bytes

#### Scenario: Packaged native logicalName is ambiguous

- **WHEN** more than one packaged materialized native entry claims the same logicalName without unique resolution
- **THEN** Host fails preparation before loading plugin code

### Requirement: Plugin owns native execution

Plugin code SHALL use standard JNA `Native.load`. Final linker/symbol/version failures follow existing Operation failure semantics. Android JNA may internally fall back to [`System.loadLibrary`](https://developer.android.com/reference/java/lang/System#loadLibrary(java.lang.String)); authors add no fallback. Host SHALL NOT bind symbols or own pointers.

#### Scenario: Custom calls a published native-backed operation

- **WHEN** Registry admits the formal Operation
- **THEN** the provider plugin owns JNA/native lifetime and Host owns neither its pointer nor symbol mapping

#### Scenario: Plugin loads a platform or classpath library

- **WHEN** a trusted plugin calls `Native.load(logicalName, Binding::class.java)` for a name absent from packaged native bindings
- **THEN** standard JNA resolution may load a platform/system/classpath library; Host does not reject or inspect the final resolved bytes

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
