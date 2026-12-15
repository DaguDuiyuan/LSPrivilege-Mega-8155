## ADDED Requirements

### Requirement: Attack UI is a complete selectable profile

AttackUiProfile SHALL own one coherent preparation UI and runtime overlay for one AttackDefinition contract. Multiple UI profiles MAY contribute to the same Attack; switching profiles SHALL preserve the core AttackSession preparation state.

#### Scenario: User switches from graphical to terminal UI

- **WHEN** Host switches the selected UI profile while no run is active
- **THEN** Host disposes only UI-local state
- **AND** the same AttackSession retains CPU, retry and selected ResourceRef values

### Requirement: Host owns the ordinary run button

The ordinary Host run page SHALL own backend selection and the run button. Attack UI SHALL provide configuration content and runtime presentation; it SHALL NOT directly receive Container or RunHost physical interfaces.

#### Scenario: User presses run

- **WHEN** the user presses the Host run button
- **THEN** Host obtains Q and binds Container before calling AttackSession.execute
- **AND** plugin Compose code does not run the native attack on the UI thread

### Requirement: ResourceProvider UI is on demand

ResourceProvider<T> SHALL expose optional/normal Compose UI for source-specific inputs and SHALL finish only by publishing T or cancellation/error. It SHALL NOT save, index or select the resource.

#### Scenario: Extractor needs analysis options

- **WHEN** the user chooses an Extractor Provider from ResourceSelector
- **THEN** its Compose UI may collect boot image and analysis options
- **AND** publish one ProfileDocument without knowing storage details

### Requirement: Resource editor commits through the managed Library

ResourceEditor<T> SHALL provide type-owned Compose editing while ResourceLibrary remains the transaction, revision and physical storage owner. Editor or ResourceCrudHooks failure SHALL leave the currently selected ResourceRef unchanged and SHALL NOT create an Attack outcome.

#### Scenario: Editor loses a revision race

- **WHEN** the edited resource revision changed before commit
- **THEN** ResourceLibrary reports the current revision to the editor
- **AND** the selector does not silently replace the current ref

### Requirement: ResourceSelector embeds providers and Host built-ins

ResourceSelector<T> SHALL present Host built-in existing/import routes and effective Provider contributions. After Provider publish it SHALL persist T through ResourceLibrary and update AttackSession only after commit succeeds.

#### Scenario: Provider result arrives after selection changed

- **WHEN** an old Provider generation completes after the user switched source
- **THEN** ResourceSelector discards it for current selection
- **AND** it does not replace the selected ResourceRef

### Requirement: Compose Multiplatform environment is standard

Plugin UI SHALL use ordinary Compose Multiplatform APIs. Host SHALL provide LocalPluginContext, standard Lifecycle/ViewModel/SavedState owners, theme/window/locale and Compose resource access. SDK SHALL NOT define a parallel UI description language.

#### Scenario: Plugin uses standard state owner

- **WHEN** a plugin UI obtains ViewModel or SavedState through standard Compose owners
- **THEN** Host provides an owner scoped to that UI session

### Requirement: Fluent is recommended but optional

Host/UI SDK SHALL support generated Fluent message accessors and own locale/bundle lookup. A plugin MAY use another i18n library and SHALL not be required to implement a LSPrivilege message registry.

#### Scenario: Plugin does not use Fluent

- **WHEN** plugin UI packages another compatible i18n implementation
- **THEN** it can render normally in the standard plugin Compose/classloader environment

### Requirement: Host templates are explicit and semantically minimal

An AttackDefinition MAY explicitly select a provided terminal/log template. Host SHALL NOT silently invent a default UI with retry or decision semantics when the plugin did not choose one.

#### Scenario: Core selects terminal template

- **WHEN** AttackDefinition explicitly references the terminal template
- **THEN** Host renders it without adding retry decisions

### Requirement: Minimal run logs do not define business results

The UI SDK SHALL provide a minimal Compose log component scoped to the active run/plugin logger. Log records, flush failure and presentation filters SHALL NOT create or rewrite R or OperationOutcome.

#### Scenario: Final result follows log output

- **WHEN** logs have been displayed and the Operation later delivers an outcome
- **THEN** the runtime overlay renders the final result from that outcome
- **AND** not from the observed log text
