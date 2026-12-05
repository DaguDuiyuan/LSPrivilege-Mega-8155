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

### Requirement: Product success is bound to one complete attempt cohort

AttackRun product `SUCCESS` SHALL use one selected successful Session/attempt cohort. Its root, required Payload, Finish, cleanup safety and carrier-cutoff facts SHALL originate in that cohort. Earlier attempts SHALL NOT fill later gaps. Retry may replace only a retryable business-failure projection when the successor has a complete cohort, preserving all history. Cross-attempt composition requires a separately approved explicit protocol.

#### Scenario: Later attempt is missing a required Payload result

- **WHEN** an earlier Session has a successful Payload fact but the selected later attempt lacks a required Payload fact
- **THEN** the earlier fact SHALL NOT complete the later cohort, and AttackRun SHALL NOT publish product `SUCCESS`

#### Scenario: Later attempt has a complete successful cohort

- **WHEN** a later Session has same-attempt root, required Payload, Finish, cleanup and carrier cutoff facts that satisfy success
- **THEN** that complete cohort MAY replace an earlier retryable business failure in the final projection while both attempts remain in history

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

### Requirement: Restart admission fences a possibly live old worker

After Host restart, a possibly live old worker with unconfirmed cutoff SHALL block new AttackRun admission to its same carrier/domain/resource slot. Require proof of worker death by self-termination, observed termination by a still-living external owner, or trusted OS absence, and release of old slot isolation before admission. Otherwise that carrier/slot remains blocked and `NOT_RUN`. This safety fence SHALL NOT recover, adopt, reconnect, replay or reconcile the old Session.

#### Scenario: Restarted Host requests a slot with an unresolved old worker

- **WHEN** an old attempt is UNKNOWN and a worker may still access the same carrier/domain/resource slot
- **THEN** the new AttackRun is not admitted to that slot until old-worker death and isolation release are proven; the old Session remains unrecovered

#### Scenario: Old-worker death and isolation release are proven

- **WHEN** a still-living external owner observes termination, the worker self-terminates with authoritative confirmation, or trusted OS absence proves death, and slot isolation is released
- **THEN** a distinct new AttackRun MAY be admitted without adopting or resuming the old Session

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
