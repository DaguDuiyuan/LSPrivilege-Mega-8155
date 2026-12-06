## ADDED Requirements

### Requirement: Format 2 models Plugin and complete module fragments

Format 2 SHALL declare plugin id/version/target/API plus main and content module fragments. Each fragment SHALL own dependencies, code roots, extensions/services/state, native/resources/i18n and per-file integrity entries. REQUIRED closure SHALL resolve completely; OPTIONAL failure SHALL skip the whole fragment.

#### Scenario: Optional integration dependency is absent

- **WHEN** an optional Provider integration cannot resolve its dependency
- **THEN** its declarations are entirely absent while the required plugin remains available

### Requirement: Code-bearing artifacts are target-thin

Code/native plugins SHALL publish compatible Android ABI or later Desktop OS/architecture variants. Universal data-only plugins MAY omit target code. Source files remain in plugin projects; DEX/JAR/SO/KO/ZIP are build outputs.

#### Scenario: Android arm64 installs a plugin

- **WHEN** multiple target artifacts exist
- **THEN** PluginManager installs only the compatible artifact

### Requirement: Per-file hashes are integrity, not identity

Host SHALL validate each declared `files[].sha256` for installation and workspace materialization. Format 2 SHALL NOT contain aggregate `semanticContentRoot` or propagate any aggregate content-derived identity into Plugin identity, selection, ordering, retention, RPC or run contracts.

#### Scenario: One installed file changes

- **WHEN** its bytes no longer match the declared sha256
- **THEN** integrity validation fails; Host does not compute or compare a replacement aggregate identity

### Requirement: Builtin and external plugins share PluginManager

Builtin seed and externally installed packages SHALL use the same descriptor, dependency, extension, service, state and classloading path. Differences SHALL be limited to seed/default enabled/removable/update-source policy.

#### Scenario: External plugin installs successfully

- **WHEN** path, file hash, descriptor, API, target and dependency checks pass
- **THEN** it becomes eligible for the next fixed PluginSet without execution grants

### Requirement: Old business points are rejected

Format 2 SHALL reject old Backend/Preparation/Extractor/Custom business beans and `ghostlock.consumer`. AttackDefinition, Source, Repository and Operation SHALL be ordinary contributions under their replacement points.

#### Scenario: Package declares ghostlock.consumer

- **WHEN** admission validates the manifest
- **THEN** the package is rejected rather than loading a dual business API
