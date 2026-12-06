## ADDED Requirements

### Requirement: Expanded directories are installed-plugin authority

Host SHALL stage/verify and atomically install each plugin version/target directory. Inventory SHALL be rebuildable by scanning descriptors; source ZIP SHALL not be runtime authority. Installed files SHALL never be overwritten in place.

#### Scenario: Inventory index is lost

- **WHEN** Host starts with intact installed directories
- **THEN** it rebuilds inventory without source ZIP copies

### Requirement: Per-file hashes validate integrity

Host SHALL verify each declared `files[].sha256` during install and workspace materialization. Host SHALL NOT derive or persist aggregate semanticContentRoot or another aggregate content identity.

#### Scenario: One file fails verification

- **WHEN** its sha256 differs
- **THEN** admission/materialization fails without constructing an aggregate identity

### Requirement: PluginSet is fixed on startup or reload

Host SHALL combine inventory, selected plugin versions, disabled ids, compatibility and module fragments into one fixed PluginSet. Changes SHALL not hot-mutate it; active owners SHALL retain the installed directories they use.

#### Scenario: Plugin is disabled while UI is open

- **WHEN** disabled state changes
- **THEN** the current set remains unchanged and the next reload observes it

### Requirement: Safe mode starts minimal Host

Host SHALL open plugin management without external/failed plugin code and allow disabling offending ids for the next PluginSet.

#### Scenario: Safe mode disables one plugin

- **WHEN** the user selects it
- **THEN** Host persists disabled state and applies it to a later set
