## ADDED Requirements

### Requirement: Host owns physical storage and catalog primitives

Host SHALL own controlled directories, package-root retention, metadata database/catalog transactions, picker integration, staging, digest verification, atomic commit/rename and corruption isolation. It SHALL expose these primitives to admitted configuration repositories without interpreting configuration fields or becoming the CRUD/serialization authority.

#### Scenario: Repository commits edited configuration

- **WHEN** it supplies staged bytes and projected metadata in one valid transaction
- **THEN** Host atomically publishes the file record and catalog change or publishes neither

### Requirement: Configuration type owner supplies repository semantics

The configuration type owner's repository SHALL implement create/read/update/delete, bytes-to-Document and Document-to-bytes conversion, validation, import/export, structured edit/fork and metadata projection. Host SHALL invoke that repository through its declared type and SHALL NOT add a parallel generic typed-JSON authority.

#### Scenario: UI imports a configuration file

- **WHEN** the owning repository accepts the selected bytes
- **THEN** the same repository validates and commits them into the unified typed view

### Requirement: One catalog covers package and Host-owned records

Package-backed resources, imports, Middleware results and user-edited forks SHALL be queryable together while preserving physical origin. Package records remain read-only in retained installation roots; editing creates a Host-owned fork. Uninstall SHALL make package records unavailable without deleting Host-owned records.

#### Scenario: Package provider is removed during an active run

- **WHEN** a run already owns an immutable snapshot
- **THEN** that snapshot remains readable while later catalog queries show the package record unavailable

### Requirement: Preparation follows AUTO and PINNED semantics

For 43499 `AUTO`, the Host source flow SHALL first select a compatible verified/preferred record for the exact target fingerprint. If no match exists, Host SHALL offer compatible source Providers; Host SHALL not impose a universal preparation call. `PINNED` SHALL resolve only the exact fixed ref and block when missing.

#### Scenario: Extraction returns a recoverable partial

- **WHEN** required attack fields remain incomplete
- **THEN** the repository may preserve a labeled draft for editing/export, but Host SHALL reject it before AttackRun admission

### Requirement: Host passes Provider output to its type owner

A 43499 Provider SHALL return a typed Document to the Host source flow; Host SHALL pass it to its type owner repository without interpreting fields. Host SHALL obtain warning confirmation before repository commit. A complete valid result is committed and selected; a recoverable partial is committed only as an attack-ineligible draft; total failure commits no normal record.

#### Scenario: Provider returns warnings

- **WHEN** the 43499 Provider returns a complete Document with warnings
- **THEN** Host requests confirmation before repository commit, and rejection publishes nothing.

### Requirement: Preparation and repository commits own finite resources

Middleware/Tool execution SHALL use frozen declared input snapshots and finite session ownership. Staging writers, readers, services and snapshots SHALL be closed in reverse order; cancellation, malformed result, stale selection race or cleanup failure SHALL not publish a normal configuration or artifact.

#### Scenario: Tool seals output then cleanup fails

- **WHEN** any owned cleanup step fails before atomic publication
- **THEN** Host clears staging, keeps catalog/selection unchanged and reports the terminal uncertainty

### Requirement: Run history is separate from configuration validity

Host SHALL keep Session facts in per-attempt AttackRun history, separate from configuration validity. Retry MAY change the final product projection but SHALL NOT erase earlier facts. Only AttackRun's final product terminal MAY update last-known-success/preferred. Unsafe or unknown cutoff/cleanup blocks successor and success. Restart classifies old RunAttempt as UNKNOWN and SHALL NOT recover the Session.

#### Scenario: Attack panics before returning or Host restarts

- **WHEN** a required result, access cutoff or cleanup fact is missing
- **THEN** the attempt remains UNKNOWN, the configuration record is neither rejected nor permanently verified, and the old Session is not resumed

#### Scenario: A retry succeeds after a retryable business failure

- **WHEN** a later Session succeeds after an earlier retryable failure
- **THEN** the final projection may reflect the successful successor while retaining the earlier attempt facts unchanged

#### Scenario: Restart finds an old attempt

- **WHEN** Host starts without current live Session ownership
- **THEN** it records UNKNOWN history and does not adopt/resume the Session, reconcile worker snapshots or reboot handoffs, or transfer ownership

### Requirement: H4 direct-value contracts are migration facts only

Existing H4 storage/catalog implementation MAY be reused behind the new primitives, but Host-owned typed JSON, PreparationTool direct Document publication and old Importer/Exporter ownership SHALL NOT be extended into production H6.

#### Scenario: H6 requests configuration access

- **WHEN** production wiring begins
- **THEN** it waits for the repository exact contract and atomically migrates every caller without a second authority

### Requirement: Run admission assembles and freezes one complete Q

Before Run, Host SHALL finish Provider/repository/Artifact publication and ingest file-bearing Payload/Finish selections as ArtifactRefs. It SHALL call the AttackDefinition assembler once, then generated validation/collection once. AttackRun creation SHALL commit only after Q refs, exact bytes, closure, locale and domain owners are retained; any failure creates no AttackRun.

#### Scenario: Finish script ingest fails

- **WHEN** Host cannot atomically publish the selected Finish script as an Artifact
- **THEN** Q assembly/run admission fails and no worker, Session or partial AttackRun is created

### Requirement: Successor attempts reuse the frozen Q owner

A successor in the same AttackRun SHALL reuse the exact encoded Q and retained owners from AttackRun admission. Host SHALL NOT re-read current UI, catalog, Payload or Finish state. A terminal AttackRun, any Q change, a new boot trigger or a new external schedule SHALL assemble and freeze a new Q in a new AttackRun.

#### Scenario: User edits Payload after attempt one

- **WHEN** the user requests execution with the changed Payload
- **THEN** Host creates a new AttackRun; it does not mutate the old AttackRun or use the edit for its successor
