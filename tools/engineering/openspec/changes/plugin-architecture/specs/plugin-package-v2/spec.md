## ADDED Requirements

### Requirement: A distribution group contains independent plugin directories

A `.glplugin.zip` SHALL contain one or more independent plugin directories, each with its own authoritative `plugin.conf`, payload and install identity. The group is a distribution/selection boundary, not a shared manifest or runtime authority. Users MAY select any subset of its plugins for installation. Plugins may be updated or installed side by side independently.

#### Scenario: Partial group install

- **WHEN** a user selects one plugin from a multi-plugin group
- **THEN** the installer installs that plugin directory and its declared required dependencies only
- **AND** it does not require copying sibling plugin source or unrelated payload

Each plugin identity SHALL contain a complete `(groupId, pluginId)` coordinate; distribution directory names SHALL NOT substitute for either field.

### Requirement: Manifest files are the payload authority

Each plugin's `files[]` SHALL be the only authority for files in its package. Each entry SHALL identify a path, a standard or plugin-specific usage and whether it names a file or directory; SHA-256 is optional and an absent or empty value means no per-file hash check. Directory naming conventions MAY guide package tooling but SHALL NOT override manifest references. Unknown usages SHALL be retained and made available to the declaring plugin rather than rejected by Host.

#### Scenario: Plugin uses a custom payload directory

- **WHEN** a file is moved outside a suggested folder and the manifest reference is updated
- **THEN** the loader resolves it by that manifest reference and usage

### Requirement: Standard usages drive generic loading

The Host SHALL apply the standard usage mappings defined by the SDK manifest specification. Target conditions apply to each referenced entry; they do not authorize deleting other ABI payloads during installation. Host SHALL retain all packaged ABI files.

#### Scenario: Multi-ABI plugin is installed

- **WHEN** a package contains libraries for multiple architectures
- **THEN** installation retains every declared architecture
- **AND** loading uses entries matching the active target
- **AND** standard usages are `code` (JAR/DEX/multidex roots), `contract` (generated contracts), `module-registration` (generated registration), `native-search` (owning plugin search directory), `resource` (typed packaged resource), `i18n` (localization), and `data` (plugin-readable packaged data)

### Requirement: Build outputs are described by the manifest

The Gradle package producer SHALL combine plugin project outputs and declared artifact inputs into a `.glplugin.zip`. JAR, DEX and multidex roots MAY be referenced. AAR inputs are expanded at build time. Mixed Kotlin/Java/C/C++ project outputs, including generated native libraries outside source directories, SHALL be represented as ordinary manifest file entries with standard usage and target conditions. Maven dependencies are not implicitly flattened into a fat JAR.

#### Scenario: AAR or native build output is packaged

- **WHEN** Gradle expands an AAR or builds a native output for a target
- **THEN** the resulting code/resource/native paths appear in that plugin's files list
- **AND** manifest file references, not assumed directories, determine their role

### Requirement: Dependencies are coordinates resolved by Host bindings

Manifest plugin dependencies SHALL identify the complete `(groupId, pluginId)` coordinate. The manifest SHALL NOT encode complex version ranges or use plugin `versionCode` as contract compatibility. Host selects a concrete installation/version for each caller and isolation domain through its binding table; operation/extension compatibility comes from generated contract shape.

#### Scenario: Two versions are installed

- **WHEN** a caller has multiple installed dependency versions available
- **THEN** Host uses the caller/domain binding selected during activation
- **AND** runtime dispatch does not select based on package load order

### Requirement: Install directories are authoritative and registry is a cache

Expanded `group/plugin/version` installation directories SHALL be the installed plugin authority. A persistent Host Registry MAY cache parsed metadata and SHALL be reconstructible from installed `plugin.conf` files. Built-in APK packages and external imports SHALL use the same installer and runtime path after discovery.

#### Scenario: Registry metadata is absent

- **WHEN** Host rebuilds its Registry cache from the installation root
- **THEN** it obtains plugin identity, version and declared file references from each installed plugin's own manifest
