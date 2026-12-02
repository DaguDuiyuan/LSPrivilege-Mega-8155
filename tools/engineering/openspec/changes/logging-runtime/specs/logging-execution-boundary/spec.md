## ADDED Requirements

### Requirement: Execution facts are independent of logging

The execution session SHALL be the sole authority for run admission, cancellation, typed terminal, `RunReport`, and product success. Log source incompleteness, output failure, and log level filtering SHALL NOT create, replace, or change those execution facts. A rendered report summary SHALL remain an ordinary log event subject to the log threshold.

#### Scenario: A log output fails after the execution result is formed

- **WHEN** a run has a typed terminal and a log output fails or its report summary is filtered out
- **THEN** the typed terminal, `RunReport`, and product-success decision retain their execution-derived values, while the affected log output reports its own failure or omission.

### Requirement: Source completion is separate from product output completion

On normal run completion, the source owner SHALL stop producing, drain the accepted source prefix, and release its reader or transport resource before the execution session releases its accepted run slot. A typed fact MAY form before that drain completes. Log sink writes, flushes, and closes SHALL NOT hold the run slot or determine the typed result. A source gap, duplicate, inversion, missing final marker, or peer death SHALL mark log-source completeness only.

#### Scenario: Typed terminal arrives before the source completion marker

- **WHEN** the typed terminal is available while accepted source events or the final source marker are still pending
- **THEN** the source owner waits for the accepted prefix and completion marker under the existing completion deadline before normal source termination and slot release, without waiting for any product sink to finish I/O.

#### Scenario: Source delivery is incomplete

- **WHEN** the completion deadline expires or source delivery has a gap, duplicate, inversion, or peer death
- **THEN** the accepted prefix is terminated as incomplete, source resources are released, and the typed result is not inferred from the missing log events.

### Requirement: Each stage has one product log authority

During Batch B, the existing product log chain SHALL remain the sole log processing and output authority while execution ownership moves out of it. Batch B SHALL NOT feed Log4j2 events into that chain as a second product path. Batch C SHALL replace that chain with the App Log4j2 product chain and remove the former product log authority. A source event SHALL be admitted to the active product chain at most once.

#### Scenario: Execution ownership changes during Batch B

- **WHEN** an accepted run emits a log event after its run slot has moved to the execution session
- **THEN** the event enters the existing product log chain once, with no Log4j2-to-former-chain relay or parallel product output.

#### Scenario: The product log chain switches in Batch C

- **WHEN** a local or transported event enters the new App product log chain
- **THEN** it is not also processed by the former product log authority.

### Requirement: Cross-boundary event identity is preserved at the Batch C target

Batch C's cross-boundary log event SHALL preserve immutable level, source category, component/logger identity, message, optional plugin and module identity, and optional run identity with generation. Only events belonging to an accepted run SHALL carry that run identity. Source time MAY be diagnostic metadata; the App's acceptance into its single product chain SHALL determine distribution order. This is a Batch C target contract, not a claim that Batch B implements this event shape.

#### Scenario: A non-run UI event and run source events arrive together in Batch C

- **WHEN** the App accepts a non-run UI event and events from an accepted run
- **THEN** each retains its own immutable identity, the UI event has no fabricated run identity, and the App distributes them in acceptance order without reordering by source clocks.
