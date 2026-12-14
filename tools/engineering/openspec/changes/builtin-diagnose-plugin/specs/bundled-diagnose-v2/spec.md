## ADDED Requirements

### Requirement: The first runnable increment is independently usable

The first Diagnose v2 increment SHALL be a real product loop containing only: a real bundled package; AttackDefinition/AttackSession; one Live Provider and generated/default codec; one committed and selected DiagnosePlanDocument in ResourceLibrary; one suspend transported root Operation; App UID Container; Host Run/overlay/final report; first-install and restart observation of the exact binding; and the ResourceRef sidecar/freeze path.

#### Scenario: Only first-loop capabilities are present

- **WHEN** the real bundled package is freshly installed with one effective Provider/root binding and the user commits a plan
- **THEN** the Host can run Diagnose through App UID and render its final report
- **AND** unavailable later capabilities are neither advertised nor required

#### Scenario: Later coverage is absent

- **WHEN** Artifact, extra Operation forms, cardinality conflicts, Fluent, context conveniences, logs, Shizuku and multi-version UI are not implemented
- **THEN** the first product loop remains available
- **AND** those capabilities are not claimed as covered

### Requirement: Diagnose v2 is a real bundled product plugin

The product SHALL build Diagnose v2 from `bundled-plugins/diagnose` into a standard independently installable API-v2 package. APK discovery SHALL pass that package through the same installer, Registry, activation, classloader and runtime path as an imported package. A `tools/tests` fixture SHALL NOT satisfy this requirement.

#### Scenario: Fresh product install

- **WHEN** an APK containing the Diagnose package starts with no installed plugins
- **THEN** the unified installer installs its exact version and Registry discovers its generated contributions
- **AND** Host Attack selection can open that exact Diagnose contribution without a special loader or projection

#### Scenario: First install and restart preserve the first binding

- **WHEN** the first-loop bundled Diagnose binding is created and the Host restarts
- **THEN** the same exact Attack/default App UID binding is restored from the final persistent store
- **AND** the installed package and resource remain available without multi-version management UI

### Requirement: Diagnose is safe and native-optional

The first loop SHALL complete through Kotlin/JVM and generated SDK contracts in the App UID Container. Shizuku, JNA, JNI, native-search and a native probe SHALL NOT be first-loop gates. Any later Shizuku increment SHALL retain the same success criteria across execution domains.

#### Scenario: Device has no optional native probe

- **WHEN** the standard Diagnose package contains no native-search entry or native library
- **THEN** installation, preparation and App UID execution remain available
- **AND** all required report checks can complete

### Requirement: Preparation uses typed managed resources

The first loop SHALL select a `DiagnosePlanDocument` from one Live Provider using the generated/default codec. Provider SHALL publish a plain document; ResourceSelector SHALL commit it through ResourceLibrary before updating AttackSession. Existing/import routes and custom codec, matcher, editor or CRUD hooks are later increments only when a named Diagnose production consumer, implementation boundary and user-observable effect justify them.

#### Scenario: Live Provider completes

- **WHEN** LiveDiagnosePlanProvider publishes a valid document for the current selector generation
- **THEN** Host commits it and returns a ResourceRef before session selection changes

#### Scenario: Provider result is stale

- **WHEN** a Provider completes after the user selects another source
- **THEN** its result does not replace the session ResourceRef

#### Scenario: Packaged plan is edited

- **WHEN** the user edits the read-only package default
- **THEN** ResourceLibrary creates a group-owned user copy and commits the edit there

### Requirement: Optional attachments remain Artifacts (later increment)

If a later Diagnose increment adds an attachment feature, it SHALL ingest it through ArtifactStore and keep only ArtifactRef in preparation/Q. This feature is not a first-loop gate. The plugin SHALL NOT convert arbitrary attachment bytes into an indexed Document or require them to be resident in memory.

#### Scenario: Attachment is selected

