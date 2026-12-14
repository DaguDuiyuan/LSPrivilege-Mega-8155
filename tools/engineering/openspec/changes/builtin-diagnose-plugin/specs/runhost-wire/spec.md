## ADDED Requirements

### Requirement: Diagnose uses the ordinary API-v2 Container wire

The first loop SHALL execute bundled Diagnose through the same generated Operation transport and App UID Container path used by API-v2 plugins. The wire SHALL carry the frozen exact binding and complete Q for the selected generated root contract. Shizuku is a later increment and not a first-loop gate. The wire SHALL contain no diagnostic-v1 or Diagnose-only contract.

#### Scenario: Diagnose executes in App UID

- **WHEN** the selected exact Diagnose Attack creates a complete Q and the global execution domain is App UID
- **THEN** AttackSession invokes its generated root Operation through the bound App UID Container
- **AND** the worker observes the same ResourceRef, label and nonce encoded from first-loop Q

#### Scenario: Later Diagnose increment executes in Shizuku

- **WHEN** the user deliberately selects Shizuku for the same prepared session
- **THEN** the Host binds a Shizuku Container without changing Q or the root contract
- **AND** greater process privilege is reported as an execution fact rather than treated as Diagnose success

#### Scenario: Later request shape is added

- **WHEN** a later Diagnose version adds Artifact, Payload and Finish
- **THEN** it uses a new root contract identity instead of changing `DiagnoseRequestV1`
- **AND** it still uses the ordinary generated Container wire

### Requirement: Runtime control and final report are separate

The first Diagnose vertical SHALL keep its Continue/Stop decision in the Host-process AttackSession before transported root execution. Cooperative cancellation after dispatch SHALL use the ordinary Container stop path. Decision state and log events SHALL NOT be encoded as `DiagnoseReport` or used as the final Operation outcome.

#### Scenario: User stops at the runtime prompt

- **WHEN** the overlay presents the pre-dispatch Continue/Stop decision and the user chooses Stop
- **THEN** the plugin reaches a cancelled business terminal without starting a worker
- **AND** no synthetic DiagnoseReport is created

### Requirement: Generated metadata freezes referenced resources

Generated transport metadata SHALL enumerate the ResourceRef values required by the first loop and later ArtifactRef values only when that consumer arrives, without Host reflecting over business fields. Container SHALL freeze the exact referenced revisions in the same run snapshot as the encoded request. Worker-scoped resource ports SHALL resolve only those frozen refs.

#### Scenario: Plan revision changes before dispatch

- **WHEN** the selected ResourceRef no longer resolves to the revision declared by generated metadata
- **THEN** Container reports infrastructure/materialization failure before invoking the root Operation
- **AND** no DiagnoseReport or business outcome is fabricated

### Requirement: Infrastructure failure remains outside Diagnose result

Container SHALL throw the public `RunInfrastructureFailure` Exception (message and optional cause) when it cannot deliver an OperationOutcome. AttackSession.execute SHALL propagate it; Host SHALL catch it at that call boundary, release occupancy and display it through AttackUiScope. `onResult` SHALL receive only a delivered OperationOutcome. No synthetic result is introduced.

#### Scenario: Worker transport closes before report

- **WHEN** the worker exits after beginning checks but before delivering an outcome
- **THEN** the exception propagates through AttackSession.execute, Host releases occupancy and the runtime overlay observes it separately
- **AND** no final report is displayed

#### Scenario: Cleanup fails after report

- **WHEN** a valid Diagnose outcome has arrived and later Host cleanup fails
- **THEN** the outcome remains authoritative
- **AND** the cleanup failure is bounded diagnostic logging only
