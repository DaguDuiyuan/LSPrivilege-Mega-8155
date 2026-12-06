## ADDED Requirements

### Requirement: Descriptor models plugins, modules and dependencies

Format 2 SHALL declare plugin id/version/target/API plus complete main/content module fragments. Each fragment SHALL own dependencies, code roots, points/extensions, services/state, native/resources/i18n and per-file hashes. REQUIRED fragments SHALL resolve completely; OPTIONAL fragments SHALL register all declarations or none.

#### Scenario: Optional integration dependency is absent

- **WHEN** an optional Provider integration cannot resolve its dependency
- **THEN** the whole fragment is skipped while required main remains available

### Requirement: Descriptor identifies localized bundles and versions exactly

Each i18n declaration SHALL contain namespace, canonical BCP-47 locale and one UTF-8 properties path; namespace+locale SHALL be unique and each namespace SHALL provide `und`. Plugin dependency versions SHALL use inclusive integer versionCode ranges separately from Host API ranges.

#### Scenario: Dependency equals maxVersionCode

- **WHEN** selected versionCode equals the declared maximum
- **THEN** the dependency resolves while max plus one does not

### Requirement: Source authoring manifest owns semantic fields

The source authoring manifest SHALL own plugin id/version/hostApi, module id/loading/dependencies and author semantic declarations. It SHALL NOT duplicate native logicalName or target build facts.

#### Scenario: Source manifest duplicates build fields

- **WHEN** source manifest declares native logicalName or target build facts
- **THEN** final manifest derivation fails without silently preferring or merging either value

### Requirement: Build producers own the derived runtime manifest

Gradle target variant owns requested platform/architecture/minPlatform; artifact binding owns module, role/provider and native logicalName; KSP owns generated Operation facts. Target outputs derive codeRoots, physical paths, observed platform/architecture, ELF facts, files[] and SHA. Canonical runtime schema SHALL validate only the derived final manifest; conflicts SHALL fail.

#### Scenario: Gradle or KSP facts conflict

- **WHEN** target, artifact or generated facts conflict during manifest derivation
- **THEN** packaging fails instead of merging or overwriting the conflict

#### Scenario: Build manifest records generated native facts

- **WHEN** a target package includes a native library
- **THEN** target-specific staging consumes Kotlin/JAR, merged KSP, CMake/NDK, resource/data and prebuilt provider outputs; the derived manifest associates logicalName with the staged payload path, file id/hash and available ELF facts, and the build emits that target's `.glplugin.zip`. `.so` is a build output; prebuilt/data-only inputs use the same staging path without a prepared-directory bypass

#### Scenario: Same source produces multiple targets

- **WHEN** a plugin is packaged for more than one target
- **THEN** each target uses separate staging and receives its own derived final manifest and `.glplugin.zip`

### Requirement: Per-file hashes are not package identity

Every packaged file SHALL retain its declared `files[].sha256` for integrity verification. Manifest/API SHALL NOT declare aggregate `semanticContentRoot` or another aggregate content-derived identity.

#### Scenario: Workspace is materialized

- **WHEN** Host copies an admitted file
- **THEN** it verifies that file's sha256 without creating aggregate package identity

### Requirement: Runtime roles are ordinary contributions

Manifest SHALL model typed extension points/extensions/services/state plus ordinary AttackDefinition, configuration Source/Repository/resource, extraction catalog and Operation contributions. It SHALL NOT define mutually exclusive plugin roles, BackendDefinition registry or universal Consumer.

#### Scenario: One module provides Tool and AttackDefinition

- **WHEN** both declarations are admitted
- **THEN** they remain ordinary independent contributions in the same Plugin

### Requirement: Root request slots are generated

KSP SHALL generate source-slot descriptors only from annotated ConfigurationRef/ArtifactRef fields in the single Q. Manifest and AttackDefinition SHALL NOT duplicate slots or run ref lists.

#### Scenario: Q has profile and symbols slots

- **WHEN** KSP processes the root DTO
- **THEN** it emits distinct exact type/kind/domain descriptors used by Host source matching

### Requirement: Old business points are rejected atomically

Format 2 SHALL reject old Backend/Preparation/Extractor/Custom beans and `ghostlock.consumer`. It SHALL not load a dual API PluginSet.

#### Scenario: Package contains ghostlock.consumer

- **WHEN** admission validates the module
- **THEN** admission fails before loading implementation code

### Requirement: Generated Operation fragments merge before admission

Build SHALL merge generated descriptors/codecs/clients/dispatchers/hydration metadata before schema and semantic validation. Admission SHALL cross-check plugin/module owner, service interface, RUN_SESSION scope, domains and type algebra.

#### Scenario: Author descriptor disagrees with generated surface

- **WHEN** interface or module owner differs
- **THEN** packaging or admission rejects the plugin
