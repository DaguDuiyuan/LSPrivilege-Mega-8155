## ADDED Requirements

### Requirement: Extensions and services are typed trusted-plugin APIs

ExtensionArea SHALL provide ordered typed extension instances and ServiceContainer SHALL provide lazy scoped services. Trusted plugin calls SHALL not require a generic capability permission/value protocol.

#### Scenario: Middleware obtains a Tool service

- **WHEN** a Middleware module declares and resolves a required Tool dependency
- **THEN** it receives the declared typed service or Operation without a capability grant transaction

### Requirement: Runtime behavior uses ordinary contributions

Tool, Source/Repository and AttackDefinition SHALL be ordinary Plugin contributions rather than exclusive business roles. Operation, UI, native, resource and configuration repository SHALL remain contributions. Host SHALL own the task shell, AttackRun and bounded Session; an AttackDefinition SHALL associate domain inputs/display with an ordinary root Operation and SHALL NOT own a universal full run page or product terminal.

#### Scenario: A plugin combines extraction and attack contributions

- **WHEN** one installed Plugin includes a Tool and an AttackDefinition
- **THEN** Host composes the respective interactions while retaining source, Session and product-result ownership

### Requirement: Host opens typed source contributions

A Provider SHALL contribute an exact typed source matched by Host to a generated request slot. An external Provider SHALL produce a typed Document or `SourceArtifact` through its one interactive session. Host SHALL commit a valid result before recording a completed slot ref. The Provider owns output correctness; AttackDefinition SHALL NOT enumerate or invoke Providers.

#### Scenario: 43499 opens Extractor source

- **WHEN** the user chooses Extractor in Host Load Configuration
- **THEN** Host opens that exact interactive source session with the generated slot and selected target fingerprint, renders its `Content()`, then invokes its `produce()` after the user completes its inputs; Host passes a complete Document to the 43499 type repository for semantic commit

#### Scenario: Source output is not runnable

- **WHEN** `produce()` fails, is cancelled, returns the wrong type, or its warning is rejected
- **THEN** Host publishes no runnable ref for that result; a result from a superseded session is also discarded

#### Scenario: Source artifact completes

- **WHEN** a Provider returns a complete `SourceArtifact` of the requested kind
- **THEN** Host reads its payload while the session is alive, saves it through controlled Artifact storage, and records the resulting `ArtifactRef` for that slot only after publication

### Requirement: Native remains plugin-owned

Host SHALL provide only verified module-scoped native paths. Plugin Kotlin/JNA SHALL declare, load, invoke and close its own native binding; Host SHALL NOT bind symbols or own pointers.

#### Scenario: Attack contribution loads its declared library

- **WHEN** a RUN_SESSION service requests a declared logical native name
- **THEN** PluginPaths returns only that verified path and the plugin performs the load and call

### Requirement: Public native functions use formal operations

Native-backed functionality intended for other plugins or Custom SHALL be exposed through a generated formal Operation. Raw JNA objects and pointer ownership SHALL remain inside the provider plugin.

#### Scenario: Custom invokes an address write

- **WHEN** a plugin deliberately publishes its address-write method
- **THEN** Custom invokes its generated dispatcher and the provider plugin owns the native call lifecycle

### Requirement: Operation calls use frozen run resources

Run-scoped operations SHALL receive only admitted configuration/artifact file snapshots, declared plugin files and generated request values from the frozen closure. They SHALL NOT consult a live catalog or arbitrary Host path.

#### Scenario: Script requests an unfrozen artifact

- **WHEN** Custom invokes an Operation with an ArtifactRef absent from the frozen run
- **THEN** the generated guard refuses before constructing the target service or entering native code

### Requirement: Operation cancellation preserves unknown effects

Public callers SHALL use finite execute/await semantics. Stop SHALL be cooperative and at most once; process death or a native call that ignores the stop request SHALL retain unknown-effect semantics rather than fabricate rollback. Host SHALL not create a successor while the prior Session may access resources.

#### Scenario: Blocking JNA ignores cancellation

- **WHEN** cancellation is requested after native entry and the worker dies without an outcome
- **THEN** Host records UNKNOWN effect and UNKNOWN/FAILED cleanup, does not treat kill as successful cancellation, and creates no successor until carrier access cutoff is confirmed

### Requirement: Normal AttackRun Cancel uses the existing stop entry

Host SHALL send Cancel over the existing Session Transport and keep the call open for the result. The plugin SHALL use its RUN_SESSION stop hook, stop dangerous work at a safe point, clean native/domain resources, then return its existing Operation result. No new plugin control API is introduced.

#### Scenario: Host sends a normal Cancel

- **WHEN** the Session Transport remains available
- **THEN** the worker returns the existing Operation result after plugin cleanup; direct kill is not treated as normal cancellation or cleanup success

