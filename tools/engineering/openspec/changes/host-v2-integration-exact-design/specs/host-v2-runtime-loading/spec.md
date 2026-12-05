## ADDED Requirements

### Requirement: H5 runtime mechanisms remain migration assets

The exact dependency closure, verified materializer, PluginPaths, independent loaders, scoped services, OperationRegistry, finite run session and reverse cleanup implemented by H5 SHALL remain reusable. Historical Backend-primary-result, typed-JSON snapshot and no-transport assumptions SHALL NOT define production H6.

#### Scenario: H6 starts implementation

- **WHEN** a production run contract is requested
- **THEN** implementation waits for the approved AttackRun/Session mapping and applicable carrier evidence; Repository, Source, Operation, PluginSet, file-lease and logging contracts remain valid migration assets

### Requirement: AttackRun is the sole product-terminal publisher

Only a Host-owned AttackRun SHALL publish a GhostLock product terminal. A generic root Operation SHALL return only its OperationOutcome, including when Custom or another ordinary caller invokes it directly. AttackRun SHALL combine the root attempt, frozen Payload/Finish, cleanup and carrier facts, and SHALL publish exactly one product terminal only after deciding that no successor Session will be created.

#### Scenario: Session reaches Finished while retry remains possible

- **WHEN** one Session's access has ended and its cleanup facts are collected
- **THEN** Session Finished seals only that Session/attempt's terminal and resource facts; it does not publish or imply an AttackRun product terminal

#### Scenario: Retry succeeds after a retryable business failure

- **WHEN** an earlier Session records a retryable business failure and a later successor produces success
- **THEN** the product projection MAY use the successful successor, while retaining every earlier Session fact in AttackRun attempt history

#### Scenario: A required fact or access cutoff is unknown

- **WHEN** root, Payload, Finish, cleanup, carrier access cutoff or another required product fact remains unknown or unsafe
- **THEN** Host SHALL NOT create a successor or publish final success; the uncertainty remains in attempt history and constrains the final product terminal

### Requirement: Attempt history retains per-Session facts

Host SHALL attribute each Session's root, Payload, Finish, cleanup and carrier facts to that individual attempt/session in AttackRun history. A retry MAY supersede a retryable business outcome for the eventual product projection but SHALL NOT erase or rewrite prior attempt facts. Unconfirmed access cutoff, cleanup safety failure or other unresolved resource safety fact SHALL block successor creation and final success.

#### Scenario: A later attempt resolves a business failure

- **WHEN** an earlier attempt failed for a retryable business reason and a later attempt succeeds
- **THEN** both attempts remain independently observable, and only the AttackRun projection applies retry policy to choose the eventual product result

### Requirement: Product SUCCESS uses one complete Session fact cohort

AttackRun product `SUCCESS` SHALL use one selected successful Session/attempt cohort. Its root, required Payload, Finish, cleanup safety and carrier-cutoff facts SHALL originate in that cohort. Earlier attempts SHALL NOT fill later gaps. Retry may replace only a retryable business-failure projection when the successor has a complete cohort, preserving all history. Cross-attempt composition requires a separately approved explicit protocol.

#### Scenario: Later attempt lacks a required fact present earlier

- **WHEN** the selected later attempt lacks a required root, Payload, Finish, cleanup or carrier fact that exists in an earlier Session
- **THEN** the earlier fact SHALL NOT fill the later cohort, and Host SHALL NOT publish product SUCCESS

#### Scenario: Later attempt supplies a complete legal cohort

- **WHEN** root, required Payload, Finish, cleanup and carrier cutoff facts all belong to one later Session and satisfy success
- **THEN** the later cohort may supersede only the retryable business failure projection, retaining every prior Session fact

### Requirement: Session cleanup confirms carrier access cutoff

Session SHALL remain Cleaning until a live carrier owner confirms worker access cutoff. Before cutoff, resources and leases remain retained and isolated, and no successor is allowed.

#### Scenario: Worker or carrier disconnects while work may still be accessing resources

- **WHEN** Host has not confirmed natural worker termination or authoritative termination and observed death
- **THEN** Session stays Cleaning and retains all resources that could still be accessed; no successor or Finished transition occurs

#### Scenario: Carrier owner cannot confirm cutoff

- **WHEN** neither worker natural termination nor authoritative termination with observed death is confirmed
- **THEN** Session SHALL NOT become Finished or release resources/file/PluginSet leases/slot isolation

#### Scenario: Host is lost while worker is still active

- **WHEN** the worker remains capable of dangerous work after Host loss
- **THEN** a surviving worker owner causes natural self-termination or an external owner terminates and observes worker death; the system does not reconnect or resume the Session

### Requirement: Platform carrier owners prove liveness before implementation

App UID, Shizuku and Desktop mappings SHALL each prove a still-living owner and a confirmed worker access-cutoff path, including Host loss. This is a pre-implementation gate and makes no claim that current carriers satisfy it.

#### Scenario: Carrier mapping lacks a proven live owner

- **WHEN** an App UID, Shizuku or Desktop mapping cannot establish a surviving owner and confirmed access cutoff
- **THEN** that carrier is an exact blocker, no Session release/successor is permitted, and its implementation/runtime evidence remains NOT_RUN

#### Scenario: Host is lost for an active worker

- **WHEN** Host becomes unreachable before worker termination
- **THEN** the worker self-terminates or an external still-living owner terminates it and observes death; the old Session is not reconnected or restored

### Requirement: Restart does not recover old Sessions

