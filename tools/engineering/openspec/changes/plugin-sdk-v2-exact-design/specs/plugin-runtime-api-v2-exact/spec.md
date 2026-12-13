## ADDED Requirements

### Requirement: Public SDK exposes typed Operation proxies

Public SDK SHALL expose Operations.resolve<T>() and generated proxies preserving each contract function as ordinary or suspend. Public SDK SHALL NOT expose OperationClient, OperationExecutor, OperationCatalog, public Service lookup or caller-owned proxy close.

#### Scenario: Caller invokes a suspend contract

- **WHEN** a caller resolves a suspend Operation contract in its active isolation domain
- **THEN** it receives a typed proxy with the same suspend signature
- **AND** Host routes the call to the saved caller/domain/shape binding

### Requirement: Operation supports functions and classes

@Operation SHALL support top-level functions, ordinary instance members, Kotlin object/companion, JVM/Java static functions and whole class contracts. Ordinary instance implementations SHALL be supplied by an explicit @Contribution implementation or factory; annotating a member alone SHALL NOT trigger hidden construction.

#### Scenario: Existing instance is factory-bound

- **WHEN** a plugin contributes a factory returning an existing implementation instance
- **THEN** every published Operation on that instance uses the explicit binding
- **AND** Host does not construct a second hidden parent object

### Requirement: Contract class and shape are the authority

Generated contract class/interface and its same-source descriptor SHALL be the only contract authority. Plugin versionCode SHALL NOT decide contract compatibility. Same identity and shape SHALL merge; same identity with different shape SHALL conflict.

#### Scenario: Compatible feature is added

- **WHEN** a developer needs a new callable function without breaking an existing class contract
- **THEN** the developer publishes a new single-function contract
- **AND** existing bindings remain unchanged

### Requirement: Extension Point is an ordinary interface

An interface annotated @ExtensionPoint SHALL define a SINGLE or MULTIPLE point. Implementations and explicit factories SHALL use one @Contribution form. ExtensionArea SHALL remain flat and SHALL NOT create nested registries or Provider-specific contribution kinds.

#### Scenario: SINGLE has multiple effective implementations

- **WHEN** activation resolves more than one effective contribution for a caller/domain SINGLE point
- **THEN** Host reports a binding conflict before use
- **AND** the caller does not implement ambiguity handling

### Requirement: PluginContext excludes Container

PluginContext SHALL expose Operations, Extensions, ResourceLibrary, ArtifactStore, PluginStorage, PluginFiles, scoped DataStore<Preferences> and Log4j2 Logger. It SHALL NOT expose Container or RunHost physical APIs.

#### Scenario: Plugin UI obtains its context

- **WHEN** Host renders plugin Compose UI
- **THEN** LocalPluginContext provides ordinary plugin capabilities
- **AND** UI cannot obtain a Container from that context

### Requirement: AttackSession owns Q and attack orchestration

AttackDefinition SHALL be a contribution to the Host global MULTIPLE Attack point and SHALL create one core-owned AttackSession. AttackSession SHALL provide getQ(), execute(bound Container) and final onResult(OperationOutcome<R>). Host SHALL not inspect or rewrite Q.

#### Scenario: Host starts an attack

- **WHEN** preparation succeeds and the user presses the Host run button
- **THEN** Host binds the globally selected App or Shizuku Container
- **AND** passes it to AttackSession.execute
- **AND** the core plugin invokes its published Operation through that Container

### Requirement: Container is the only standard attack execution route

Container SHALL map OperationRef<Q,R> plus complete Q to the selected RunHost carrier. A delivered business result is returned as OperationOutcome<R>. Cooperative cancellation SHALL request plugin stop; Host SHALL NOT require OperationControl, a mandatory decision RPC or immediate process kill.

#### Scenario: Plugin needs internal retry confirmation

- **WHEN** an AttackSession chooses to ask the user before another internal retry
- **THEN** the core/plugin UI may implement that control flow
- **AND** the ordinary Container contract remains unchanged

### Requirement: Infrastructure failure stays outside business outcome

Worker death, panic or transport interruption that prevents delivery of an OperationOutcome SHALL be reported separately as RunInfrastructureFailure. Host SHALL close run occupancy and expose the failure to the AttackSession/UI observation surface; it SHALL NOT synthesize R or OperationOutcome.

#### Scenario: RunHost transport closes before terminal

- **WHEN** the RunHost transport closes without a business terminal
- **THEN** Host releases the run occupancy and reports RunInfrastructureFailure
- **AND** the AttackSession/UI observes no fabricated business outcome

### Requirement: Host cleanup does not rewrite business outcome

Payload, Finish, domain cleanup and R SHALL remain inside plugin Operation/Attack semantics. Host runtime cleanup failure SHALL be logged internally and SHALL NOT create RunCleanupFact, cleanup verdict or a replacement outcome.

#### Scenario: Runtime close fails after successful attack

- **WHEN** the plugin has returned a successful OperationOutcome<R> and later Host close work fails
- **THEN** the successful outcome remains the business result
- **AND** the close failure appears only in diagnostics/logging

### Requirement: Dynamic access reaches only published Operations

PluginProxy MAY expose published Operations of an exact PluginInstallationRef to Custom/advanced callers. It SHALL NOT expose implementation reflection as a hidden API. Same-process contracts MAY use native/JNA types; cross-process invocation is limited only by physical transportability.

#### Scenario: Custom selects a specific backend version

- **WHEN** Custom resolves an enabled PluginInstallationRef explicitly
- **THEN** it can invoke that version's published low-level Operation
- **AND** ordinary caller/domain bindings remain unaffected

### Requirement: Generated SPI is not author API

KSP/Gradle SHALL generate contract descriptors, proxies, dispatchers, instance bindings and module registration. Plugin authors SHALL NOT be required to implement Generated SPI, OperationClient or Host service interfaces manually.

#### Scenario: Author marks an implementation

- **WHEN** a plugin author annotates a supported function or class
- **THEN** generated build output supplies its proxy and dispatcher glue