The plugin cleanup gate SHALL be at-most-once. Session records that result; Host closes only Host-side resources, logging producers/barriers and cutoff, without a second domain-cleanup attempt. Normal cancellation and Host loss require worker/plugin safe cleanup followed by self-exit. Crash/death observation may prove cutoff while cleanup stays UNKNOWN/FAILED. Forced termination, if separately triggered, is abnormal, potentially unsafe and non-success; it does not prove cleanup safety or carrier support.

#### Scenario: Transport-to-H5 binding is missing

- **WHEN** no current service connects the Transport Cancel to the existing Session stop hook
- **THEN** exact mapping remains blocked and `NOT_RUN`; the design does not invent a replacement hook

### Requirement: Platform code loaders use sealed installed roots

Android SHALL load admitted DEX/JAR roots from sealed installed or materialized directories; Desktop SHALL use equivalent isolated JVM loaders. Generated Operation descriptors and implementations SHALL resolve under declared module dependencies.

#### Scenario: Android loads a multidex plugin

- **WHEN** a module declares multiple ordered code roots
- **THEN** its loader admits only those verified roots and resolves declared dependency APIs

### Requirement: AttackRun and Session have separate terminal ownership

The implemented H5 primary-operation runtime SHALL remain a migration asset, but production SHALL NOT treat its primary Operation outcome as product success or exclude Host-owned Payload/Finish. Session Finished SHALL seal only that attempt's terminal/resource facts; it SHALL NOT publish a product terminal. AttackRun SHALL publish exactly one product terminal only after deciding no successor Session will be created.

#### Scenario: A retry may follow a finished attempt

- **WHEN** Session Finished seals a retryable business failure and AttackRun has not decided whether to continue
- **THEN** no product terminal exists yet; if a successor succeeds, the earlier attempt remains in history

### Requirement: AttackDefinition maps one complete Q to one ordinary Operation

`AttackDefinition` SHALL contain exact identity, one public root OperationRef, one typed AttackRequestAssembler<Q> and composable domain UI. The assembler SHALL combine completed slot refs, options, PayloadDefinition and FinishDefinition into the root's exact Q. Q SHALL implement AttackRequest. Generated slots remain authoritative; no duplicate root API is allowed.

#### Scenario: Host assembles a 43499 attack request

- **WHEN** profile, plugin options, Payload and Finish are valid
- **THEN** the assembler returns the 43499 Operation's exact Q and admission verifies it against the generated binder and root success type

### Requirement: Payload and Finish use the shared Operation DTO contract

The immutable `PayloadDefinition`, `FinishDefinition` and their item/enumeration contracts SHALL be public SDK Operation DTOs consumed directly by Host state and plugin Q. Host SHALL remove parallel Android-domain definitions. File-bearing items SHALL carry managed ArtifactRef values; picker URIs SHALL be transient import inputs only. Generated Q ref collection SHALL be the sole run file-reference authority.

#### Scenario: Payload contains a user script

- **WHEN** the editor accepts a document URI
- **THEN** Host ingests it into Artifact storage before run admission and places only the ArtifactRef in PayloadDefinition inside Q

### Requirement: Attack roots retain the ordinary single-Q Operation contract

An AttackDefinition root SHALL retain the existing ordinary `method(Q)` contract and existing `OperationOutcome<Result>`/product fact types. It SHALL NOT require an SDK `AttackExecutionFacts` wrapper or a second method argument. Host SHALL invoke the frozen complete Q through its per-Session bidirectional execution call and SHALL remain the only AttackRun product projector.

#### Scenario: Required Payload fails after core entry

- **WHEN** the Operation survives to report a complete fact set
- **THEN** the existing Operation result and Session history retain the observed failure, and Host does not project product SUCCESS without its required same-attempt facts

### Requirement: Per-Session execution carries inner decision messages

Host SHALL invoke `execute(request, hostCommands): Flow<WorkerEvent>` once per Session. HostCommand SHALL contain only Cancel and DecisionResponse; WorkerEvent SHALL contain Started, necessary Progress, DecisionRequest, and the minimum Session result/terminal event. kRPC SHALL provide call correlation and cancellation. This SHALL NOT add an Operation parameter, route/router, direction envelope, generic correlation protocol or replay behavior.

#### Scenario: Custom calls an attack root that asks for a decision

- **WHEN** no Host AttackRun owns interactive decision state
- **THEN** the Session decision owner applies its conservative Stop behavior without changing the ordinary Operation method contract

### Requirement: Inner decision and outer rerun never share state

An inner step/race decision SHALL remain in the current invocation, attempt and Running Session. An outer overall rerun SHALL create a successor only after the previous Session Finished and SHALL reuse the AttackRun's frozen complete Q. Old AttackRun terminal, any Q change, a new boot auto trigger or a new external schedule SHALL create a new AttackRun and refreeze Q. The two retry layers SHALL NOT share counter, state, token, deadline or terminal.

#### Scenario: User continues an inner race retry

- **WHEN** Host returns DecisionResponse to a pending WorkerEvent.DecisionRequest
- **THEN** execution resumes inside the same native invocation without creating another attempt