Host restart SHALL treat any old RunAttempt conservatively as UNKNOWN history. It SHALL NOT reconcile a durable worker terminal snapshot or reboot handoff into a resumed Session, transfer ownership to a new Host, or reconnect/replay old work. A newly accepted attack is a distinct AttackRun.

#### Scenario: Host restarts while a worker might have survived

- **WHEN** startup discovers an old attempt without current live Session ownership
- **THEN** Host records or displays UNKNOWN for that old attempt and does not adopt, reconnect or resume its Session

### Requirement: Restart admission fences a possibly live worker in the same slot

After Host restart, a possibly live old worker with unconfirmed cutoff SHALL block a distinct AttackRun from its same carrier/domain/resource slot. Admission requires proof of worker death by self-termination, observed termination by a still-living external owner, or trusted OS absence, and confirmation that old slot isolation is released. Otherwise the carrier/slot SHALL remain blocked and `NOT_RUN`. This safety fence SHALL NOT recover, adopt, reconnect, replay or reconcile the old Session.

#### Scenario: A new Host requests a slot with an unresolved old attempt

- **WHEN** startup classifies an old RunAttempt as UNKNOWN and its worker may still access the same carrier/domain/resource slot
- **THEN** the new AttackRun is not admitted to that slot until worker death and isolation release are proven; the old Session remains unrecovered

#### Scenario: Old worker death and slot release are proven

- **WHEN** death is confirmed by a live external owner, worker self-termination, or trusted OS absence and the slot's resource isolation is released
- **THEN** Host MAY admit a distinct AttackRun without adopting or resuming the old Session

### Requirement: Existing Android and Desktop resource contracts remain scoped

Android SHALL map HOST and SHIZUKU_SHELL to the existing App UID and Shizuku IRunHost lifecycles. Both SHALL receive exact metadata and read-only PFD-backed files, build a private digest-checked workspace and run the same plugin runtime. Desktop topology SHALL remain platform-private and SHALL NOT become another execution domain. Repository/Source/Operation/PluginSet, immutable file lease and logging contracts retain their independent ownership and meaning.

#### Scenario: Shizuku cannot read app-private paths

- **WHEN** Host prepares a shell-domain run
- **THEN** the worker copies verified PFD contents into its private workspace instead of resolving source paths

### Requirement: Plugin owns all native binding

Only plugin Kotlin/JNA code SHALL load or call declared native libraries resolved beneath its verified module workspace. Host SHALL provide PluginPaths and lifecycle ownership but SHALL NOT bind plugin SOs or expose Host-owned JNA objects.

#### Scenario: Plugin requests undeclared native library

- **WHEN** its module asks for an unowned logical library name
- **THEN** resolution fails before a path or native handle is returned

### Requirement: OperationRegistry routes only published operations

OperationRegistry SHALL admit only generated descriptors/dispatchers tied to the same RUN_SESSION implementation, enforce execution domain and frozen-resource membership before provider entry, invoke an entered call at most once and retain minimal operation facts without request/result secrets.

#### Scenario: Process dies after native entry

- **WHEN** no valid operation outcome survives
- **THEN** Host records the attempt's Operation effect as UNKNOWN, preserves independent cleanup facts and never retries automatically without first ending the old Session

### Requirement: Diagnose remains behind the atomic production gate

Until the AttackRun/Session exact mapping and each applicable carrier owner/cutoff proof, caller migration and required gates pass, diagnostic-v1 SHALL remain the only production runtime. Diagnose v2 SHALL use the same AttackRun/Session path as other ordinary plugin contributions and receive no special result, log or Host-native path.

#### Scenario: Any carrier or replacement gate remains NOT_RUN

- **WHEN** production cutover readiness is evaluated
- **THEN** v1 stays authoritative and the v2 Diagnose path remains non-production

### Requirement: Runtime invokes complete Q through the Session flow

The H5 runtime SHALL invoke the selected ordinary root once with the AttackRun's frozen complete Q through the per-Session execution flow. The Operation SHALL retain its existing single-parameter `method(Q)` and `OperationOutcome<Result>` contract.

#### Scenario: Worker hydrates an attack request

- **WHEN** all Q refs match their frozen owner/type/revision/digest
- **THEN** the binder hydrates Q once, the same dispatcher enters the root once, and no parallel Payload/Finish input exists

#### Scenario: Worker requests an inner decision

- **WHEN** the Operation requests a decision while its Session is Running
- **THEN** WorkerEvent.DecisionRequest and HostCommand.DecisionResponse travel on the same Session call without changing method(Q)

### Requirement: Session control uses the existing kRPC call

HostCommand SHALL contain only Cancel and DecisionResponse. WorkerEvent SHALL contain Started, necessary Progress, DecisionRequest and the minimum Session result/terminal event. kRPC provides call correlation/cancellation; no second Operation parameter, generic envelope or replay is added.

#### Scenario: Session is cancelled

- **WHEN** Host cancels an active Session
- **THEN** cancellation travels through the existing call and the worker still follows Session cleanup

### Requirement: Android carrier death follows bounded Session cleanup

App UID and Shizuku workers SHALL treat Host callback death as Stop, attempt domain cleanup through the same at-most-once gate, stop logging, self-terminate and expose process death as cutoff. Current direct App UID kill and Shizuku's missing callback-death cleanup remain migration gaps. Shizuku SHALL remain NOT_RUN until a real owner/absence proof is verified; Desktop remains a separate TODO.

#### Scenario: App UID Host callback dies

- **WHEN** the worker still holds an active root invocation
- **THEN** it does not accept Continue, attempts cleanup, ends the process and lets a surviving Host observe Binder death; restart does not recover the Session
