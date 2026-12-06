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

Session SHALL remain Cleaning until worker access cutoff is confirmed and its cleanup disposition is sealed. Before cutoff, resources and leases remain retained and isolated, and no successor is allowed. A sealed cleanup disposition may be success, failed, unknown or unreachable; non-safe dispositions still block successor and product SUCCESS.

#### Scenario: Worker or carrier disconnects while work may still be accessing resources

- **WHEN** worker/plugin safe self-exit is not confirmed, or actual death/absence after a crash remains unobserved
- **THEN** Session stays Cleaning and retains all resources that could still be accessed; no successor or Finished transition occurs

#### Scenario: Worker is unreachable before cleanup completes

- **WHEN** transport loss, crash or death makes the worker and its plugin stop handler unreachable
- **THEN** Host SHALL NOT send a stop or cleanup request to that worker, SHALL seal cleanup as UNKNOWN, FAILED or UNREACHABLE, and SHALL close only Host-side resources/logging while waiting for actual death or trusted OS absence

#### Scenario: Cutoff is confirmed with unknown cleanup

- **WHEN** actual worker death or trusted OS absence confirms cutoff but cleanup could not be observed
- **THEN** Session MAY become Finished after sealing UNKNOWN/FAILED/UNREACHABLE cleanup facts, but SHALL NOT create a successor or project product SUCCESS

#### Scenario: Carrier owner cannot confirm cutoff

- **WHEN** worker safe self-exit after plugin cleanup is not confirmed, or actual death/absence cannot be observed after a crash
- **THEN** Session SHALL NOT become Finished or release resources/file/PluginSet leases/slot isolation

#### Scenario: Host is lost while worker is still active

- **WHEN** the worker remains capable of dangerous work after Host loss
- **THEN** the worker/plugin stop path performs safe cleanup and self-terminates; an external owner may observe that exit, but SHALL NOT use forced termination as normal cancellation or evidence of cleanup safety; the system does not reconnect or resume the Session

### Requirement: Platform carrier owners prove liveness before implementation

App UID, Shizuku and Desktop mappings SHALL each prove a still-living owner and a confirmed worker access-cutoff path, including Host loss. This is a pre-implementation gate and makes no claim that current carriers satisfy it.

#### Scenario: Carrier mapping lacks a proven live owner

- **WHEN** an App UID, Shizuku or Desktop mapping cannot establish a surviving owner and confirmed access cutoff
- **THEN** that carrier is an exact blocker, no Session release/successor is permitted, and its implementation/runtime evidence remains NOT_RUN

#### Scenario: Host is lost for an active worker

- **WHEN** Host becomes unreachable before worker termination
- **THEN** the worker/plugin stop path safely cleans up and self-terminates; an external owner only observes actual exit/death. A force-kill, if explicitly triggered, is abnormal, potentially unsafe, non-success, and does not satisfy cleanup safety; the old Session is not reconnected or restored

### Requirement: Restart does not recover old Sessions

Host restart SHALL treat any old RunAttempt conservatively as UNKNOWN history. It SHALL NOT reconcile a durable worker terminal snapshot or reboot handoff into a resumed Session, transfer ownership to a new Host, or reconnect/replay old work. A newly accepted attack is a distinct AttackRun.

#### Scenario: Host restarts while a worker might have survived

- **WHEN** startup discovers an old attempt without current live Session ownership
- **THEN** Host records or displays UNKNOWN for that old attempt and does not adopt, reconnect or resume its Session

### Requirement: Restart admission fences a possibly live worker in the same slot

After Host restart, Host SHALL block same-slot AttackRun admission while an old worker may live. Admit only after actual worker death or trusted OS absence is proven and slot isolation is released. An external owner only observes exit/death; it does not terminate the worker to release the fence. Do not recover, adopt, reconnect, replay or reconcile the old Session.

#### Scenario: A new Host requests a slot with an unresolved old attempt

- **WHEN** startup classifies an old RunAttempt as UNKNOWN and its worker may still access the same carrier/domain/resource slot
- **THEN** the new AttackRun is not admitted to that slot until worker death and isolation release are proven; the old Session remains unrecovered

#### Scenario: Old worker death and slot release are proven

- **WHEN** a live external owner observes actual worker exit/death, or trusted OS absence confirms death, and the slot's resource isolation is released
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

- **WHEN** the approved per-Session flow is mapped to an Operation decision request while its Session is Running
- **THEN** WorkerEvent.DecisionRequest and HostCommand.DecisionResponse travel on the same Session call without changing method(Q)

#### Scenario: Current H5 has no plugin-side decision request entry

- **WHEN** the current H5 `method(Q)` invocation has no reachable plugin API or call site that can initiate DecisionRequest
- **THEN** the decision-message mapping remains a separate exact blocker and `NOT_RUN`; this target flow does not claim that current Operations can emit the event or introduce a new API

### Requirement: Session control uses the existing kRPC call

HostCommand SHALL contain only Cancel and DecisionResponse. WorkerEvent SHALL contain Started, necessary Progress, DecisionRequest and the minimum Session result/terminal event. A normal Cancel SHALL be sent over the existing Session call while Host keeps that call open for the worker result; it SHALL NOT cancel the kRPC call or kill the worker. No second Operation parameter, generic envelope or replay is added.

#### Scenario: Session is cancelled

- **WHEN** Host cancels an active Session
- **THEN** HostCommand.Cancel reaches the existing RUN_SESSION stop hook; the plugin stops dangerous work at a safe point, performs domain cleanup, and reports its existing Operation result before the call closes

The plugin cleanup gate SHALL be at-most-once. The Host records that result and performs only Host-side resource/logging/cutoff closure; it does not invoke domain cleanup a second time. Worker/plugin safe stop and self-exit after cleanup are required for normal Cancel and Host-loss handling. A force-kill, if separately triggered, is abnormal, potentially unsafe and non-success; it SHALL NOT prove cleanup safety or qualify a carrier as supported.

#### Scenario: The Session transport is lost unexpectedly

- **WHEN** the bidirectional call is lost before the worker reports its result
- **THEN** Host records worker cleanup as UNKNOWN or FAILED and creates no successor until carrier access cutoff is confirmed

### Requirement: Android carrier death follows bounded Session cleanup

App UID and Shizuku workers SHALL use the plugin stop handler for at-most-once cleanup and self-exit when reachable after Host callback death. If unreachable, crashed or dead, Host SHALL send no cleanup request and record UNKNOWN/FAILED/UNREACHABLE. Existing kill/missing callback paths remain gaps; Shizuku and Desktop stay NOT_RUN pending safe-exit and observed-cutoff proof.

#### Scenario: App UID Host callback dies

- **WHEN** the worker still holds an active root invocation
- **THEN** it does not accept Continue, performs at-most-once cleanup through the reachable plugin stop handler, seals its local cleanup disposition, safely self-exits and lets the owner observe Binder death; restart does not recover the Session
