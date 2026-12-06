## ADDED Requirements

### Requirement: H5 mechanisms remain internal migration assets

Dependency closure, materializer, PluginPaths, loaders, scoped services, internal Registry and finite run session MAY be reused. They SHALL NOT remain public SDK interfaces or preserve Consumer/semantic-root/cleanup-fact contracts.

#### Scenario: H6 implementation starts

- **WHEN** Host adapts the runtime
- **THEN** typed Core/Generated SPI consume internal Registry/frozen resources without author imports

### Requirement: Runtime invokes one complete Q

Host SHALL invoke the selected root once with AttackRun's frozen complete Q. The Operation SHALL retain `method(Q): OperationOutcome<R>`; no parallel Payload/Finish input, second ref list or second Operation parameter exists.

#### Scenario: Worker hydrates Q

- **WHEN** every ref matches the frozen owner/type/revision/digest
- **THEN** Generated SPI hydrates once and dispatcher enters root once

### Requirement: Host preserves a received OperationOutcome

Host SHALL not create AttackResult/projector or rewrite a valid received OperationOutcome because logger, decoder, service, file, workspace or PluginSet close fails. Such failures SHALL only be diagnostics.

#### Scenario: Service close throws

- **WHEN** OperationOutcome.Completed was already received
- **THEN** Completed remains the call outcome

### Requirement: Cleanup facts and verdicts are removed

RunCleanupFact, cleanup owner lists, cleanup wire/RPC/assertions, PluginRunVerdict and cleanup-success product cohorts SHALL NOT be runtime contracts. Host runtime close is best-effort internal work.

#### Scenario: Runtime closes multiple owners

- **WHEN** one close fails
- **THEN** Host continues closing reachable owners, logs failures and emits no cleanup fact list

### Requirement: Stop decision and progress map to high-level entries

Internal Session transport MAY carry cancellation, decision and progress, but author code SHALL receive only StopToken, Continue/Stop DecisionPort and ProgressSink. Unanswered decision SHALL resolve Stop.

#### Scenario: Host UI disappears

- **WHEN** worker waits on a decision
- **THEN** internal mapping resolves Stop without exposing transport to plugin UI

### Requirement: Registry routes only published operations

Internal Registry SHALL invoke only generated published descriptors, enforce domain and frozen-ref membership before provider entry, and make Advanced dynamic callers use the same path as typed clients.

#### Scenario: Custom requests private method

- **WHEN** no public descriptor exists
- **THEN** Registry refuses before service/native construction

### Requirement: Aggregate content identity is absent

Runtime identities, workspace descriptors, retention and RPC SHALL not contain semanticContentRoot or replacement aggregate content hash. Per-file sha256 SHALL remain available for materialization integrity.

#### Scenario: Workspace files are copied

- **WHEN** Host verifies them
- **THEN** each file hash is checked independently and no aggregate runtime identity is produced

### Requirement: Android Host loss targets worker self-exit

Android worker SHALL detect Host loss, resolve pending decision Stop, invoke reachable plugin safe stop/domain cleanup and exit. Host SHALL not recover/adopt/reconnect/replay the old Session. External death-owner/slot-fence/force-kill systems are out of scope; Desktop is deferred.

#### Scenario: Host process dies

- **WHEN** worker remains alive
- **THEN** worker follows its local stop/cleanup/exit target; support remains NOT_RUN until instrumentation/device proof

### Requirement: Diagnose remains behind atomic production gate

Until revised Android mapping, caller migration and applicable gates pass, diagnostic-v1 SHALL remain production. Diagnose v2 SHALL use the same ordinary AttackDefinition/Operation path and receive no special result/native/log route.

#### Scenario: Any Android gate remains NOT_RUN

- **WHEN** production cutover is evaluated
- **THEN** v1 stays authoritative
