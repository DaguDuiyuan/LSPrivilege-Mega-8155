## ADDED Requirements

### Requirement: Host composes AttackDefinition UI

Host SHALL own task entry, unified shell, source flow, Run button, progress/decision shell, AttackRun controls and product terminal. Plugin SHALL contribute typed parameters, domain display and run-modal content only.

#### Scenario: 43499 task opens

- **WHEN** Host selects its AttackDefinition
- **THEN** Host composes plugin content without transferring run ownership

### Requirement: Host displays compatible Provider UI

Host SHALL match Provider contributions by generated slot type/kind/domain. One source session SHALL own Content and produce. AttackDefinition SHALL not enumerate Providers; Tool SHALL expose no UI.

#### Scenario: Extractor is selected

- **WHEN** it matches the Profile slot
- **THEN** Host opens its exact session and invokes produce on that same state

### Requirement: Run modal sees progress and Continue Stop only

Host SHALL project progress and pending Continue/Stop to modal content. Plugin UI SHALL not receive Registry, Session controller, transport or arbitrary worker RPC.

#### Scenario: Modal is dismissed

- **WHEN** a decision remains unanswered
- **THEN** Host resolves Stop while transport remains internal

### Requirement: UI session and run owner are independent

Host SHALL retain exact loaded UI contribution until its session closes. Closing UI SHALL discard late source output but SHALL not close an accepted AttackRun.

#### Scenario: Page closes after Run

- **WHEN** the run already owns frozen Q
- **THEN** AttackRun and modal continue under application coordinator ownership

### Requirement: Consumer UI is not admitted

Host SHALL not load Consumer options/full-page/modal contracts. Only AttackDefinition UI contributions are valid replacement UI.

#### Scenario: Manifest declares Consumer UI

- **WHEN** Host validates it
- **THEN** admission fails before constructing UI code
