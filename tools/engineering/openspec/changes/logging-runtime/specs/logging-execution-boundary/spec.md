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

An event admitted to the LSPrivilege Host product log chain SHALL preserve immutable level, source category, component/logger identity, message, and optional run identity with generation. Only events belonging to an accepted run SHALL carry run identity. Source time MAY be diagnostic metadata; the App's acceptance into its single product chain SHALL determine distribution order.

#### Scenario: A non-run UI event and run source events arrive together in Batch C

- **WHEN** the App accepts a non-run UI event and events from an accepted run
- **THEN** each retains its own immutable identity, the UI event has no fabricated run identity, and the App distributes them in acceptance order without reordering by source clocks.

### Requirement: Existing source fields are mapped without invention

The current RunHost wire and FD sources SHALL be mapped only from fields they actually carry. Their current form SHALL NOT be treated as evidence that they already supply v2 plugin identity, stableCode, or technicalDetail.

#### Scenario: Current RunHost record has no plugin identity

- **WHEN** a current RunHost transport record contains its existing origin, level, message, and source time fields
- **THEN** product ingress preserves those fields and does not manufacture v2 plugin identity or structured diagnostic fields.

### Requirement: SDK returns a Logger from the configured Host context

The Host SHALL own one Log4j2 product chain in the App process. The SDK SHALL return an original `org.apache.logging.log4j.Logger` from its configured Context and remove the unused v2 `PluginLogSink` facade. It SHALL NOT add another logging facade or per-event Host relay.

#### Scenario: SDK caller obtains a Logger

- **WHEN** a caller obtains the SDK Logger after Host configuration and emits an enabled event
- **THEN** that exact event reaches the configured product Appender once through the same Context as a Host component Logger.

#### Scenario: An isolated plugin fixture shares the Host Log4j API identity

- **WHEN** JVM and Android isolated-ClassLoader fixtures obtain the original Logger through a real `PluginContext` and emit an enabled event
- **THEN** each event reaches the Host-configured Context exactly once, the fixture resolves the `org.apache.logging.log4j` API classes from the shared Host/platform loader, and its plugin package contains no second copy of those API classes.

### Requirement: The public SDK API shares the Log4j API class identity

`plugin:api` SHALL expose `log4j-api` as a public type dependency. Isolated plugin ClassLoaders SHALL share the Host/platform loader's single `org.apache.logging.log4j` API class identity.

#### Scenario: An isolated plugin package does not bundle a second Log4j API

- **WHEN** the Host inspects an isolated fixture's package and resolves its Logger API type
- **THEN** the package contains no second `org.apache.logging.log4j` API classes and the fixture resolves the same API class identity as the Host.

### Requirement: Batch C adapts the SDK Host fixtures

Batch C SHALL mechanically adapt all `PluginLogSink` calls in plugin/host fixtures, update the related Host integration tests and `plugin-api-v2` dump, and SHALL NOT migrate real plugins.

#### Scenario: The SDK API dump and Host fixture use the native Logger contract

- **WHEN** the SDK Logger acquisition API replaces the unused `PluginLogSink` facade
- **THEN** the API dump reflects the public Logger type and every plugin/host fixture call site uses the new contract, with no real plugin source migration.

### Requirement: Logger access uses the configured Context

A hand-created Context SHALL NOT be assumed equivalent to the default `LogManager` Context. Host and SDK Logger acquisition SHALL be verified through the actual Logger-to-Appender path on JVM and Android. Logger acquisition before configuration or after terminal stop SHALL fail explicitly instead of routing to an unconfigured default Context.

#### Scenario: A default context differs from the Host context

- **WHEN** `LogManager.getLogger` would return a Logger outside the configured Host Context
- **THEN** the SDK returns a Logger obtained from the configured Context or the Host changes its selector/configuration so the acquired Logger demonstrably reaches the product Appender.

### Requirement: Batch C owns only Host and SDK logging work

Batch C SHALL connect existing Host local and Host-controlled RunHost/FD sources to the App Log4j2 product chain, preserve UI/private file/optional MediaStore/Logcat/share/diagnostics behavior, and remove LogHub. It SHALL NOT change existing Diagnose or real plugin source, native/JNA/AIDL ABI, or prescribe plugin-internal callback, FD, stdout, Logcat, or file choices. Fixture adaptations required by the SDK contract are in scope. Existing FD input SHALL NOT become an SDK API by implication.

#### Scenario: Existing Diagnose FD produces a RunHost record

- **WHEN** the existing Host RunHost source accepts a Diagnose FD record
- **THEN** the Host records it in the App product chain once while preserving the existing FD reader, source completion, and typed result contracts; Diagnose and plugin source need no logging change.

### Requirement: Host private output preserves app and run consumers

The Host product chain SHALL write private application and run logs, plus optional MediaStore output, while preserving typed execution facts independently of log completion.

#### Scenario: A non-run event arrives during an active run share

- **WHEN** a Host UI Logger emits an unscoped event while a run-specific share waits for its file barrier
- **THEN** the application file may include that event, but the shared private run prefix and MediaStore output contain only the same events tagged to the accepted run, encoded by the same rules.

The private run file and MediaStore output SHALL consume the same run-filtered product-chain events and apply the same encoding rules. They SHALL use independent asynchronous outputs with independent completion and failure results. MediaStore SHALL NOT read the private file. Sharing and diagnostics SHALL read only the completed stable prefix of the private run file. A partial prefix SHALL NOT be reported as complete.

#### Scenario: Private and MediaStore outputs succeed or fail independently

- **WHEN** one of the private run file or MediaStore appender fails while the other continues
- **THEN** the successful output may complete independently; MediaStore failure does not prevent private-file based sharing, private-file failure does not prevent MediaStore success, and share/diagnostic success depends on the private run file's actual completed prefix.

#### Scenario: MediaStore is slower than other outputs

- **WHEN** the MediaStore provider is slow or blocked while the Host product chain continues receiving run events
- **THEN** the MediaStore output accumulates its own backlog without blocking the private run file, UI, Logcat, or other output progress.

#### Scenario: A run is rejected before storage admission

- **WHEN** the execution owner rejects a run while the application Logger remains active
- **THEN** that run creates no private run file or MediaStore URI, while a Host application log event may still enter the application private file.

### Requirement: RunHost transport checks apply only to Host-controlled transport

For the App UID and Shizuku RunHost transport controlled by the Host, its source sequence, final marker, gap/duplicate/inversion checks, drain, and incomplete result SHALL remain at that boundary. The App Host SHALL record accepted transport events with its own RunHost Logger into the App Log4j2 chain at most once. These transport checks SHALL NOT be imposed on ordinary plugin Logger calls or imply that the Host parses their messages.

#### Scenario: RunHost marker is missing while a Host UI component also logs locally

- **WHEN** the Host-controlled RunHost transport becomes incomplete and an unrelated Host UI Logger emits a local event
- **THEN** the RunHost source is marked incomplete without treating the UI event as part of RunHost transport or changing the typed result.
