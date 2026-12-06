## ADDED Requirements

### Requirement: Host owns the task shell and AttackRun controls

Host SHALL provide the KMP Compose task shell, source picker, existing/import entries, unified Run button, AttackRun/Session status, outer retry and product terminal presentation. AttackDefinition UI SHALL contribute only typed parameters, domain display and run-modal content.

#### Scenario: 43499 renders execution controls

- **WHEN** the user selects its AttackDefinition
- **THEN** Host composes plugin parameter and modal content while retaining run/decision/terminal ownership

### Requirement: Plugin UI receives progress and decision presentation without worker control

Host SHALL expose observable progress and a narrow Continue/Stop decision projection to the task/modal UI. Plugin UI SHALL NOT receive Registry, Session controller, transport or arbitrary worker RPC.

#### Scenario: Plugin modal displays current stage

- **WHEN** the root reports progress and requests Continue/Stop
- **THEN** Host projects both into the modal shell without giving the Composition worker ownership

### Requirement: Host source flow admits typed Provider UI

Host SHALL list compatible Provider contributions by generated slot type/kind/domain. An external Provider SHALL use one source-session instance for Compose state and `produce()`. AttackDefinition SHALL not enumerate Providers; Tool SHALL have no UI.

#### Scenario: Extractor Provider is selected

- **WHEN** the generated Profile slot admits it
- **THEN** Host opens one exact source session, renders its Content and invokes produce on that same state

### Requirement: Provider output is published only by its owner path

A Provider SHALL return a typed ConfigurationDocument or read-only ArtifactOutput. Host SHALL send Document to its type-owner repository and ArtifactOutput to Host-internal ingest. Provider SHALL receive neither raw configuration storage/catalog transactions nor ArtifactManager.

#### Scenario: Provider artifact copy fails

- **WHEN** Host ingest cannot atomically publish bytes and metadata
- **THEN** no ArtifactRef is selected and the Provider cannot publish one itself

### Requirement: Persistent state and configuration remain separate

Plugin settings SHALL use Host-stored namespaced state with plugin-owned type/default/validation. Importable/editable configuration SHALL use its type owner repository; ordinary parameters SHALL not become configuration authority unless that type defines them as content.

#### Scenario: CPU preference changes

- **WHEN** the user edits it
- **THEN** plugin state changes without creating a configuration revision

### Requirement: UI and run leases are independent

Closing or replacing a Compose session SHALL stop/close its own Provider/UI work and discard late output, but SHALL NOT release or terminate an accepted AttackRun. A later PluginSet SHALL not silently rebind an open UI session.

#### Scenario: Page closes after Run acceptance

- **WHEN** the run owner already holds frozen Q and PluginSet
- **THEN** the run/modal remains Host-owned until its normal terminal independently of page Composition
