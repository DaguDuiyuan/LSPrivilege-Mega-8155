## ADDED Requirements

### Requirement: Installed plugins are trusted code

Successful user installation SHALL make a structurally valid compatible plugin eligible in the next PluginSet. Host SHALL warn that plugin/native code runs with application/runtime authority but SHALL NOT require execution grants or capability leases.

#### Scenario: User installs a compatible plugin

- **WHEN** package validation and installation succeed
- **THEN** the plugin is eligible for the next PluginSet without another authorization transaction

### Requirement: PluginSet is fixed for one runtime cycle

Install/update/enable/disable changes SHALL take effect on explicit reload/restart. UI/source/run owners SHALL retain the selected installed directories they actually use until their own close; closing UI SHALL NOT release an accepted run.

#### Scenario: Plugin updates during a run

- **WHEN** a new version installs while a run uses the old PluginSet
- **THEN** that run continues with its retained old version and the new version is considered by a later PluginSet

### Requirement: Safe mode loads minimal Host first

Host SHALL start plugin management without loading external/failed plugin code and permit disabling offending plugin ids for the next PluginSet.

#### Scenario: External plugin crashes startup

- **WHEN** Host enters safe mode
- **THEN** it opens plugin management without that code and records a chosen disabled id for the next set

### Requirement: Host loss is worker-local stop and exit

The Android target worker SHALL detect Host loss, resolve pending decisions to Stop, request reachable plugin domain cleanup and exit. SDK SHALL NOT define Host recovery, reconnect/replay, external death-owner protocol, slot fence or force-kill orchestration. Desktop remains deferred.

#### Scenario: Host callback disappears

- **WHEN** the worker can execute its safe stop path
- **THEN** it cleans up and exits without waiting for a replacement Host; actual behavior remains NOT_RUN until device proof