- **WHEN** Host ingests a large or opaque attachment
- **THEN** local matching uses metadata/ref
- **AND** the execution owner opens or materializes it only when required

### Requirement: Operation shape coverage follows real Diagnose consumers

The first loop SHALL use only one suspend transported root Operation. Additional Operation forms SHALL be added to Diagnose only when each has a named independent caller or implementation boundary and a user-observable effect. A focused fixture may cover a generated shape without constituting a production consumer. Generated proxies SHALL preserve their signatures. Only the complete root Q SHALL cross Container.

#### Scenario: A later operation has an actual caller

- **WHEN** an additional Operation is introduced for a named Diagnose production use
- **THEN** its typed proxy preserves the declared signature
- **AND** it is added with that production caller and a focused fixture, without OperationClient, Executor or Catalog

### Requirement: Diagnose Extension Points require a real consumer

The first loop SHALL own one Live Provider contribution only. Diagnose SHALL add any other Extension Point only when it has a named caller/implementation boundary and user-observable effect. Coverage-only formatter/check contracts are not production consumers. When a later SINGLE point is introduced, Host SHALL resolve it for the caller/domain and SHALL NOT use loading order to resolve ambiguity.

#### Scenario: A later real SINGLE contribution is ambiguous

- **WHEN** a later Diagnose production feature has a real SINGLE extension point with multiple eligible contributions and no exact binding
- **THEN** activation fails before AttackSession/UI creation
- **AND** Host offers the persisted domain binding for correction

### Requirement: Host persists exact enable and binding state

The first loop SHALL persist and restore the single bundled Diagnose exact Attack/default App UID binding across install and restart. A later multi-version increment SHALL expose exact installed versions and any necessary Operation/Extension bindings in product UI. Global/domain enablement and user selection SHALL remain persistent when those later features arrive; a bundled update SHALL not silently override a user's choice.

#### Scenario: Two Diagnose versions coexist

- **WHEN** bundled version 1 and imported version 2 are installed and different domains bind different exact versions
- **THEN** each domain activates its saved version after restart
- **AND** an active run remains on its frozen bindings

### Requirement: Diagnose owns preparation and runtime Compose UI

Diagnose SHALL provide one Compose Multiplatform Attack UI profile with first-loop plan preparation and runtime final report. Host SHALL own Attack selection and the Run button. Plugin-local decision/control, minimal logs and Fluent are later optional increments, not first-loop gates. When shown, runtime UI SHALL distinguish final outcome from infrastructure failure.

#### Scenario: Continue is pending

- **WHEN** local preflight completes and AttackSession asks Continue/Stop
- **THEN** the overlay displays the decision and logs without displaying a final report
- **AND** Continue alone starts Container execution

### Requirement: Diagnose adds scoped context capabilities with real uses

The first loop requires only the capabilities it actually consumes: Operations, Extensions for its Provider, and ResourceLibrary. ArtifactStore, PluginStorage, PluginFiles, settings and Logger are later increments only when a named Diagnose production use and observable effect exists. PluginStorage/settings failures SHALL not become a second resource authority or rewrite a delivered business outcome. PluginContext SHALL not expose Container.

#### Scenario: Convenience state is absent

- **WHEN** last-run cache or settings have not been created
- **THEN** preparation uses defaults and the managed resource remains authoritative
- **AND** Diagnose can still run

### Requirement: Payload and Finish are in Q

When the later Payload/Finish increment is delivered, the selected immutable Payload and Finish values SHALL be included in the new root request contract and observed by that Operation. The initial `DiagnoseRequestV1` contract SHALL remain unchanged; the new request/root uses a new contract identity. Host SHALL not execute Payload/Finish as hidden post-processing or replace them with a second envelope.

#### Scenario: Root returns a report

- **WHEN** the operation receives Q with Payload and Finish
- **THEN** the report records their typed observation
- **AND** Host cleanup does not reinterpret their semantics
