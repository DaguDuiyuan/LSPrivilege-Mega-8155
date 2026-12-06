## ADDED Requirements

### Requirement: Format 2 models Plugin and complete module fragments

Format 2 SHALL declare plugin id/version/target/API plus main and content module fragments. Each fragment SHALL own dependencies, code roots, extensions/services/state, native/resources/i18n and per-file integrity entries. REQUIRED closure SHALL resolve completely; OPTIONAL failure SHALL skip the whole fragment.

#### Scenario: Optional integration dependency is absent

- **WHEN** an optional Provider integration cannot resolve its dependency
- **THEN** its declarations are entirely absent while the required plugin remains available

### Requirement: Code-bearing artifacts are target-thin

Code/native plugins SHALL publish compatible Android ABI or later Desktop OS/architecture variants. Universal data-only plugins MAY omit target code. Source files remain in plugin projects; DEX/JAR/SO/KO/ZIP are build outputs.

#### Scenario: Gradle packages a target from provider outputs

- **WHEN** the package Gradle plugin consumes Kotlin/JAR, merged KSP, CMake/NDK, resource/data, and prebuilt provider outputs
- **THEN** it stages inputs for that target, derives the final runtime manifest and `files[]` SHA values, and emits a target-specific `.glplugin.zip`; `.so` files are build outputs and no prepared-directory bypass exists for prebuilt/data-only packages

### Requirement: Source authoring manifest owns semantic fields

Source authoring manifest SHALL own plugin id/version/hostApi, module id/loading/dependencies and author semantic declarations. It SHALL NOT declare native logicalName or target build facts.

#### Scenario: Source manifest duplicates build fields

- **WHEN** source manifest declares native logicalName or target build facts
- **THEN** packaging fails instead of choosing one value or silently merging them

### Requirement: Build producers own generated and target facts

Gradle target variant SHALL own requested platform/architecture/minPlatform; artifact binding SHALL own module, role/provider and native logicalName; KSP SHALL own generated Operation descriptors/adapters/registration. Target staging SHALL derive physical code/native/resource paths, observed target and ELF facts, files[] and SHA. Canonical runtime schema only validates the derived manifest. Conflicts fail.

#### Scenario: Build inputs conflict

- **WHEN** Gradle, KSP or target output facts conflict for one manifest field
- **THEN** final manifest derivation fails without silently preferring or merging values

### Requirement: Target package task graph owns all producers

Each target package task SHALL use Gradle Provider/task dependencies on Kotlin/JAR, selected production KSP, CMake/NDK, resource/data and prebuilt provider outputs. A clean-tree request for the target outgoing artifact SHALL run its producers without manual preparation. Target staging, temporary final manifest, and outgoing artifact SHALL be isolated from every other target.

#### Scenario: Same source produces multiple targets

- **WHEN** a plugin is packaged for more than one target
- **THEN** each target is built in separate staging and receives its own derived final manifest and `.glplugin.zip`

### Requirement: Package publication is atomic and failure-isolated

The package task SHALL derive manifest, hashes and ZIP only from current outputs for its target. It SHALL create ZIP at an unconsumable temporary path and atomically publish the final artifact only after producer, merge, ELF, schema, hash and ZIP checks pass. `glPluginElements` and target variants SHALL declare `builtBy(packageTask)`; a failed dependency SHALL prevent downstream consumption of stale archive or old staging, and SHALL leave no partial final artifact.

#### Scenario: Package producer fails after a previous successful build

- **WHEN** the Kotlin, selected production KSP, CMake/NDK, resource/data or prebuilt producer fails on a rebuild
- **THEN** package consumers do not run or receive the previous archive, and no partially built output is published at the final path

### Requirement: Package verification exercises clean and failure paths

The build fixture contract SHALL cover clean mixed Kotlin+KSP+CMake packaging, isolated dual-target outputs, prebuilt-only and data-only inputs without `packageDirectory`, successful package followed by a failed producer with no stale archive consumption, and unpacked final manifest/bytes/hashes/ELF checks.

#### Scenario: Clean mixed-language package is built

- **WHEN** the target artifact is requested from a clean fixture
- **THEN** Kotlin/JAR, selected production KSP, CMake/NDK and resource/data producers run and the unpacked archive matches the final manifest, file bytes, hashes and ELF facts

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
