## ADDED Requirements

### Requirement: Descriptor models plugins, modules and dependencies

Format 2 SHALL declare plugin identity/version/target/API plus complete main/content module fragments. Each fragment SHALL own its dependencies, code roots, points/extensions, services/state, native/resources/i18n. Main and REQUIRED fragments SHALL resolve completely; OPTIONAL fragments SHALL register all declarations or none. On-demand SHALL NOT be in the first-version contract.

#### Scenario: Optional integration dependency is absent

- **WHEN** an optional extractor module cannot resolve its plugin/version/target dependency
- **THEN** its entire fragment is skipped without parsing or registering any of its classes, points, state, native files or resources, while main remains available

### Requirement: Descriptor identifies every localized bundle exactly

Each i18n declaration SHALL contain namespace, canonical BCP-47 locale and one UTF-8 `.properties` path. Namespace+locale SHALL be unique and every namespace SHALL provide `und`. Because format 2 is unpublished, the former namespace+path shape SHALL be rejected rather than retained as an alias.

#### Scenario: One namespace declares multiple locales

- **WHEN** its declarations contain `und`, `en` and `zh-CN`
- **THEN** each locale resolves to one declared file and a duplicate namespace+locale or missing `und` is rejected during admission

### Requirement: Plugin dependency versions are directly comparable

Plugin dependencies SHALL use inclusive integer `minVersionCode`/optional `maxVersionCode`; Host API compatibility SHALL use a separate major/minor range. `versionName` SHALL NOT participate in dependency resolution.

#### Scenario: Dependency sits on upper boundary

- **WHEN** the installed dependency versionCode equals maxVersionCode
- **THEN** it satisfies the range; maxVersionCode plus one does not

### Requirement: Descriptor models extensions, services and state

Extension points/extensions, scoped services and persistent state SHALL be declared in their owning module fragment. Plugin-owned points SHALL publish their own bean/interface schema without a universal facet system. Repository and Source retain their established contracts. Current `ghostlock.consumer` is an SDK-R1 implementation fact, not the final AttackDefinition mapping.

#### Scenario: AttackDefinition contribution is mapped

- **WHEN** the later Host exact mapping chooses its manifest/API representation
- **THEN** it remains a normal plugin contribution, does not create BackendDefinition or a parallel registry/projection layer, and does not assert universal run-page or product-terminal ownership

### Requirement: Tool, Source and Operation use ordinary contribution topology

Tool SHALL use formal Operation surfaces and optional extraction catalogs. `ghostlock.configurationSource` SHALL remain SDK/Host-owned; Provider modules SHALL contribute sources and depend on the shared output type contract. AttackDefinition SHALL NOT own or enumerate Source declarations.

#### Scenario: Provider is matched through the Host source point

- **WHEN** a Provider declares a source for `ProfileType` in `HOST` domain and depends on the shared `ProfileType` contract
- **THEN** Host may admit it for a generated `ProfileType`/`HOST` slot and rejects it for an unrelated type, artifact kind or execution domain

### Requirement: Root request slots are generated, not duplicated in manifests

KSP SHALL generate source-slot descriptors only from annotated configuration/artifact ref fields in the single root request DTO. `ConfigurationRef<T>` supplies its exact type from `T`; non-generic `ArtifactRef` SHALL supply its exact kind through a non-empty `artifactKind` annotation value. The descriptor SHALL contain slot id, exact type or kind, requiredness and root Operation domain; it SHALL NOT be separately authored.

#### Scenario: Generated slot matches source selection

- **WHEN** a root request declares a required ProfileType `ConfigurationRef` field and an optional non-generic `ArtifactRef?` field marked `artifactKind="symbols"`
- **THEN** KSP emits separate typed slot descriptors, and Host admission verifies their field identity and type owner before matching sources

### Requirement: Package sources have one interactive owner

Every package-declared source SHALL use one `implementationClass` as an `InteractiveConfigurationSourceFactory`, whose session implements Compose `Content()` and `produce()` over the same input state. Package manifests SHALL NOT declare `sourceKind` or `uiFactoryClass`.

#### Scenario: Plugin calls ordinary lookup for source UI

- **WHEN** a source UI is selected
- **THEN** Host opens one exact source session from `implementationClass`, renders that same session, and does not construct a global cached UI singleton or a second UI factory

### Requirement: Old business points are rejected atomically

Replacement format 2 admission SHALL reject `ghostlock.backend`, `ghostlock.preparationTool`, old `ghostlock.extractor`, `ghostlock.customExecutor`, `ghostlock.configurationType`, `ghostlock.configurationImporter`, `ghostlock.configurationExporter` and the superseded `ghostlock.consumer` business-bean contract. A later AttackDefinition mapping SHALL be defined as a normal contribution in its exact design.

#### Scenario: A package mixes old and replacement points

- **WHEN** one module still declares an old business point
- **THEN** admission fails rather than exposing a dual API PluginSet

### Requirement: Generated operation fragments merge before admission

The plugin build SHALL merge KSP-generated operation descriptors, request guards, dispatchers and extension fragments with the author descriptor before schema and semantic validation. Admission SHALL cross-check plugin/module owner, full identity, service interface, RUN_SESSION scope, execution domains, the complete operation type algebra and generated classes.

#### Scenario: Author service and generated surface disagree

- **WHEN** the descriptor declares a different interface or module owner
- **THEN** packaging or PluginSet admission rejects the plugin before loading implementation code
