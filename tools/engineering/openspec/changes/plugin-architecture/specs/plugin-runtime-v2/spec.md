## ADDED Requirements

### Requirement: ExtensionArea and ServiceContainer are the standard call path

Host/plugins SHALL declare extension points, extensions and scoped services in descriptors. ExtensionArea SHALL handle discovery/order/lazy instantiation; ServiceContainer SHALL handle typed lookup/scope/lifecycle. Trusted plugins SHALL NOT require a parallel generic capability-permission runtime.

#### Scenario: Middleware calls a Tool

- **WHEN** its required dependency and target are satisfied
- **THEN** it resolves the typed extension/service through the ordinary container and invokes its finite API

### Requirement: Runtime behavior uses ordinary plugin contributions

Tool, Source/Repository and AttackDefinition SHALL be ordinary Plugin contributions, not mutually exclusive Plugin kinds or a universal runtime role. Host owns the task shell and AttackRun; AttackDefinition SHALL NOT own the full run page or product terminal.

#### Scenario: A plugin provides an extraction algorithm and attack entry

- **WHEN** its Tool has no UI and its AttackDefinition contributes attack inputs/display
- **THEN** Host composes the source and attack contributions while retaining AttackRun and Session ownership

### Requirement: Public operations project normal typed services

Host SHALL register generated `ghostlock.operationSurface` descriptors/dispatchers against the same RUN_SESSION typed services used by ordinary callers. Functions promised to other plugins or Custom SHALL be explicitly published; private helpers SHALL not be discovered by reflection.

#### Scenario: Typed and dynamic callers invoke one method

- **WHEN** a dependent plugin calls the typed interface and Custom calls the matching OperationRef
- **THEN** both reach the same scoped service implementation and declared result semantics

### Requirement: AttackRun freezes complete product input

Host SHALL freeze the root Operation's one typed request `Q` and its generated collector refs, authoritative configuration/artifact file snapshots, Host Payload/Finish, exact plugin/module closure, loader order, file digests, locale and execution domain. Install/update/disable SHALL affect a later PluginSet, not mutate an active AttackRun or Session.

#### Scenario: Plugin updates during attack

- **WHEN** a newer version becomes selected
- **THEN** the active AttackRun retains its exact old closure and immutable inputs

### Requirement: AttackRun alone publishes the product terminal

An attack root Operation SHALL remain public to ordinary callers; a direct call returns only OperationOutcome. Session Finished SHALL seal only that attempt facts. AttackRun SHALL retain per-attempt facts and publish one product terminal only after deciding no successor will be created.

#### Scenario: Earlier attempt fails and a later retry succeeds

- **WHEN** a retryable business failure is followed by a successful successor Session
- **THEN** the final projection may reflect the successful attempt while preserving the earlier attempt's facts

#### Scenario: Session finishes before retry decision

- **WHEN** one Session reaches Finished while AttackRun may create a successor
- **THEN** no product terminal is published until AttackRun decides there is no successor

#### Scenario: Retry succeeds after business failure

- **WHEN** a later Session succeeds after an earlier retryable business failure
- **THEN** the final projection may reflect that success but earlier attempt facts remain unchanged

#### Scenario: Safety fact remains unresolved

- **WHEN** access cutoff, cleanup safety or another required resource fact remains unknown
- **THEN** AttackRun SHALL NOT create a successor or publish final success

### Requirement: Carrier liveness and access cutoff gate Session finish

Each platform carrier SHALL have a still-living owner that confirms worker access cutoff. Host loss SHALL cause worker self-termination or termination by a still-living external owner; old Sessions SHALL NOT reconnect or recover.

#### Scenario: Host loses contact before worker termination is confirmed

- **WHEN** worker access to Session resources may continue
- **THEN** Session remains Cleaning and retains those resources; no successor or product success is allowed

#### Scenario: Access cutoff is not confirmed

- **WHEN** the carrier has not confirmed natural termination or authoritative termination and observed death
- **THEN** Session SHALL retain resources, file/PluginSet leases and slot isolation, and SHALL NOT become Finished or allow a successor

### Requirement: Carrier-specific proof precedes implementation claims

App UID, Shizuku and Desktop exact mappings SHALL each identify their still-live owner and prove natural worker termination or authoritative terminate-and-observe-death, including Host loss. These are design/implementation blockers, not claims of existing behavior. If a carrier cannot prove liveness and access cutoff, it remains an exact blocker and `NOT_RUN`.

#### Scenario: Carrier owner or cutoff capability is unresolved

- **WHEN** an App UID, Shizuku or Desktop carrier mapping lacks that proof
- **THEN** no Session finish/release/successor is permitted and its implementation/runtime evidence remains NOT_RUN

### Requirement: Host restart never resumes an old Session

Host restart SHALL conservatively attribute an old RunAttempt as UNKNOWN history. Host SHALL NOT reconcile terminal snapshots or reboot handoffs into a resumed Session, transfer old Session ownership to a new Host, reconnect or replay old work. A newly accepted attack SHALL use a distinct AttackRun.

#### Scenario: Host starts while an old worker may have survived

- **WHEN** startup discovers an old attempt without current Session ownership
- **THEN** it records or displays UNKNOWN history and does not adopt or resume the old Session

### Requirement: Plugin owns native execution

Host SHALL provide a declared native path inside the verified run workspace. Plugin Kotlin/JNA SHALL own mapping/load/call/close. Public NativeBinding/JNA-backed methods SHALL be formal Operations; Host SHALL not expose or retain JNA objects or pointers.

#### Scenario: Custom requests an address write

- **WHEN** the plugin has explicitly published that Operation
- **THEN** the provider plugin performs it under the normal RUN_SESSION lifecycle

### Requirement: Single root request is the run input authority

Host SHALL collect completed Load Configuration inputs by generated request-slot identity. The AttackDefinition-associated assembler SHALL combine them with options into `Q`, the sole run-ref authority. Provider production/extraction/download SHALL finish before Run; Run SHALL only assemble, validate and freeze completed inputs, never invoke a Provider. Host SHALL NOT duplicate refs in launch lists. The worker SHALL hydrate annotated Documents before the single-parameter root call.

#### Scenario: 43499 profile run

- **WHEN** Host freezes a valid 43499 `Q` with a profile ConfigurationRef
- **THEN** the worker validates exact owner/type/digest, predecodes the Document and calls `method(request)` with that hydrated `Q`
