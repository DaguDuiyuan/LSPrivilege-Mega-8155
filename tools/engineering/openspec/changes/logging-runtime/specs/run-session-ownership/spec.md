## ADDED Requirements

### Requirement: One execution session owns the admitted run slot

The execution session SHALL admit at most one run at a time. A rejected or competing start SHALL NOT replace the active run owner, perform storage I/O, or transfer a prepared execution lease. Log processing SHALL NOT maintain a second run-admission authority.

#### Scenario: Another start races with an accepted run

- **WHEN** one run holds the accepted slot and another start reaches admission or commit
- **THEN** the second start is rejected, opens or writes no storage output, and leaves the first run's execution and log view intact.

### Requirement: Prepared lease transfers exactly once

Before accepted commit, the preparation side SHALL own and close a prepared lease on rejection or failure. After accepted commit, the execution session SHALL own the lease and close it once when the accepted execution ends, including normal completion, explicit cancellation, unexpected failure, and cancellation before the execution body starts. Closing the lease SHALL NOT wait for log sink I/O.

#### Scenario: Prepared run is rejected

- **WHEN** preparation produced a lease but run admission or commit rejects it
- **THEN** preparation closes the lease once, no execution body starts, and no storage I/O occurs.

#### Scenario: Cancellation wins before execution body entry

- **WHEN** a committed run is cancelled before its execution body starts
- **THEN** the execution session releases the lease once and publishes one cancellation end state without invoking the body or fabricating a `RunReport`.

#### Scenario: An accepted execution completes or throws

- **WHEN** the execution body returns normally or exits with an unexpected failure
- **THEN** the execution session closes its lease once and publishes one appropriate execution end state, retaining a typed `RunReport` only when the execution produced one, independent of output-worker completion.

### Requirement: Source completion and typed result remain distinct

For normal completion, the execution session SHALL allow accepted log sources to drain before it releases the run slot. On cancellation or unexpected failure it SHALL terminate active sources as incomplete and close their resources without waiting for normal drain. Source incompleteness SHALL affect log completeness, not an execution-derived typed report or product-success decision. Slow or failed log sinks SHALL NOT delay execution end-state publication or run-slot release.

#### Scenario: A source is incomplete when execution completes

- **WHEN** the source owner reports an incomplete accepted prefix after the typed execution result is available
- **THEN** the run ends with that typed result, reports the log source as incomplete, and releases its slot without treating the missing logs as an execution failure.

#### Scenario: Output is slow or fails during terminal processing

- **WHEN** a product log output is blocked or fails after the source has ended
- **THEN** the execution session publishes its execution end state and any available typed report, and releases the run slot without waiting for that output's write, flush, or close.
