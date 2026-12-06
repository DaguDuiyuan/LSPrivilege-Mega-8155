## ADDED Requirements

### Requirement: Plugin UI is responsive Compose

KMP UI SHALL host plugin-owned responsive Compose with shared theme, MessageRegistry, navigation and platform adapters. Android is the current target; Desktop support is later and SHALL NOT block Android.

#### Scenario: Android hosts attack parameters

- **WHEN** the contribution is admitted
- **THEN** Host composes it under the shared shell without giving it Android Host internals

### Requirement: Host owns task source run and terminal UI

Host SHALL own unified task shell, Load Configuration, existing/import, Run button, decision shell, progress projection, outer retry and product terminal. AttackDefinition SHALL provide typed parameter/domain/modal content only.

#### Scenario: 43499 is selected

- **WHEN** Host opens its task
- **THEN** plugin content is composed while Host retains AttackRun/Session ownership

### Requirement: Provider UI has one exact session

An external Provider SHALL use one session for input state, Content and produce. Recomposition SHALL not recreate it or call produce. Close SHALL detach Composition, cancel/await child work, close session/services and discard late output.

#### Scenario: Provider version updates while open

- **WHEN** a later PluginSet selects a new version
- **THEN** the open session retains its old loaded version until close

### Requirement: Provider receives no physical publication authority

Source UI SHALL return Document or ArtifactOutput only. It SHALL not receive raw storage/catalog, ArtifactManager, Registry, RUN_SESSION scope or arbitrary worker RPC.

#### Scenario: Artifact Provider completes

- **WHEN** Host accepts the result
- **THEN** Host internal ingest publishes bytes before setting the slot ref

### Requirement: UI observes progress and Continue Stop decisions

Host SHALL expose current progress and pending Continue/Stop state to run modal content. Composition SHALL only render and return user choice; it SHALL not own worker suspension, timeout, correlation or transport.

#### Scenario: Modal closes during pending decision

- **WHEN** no UI can answer
- **THEN** Host resolves Stop and the worker control remains internal

### Requirement: Persistent settings are not configuration authority

Plugins SHALL own setting type/default/validation while Host persists it by namespace. Structured configuration remains type-owner repository data.

#### Scenario: Attempt preference changes

- **WHEN** the user edits it
- **THEN** state changes without a configuration revision unless the configuration type explicitly owns that field

### Requirement: Consumer UI contracts are removed

Public UI SHALL not contain ConsumerUiContext, ConsumerUiFactory, ConsumerOptionsSession, ConsumerModalContentFactory or ConsumerModalContentSession. AttackDefinition contributions replace them without a compatibility alias.

#### Scenario: Old UI plugin is admitted

- **WHEN** it declares the Consumer UI contract
- **THEN** format-2 admission rejects it
