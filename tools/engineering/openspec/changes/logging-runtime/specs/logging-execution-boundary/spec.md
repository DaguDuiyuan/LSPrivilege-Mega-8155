## ADDED Requirements

### Requirement: Execution facts are independent of logging

The execution session SHALL be the sole authority for run admission, cancellation, typed terminal, `RunReport`, and product success. Log source incompleteness, output failure, and log level filtering SHALL NOT create, replace, or change those execution facts. A rendered report summary SHALL remain an ordinary log event subject to the log threshold.

#### Scenario: A log output fails after the execution result is formed

- **WHEN** a run has a typed terminal and a log output fails or its report summary is filtered out
- **THEN** the typed terminal, `RunReport`, and product-success decision retain their execution-derived values, while the affected log output reports its own failure or omission.

### Requirement: RunHost source completion is separate from product output completion

For Host-controlled RunHost sources with a reader or transport, normal completion SHALL stop production, drain accepted events, and release that source resource before run-slot release. A typed fact MAY form earlier. Sink I/O SHALL NOT hold the slot or determine the typed result. These transport lifecycle requirements do not apply to ordinary plugin Logger calls or sources without a reader or transport.

#### Scenario: Typed terminal arrives before the source completion marker

- **WHEN** the typed terminal is available while accepted events or the final source marker on a Host-controlled RunHost reader or transport are still pending
- **THEN** that RunHost source owner waits for the accepted prefix and completion marker under the existing completion deadline before normal source termination and slot release, without waiting for any product sink to finish I/O.

#### Scenario: Source delivery is incomplete

- **WHEN** the Host-controlled RunHost completion deadline expires or its transport delivery has a gap, duplicate, inversion, or peer death
- **THEN** that RunHost accepted prefix is terminated as incomplete, its source resources are released, and the typed result is not inferred from the missing log events.

### Requirement: Each stage has one product log authority

During Batch B, the existing product log chain SHALL remain the sole log processing and output authority while execution ownership moves out of it. Batch B SHALL NOT feed Log4j2 events into that chain as a second product path. Batch C SHALL replace that chain with the App Log4j2 product chain and remove the former product log authority. A source event SHALL be admitted to the active product chain at most once.

#### Scenario: Execution ownership changes during Batch B

- **WHEN** an accepted run emits a log event after its run slot has moved to the execution session
- **THEN** the event enters the existing product log chain once, with no Log4j2-to-former-chain relay or parallel product output.

#### Scenario: The product log chain switches in Batch C

- **WHEN** a local or transported event enters the new App product log chain
- **THEN** it is not also processed by the former product log authority.

### Requirement: Product event identity is preserved at the target

An event admitted to the GhostLock product log chain SHALL preserve immutable level, source category, component/logger identity, message, optional identity supplied by an actually connected plugin/module, and optional run identity with generation. Only events belonging to an accepted run SHALL carry run identity. Source time MAY be diagnostic metadata; the App's acceptance into its single product chain SHALL determine distribution order.

#### Scenario: A non-run UI event and run source events arrive together in Batch C

- **WHEN** the App accepts a non-run UI event and events from an accepted run
- **THEN** each retains its own immutable identity, the UI event has no fabricated run identity, and the App distributes them in acceptance order without reordering by source clocks.

### Requirement: Existing source fields are mapped without invention

The current RunHost wire and FD sources SHALL be mapped only from fields they actually carry. Their current form SHALL NOT be treated as evidence that they already supply v2 plugin identity, stableCode, or technicalDetail.

#### Scenario: Current RunHost record has no plugin identity

- **WHEN** a current RunHost transport record contains its existing origin, level, message, and source time fields
- **THEN** product ingress preserves those fields and does not manufacture v2 plugin identity or structured diagnostic fields.

### Requirement: Plugin loggers own their emission path

The SDK SHALL provide a direct interface to the Host-configured Log4j2 environment or direct Log4j2 Logger acquisition. A plugin emitting into the product chain SHALL create, name, and retain its own JVM Logger. The Host SHALL NOT proxy, inject, or parse ordinary plugin log entries one by one.

#### Scenario: Plugin writes to its Logger and to an independent debug output

- **WHEN** a plugin emits one event through its SDK-connected Logger and another only through its own stdout or file
- **THEN** when the App product chain is connected and its level/filter permits the event, the connected event is visible in the expected product output exactly once; failures of independent sinks are assessed separately. The independent event is not claimed to appear there without a separate explicit connection.

### Requirement: Plugins choose their native logging path

A plugin MAY own a native Logger and inject its callback into its own native library, or collect an FD with an optional SDK helper into its Logger. The helper SHALL NOT be a mandatory security boundary. Independent Logcat, stdout, file, or other debug output SHALL NOT be represented as automatically present in GhostLock UI, export, or diagnostics. The implementation batch for a new native callback remains undecided.

#### Scenario: Plugin uses an FD without the SDK helper

- **WHEN** a plugin collects its own FD and writes to an independent file without connecting its JVM Logger
- **THEN** that output is not claimed to appear in GhostLock product outputs.

### Requirement: RunHost transport checks apply only to Host-controlled transport

For the App UID and Shizuku RunHost transport controlled by the Host, its source sequence, final marker, gap/duplicate/inversion checks, drain, and incomplete result SHALL remain at that boundary. The App Host SHALL record accepted transport events with its own RunHost Logger into the App Log4j2 chain at most once. These transport checks SHALL NOT be imposed on ordinary plugin Logger calls or imply that the Host parses their messages.

#### Scenario: RunHost marker is missing while a plugin also logs locally

- **WHEN** the Host-controlled RunHost transport becomes incomplete and an unrelated plugin Logger emits a local event
- **THEN** the RunHost source is marked incomplete without changing the plugin Logger's ownership or treating the plugin event as part of RunHost transport.