The current H5 `method(Q)`/plugin path has no reachable DecisionRequest initiation entry. DecisionRequest/Response remain target messages on the existing per-Session Transport; plugin-side initiation is an independent exact blocker and `NOT_RUN`, not an implied API or current capability.

### Requirement: Carrier access cutoff gates successor and resource release

Every carrier SHALL prove safe plugin cleanup, worker self-exit and owner-observed cutoff, including Host loss. Crash/death may prove cutoff but leaves cleanup UNKNOWN/FAILED. Forced termination is potentially unsafe, non-success and cannot prove cleanup safety or carrier support. Until cutoff, Session remains Cleaning and retains resources, leases and slot isolation; no Finished/release/successor.

#### Scenario: A carrier cannot prove its liveness owner

- **WHEN** App UID, Shizuku or Desktop mapping lacks an owner/cutoff proof
- **THEN** the mapping remains an exact blocker and `NOT_RUN`; no successor or terminal success is permitted

### Requirement: Host restart does not resume an old Session

Host restart SHALL classify old RunAttempt data conservatively as UNKNOWN history. It SHALL NOT reconcile worker terminal snapshots or reboot handoffs, transfer ownership, reconnect, replay or recover an old Session.

#### Scenario: Host starts while a worker may survive

- **WHEN** startup encounters an old attempt without current live Session ownership
- **THEN** it records or displays UNKNOWN and does not adopt or resume that Session

### Requirement: Preparation runtime is removed rather than renamed

Replacement API SHALL remove `PreparationTool`, `PreparationManager`, `PreparationSession`, `PreparationContext`, `PREPARATION_SESSION` and its child-run route. Provider SHALL call Tool Operations only through the Host-source-session-owned finite `OperationExecutor`, which opens and closes a normal child RUN_SESSION. Source UI SHALL receive no directly dispatchable `OperationRegistry` or RUN_SESSION scope. AttackRun root launch remains owned by RunHost.

#### Scenario: Extractor needs a native algorithm

- **WHEN** Middleware requests extraction
- **THEN** it calls the admitted Tool Operation and does not start a parallel Preparation runtime

### Requirement: OperationExecutor does not become a second workflow engine

OperationExecutor SHALL accept one generated typed OperationClient, typed request and domain; the request encoder SHALL collect its configuration/artifact refs. It SHALL NOT select Middleware, publish Documents, persist configuration or expose polling.

#### Scenario: Source attempts a root attack Operation

- **WHEN** a source session calls its executor with a root Operation ref
- **THEN** Host rejects the call before constructing a dispatcher; source UI cannot obtain the ordinary `OperationRegistry` to bypass that boundary

#### Scenario: Extraction Operation completes

- **WHEN** the Tool returns a Document DTO
- **THEN** the KSP-generated source client validates descriptor/owner/success type and decodes it in the caller contract loader before Provider receives it; only the repository may commit it

### Requirement: OperationExecutor belongs to its parent UI generation

OperationExecutor SHALL derive child closures from the Host source UI's fixed PluginSet. Caller cancellation SHALL stop/await/close only that child. Source-session close SHALL reject calls, stop/await/close children, and retain the UI lease until they terminate; cleanup failure SHALL produce UNKNOWN without skipping cleanup. An accepted AttackRun has a separate Session owner and generation lease through confirmed access cutoff and attempt disposition.

#### Scenario: Plugin update occurs during extraction

- **WHEN** installed selection changes while the old page has an in-flight Tool Operation
- **THEN** that child keeps the old exact generation and the old generation remains retained through terminal cleanup

### Requirement: Typed Operation clients share one generated value contract

KSP SHALL generate a source-side OperationClient for every Operation in addition to its destination dispatcher. A Configuration Document used as an Operation request or result SHALL also satisfy the supported Operation DTO algebra and SHALL be defined by a shared contract module. Provider SHALL NOT hand-code a second OperationValue codec.

#### Scenario: Destination returns the wrong DTO owner

- **WHEN** the encoded success value names another plugin or module owner
- **THEN** the generated client refuses it before repository create or update

### Requirement: Root Operation has one complete request authority and generated hydration

KSP SHALL encode exactly one business request Q and invoke the same Operation after binder hydration. EncodedOperationRequest SHALL remain the sole ref list. Q SHALL carry options, configuration/artifact refs, PayloadDefinition and FinishDefinition. Hydration SHALL validate owner/type/revision/digest before service/native construction. Inner decisions SHALL travel through the Session execution flow, never through a second Operation argument.

#### Scenario: 43284 uses its current embedded KO

- **WHEN** the existing 43284 implementation runs with its build-time `.incbin` KO
- **THEN** the KO remains embedded in native and Host does not freeze it as an external ArtifactRef

#### Scenario: A future 43284 external KO is selected

- **WHEN** a separately approved future source lets the user select an external KO before Run
- **THEN** Load Configuration completes Provider output and managed-artifact publication, and `Q` carries its ArtifactRef; the KO is not forced into ByteArray or ConfigurationDocument
