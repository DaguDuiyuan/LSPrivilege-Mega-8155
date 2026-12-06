## ADDED Requirements

### Requirement: Host owns the task shell and AttackRun controls

Host SHALL provide the KMP Compose task shell, source picker, existing/import entries, AttackRun submission and Session/product status presentation. An AttackDefinition MAY contribute domain inputs and display content; it SHALL NOT own a universal full run page, Session lifecycle or product terminal. Host SHALL not render a plugin field schema.

#### Scenario: 43499 renders execution controls

- **WHEN** the user selects the 43499 attack entry
- **THEN** Host composes its CPU/attempt options within the shared task shell while retaining AttackRun ownership

### Requirement: Host source flow admits Provider UI

Host SHALL list compatible source contributions by exact output type/domain. A selectable external source Provider SHALL normally supply its own Compose UI in the Host Load Configuration flow. Only auto-generated, core-hosted and Host builtin sources MAY omit custom UI. AttackDefinition SHALL not enumerate or embed Provider implementations.

#### Scenario: 43499 Extractor Provider is installed

- **WHEN** its type contract and domain match the selected request slot
- **THEN** Host offers it in Load Configuration and opens its UI only when selected

### Requirement: Tool exposes no UI

Tool SHALL publish only functional Operations and necessary catalogs. A distribution requiring direct user interaction SHALL contribute a Provider source UI or other composable plugin UI according to its responsibility.

#### Scenario: Extractor accepts an external symbol request

- **WHEN** a user chooses an Extractor source
- **THEN** its Provider UI collects input and invokes the UI-free Extractor Tool

### Requirement: Persistent plugin state follows plugin-owned semantics

Plugins SHALL define state type, defaults, validation and controls while Host owns namespaced atomic persistence, restore and observation. Ordinary settings SHALL not be duplicated as configuration Documents.

#### Scenario: Application restarts

- **WHEN** plugin settings were saved
- **THEN** the plugin restores them through Host state storage without creating a configuration revision; no old AttackRun or Session is resumed

### Requirement: Configuration repository is distinct from settings and Artifact

Importable/extracted/shared/editable configuration SHALL use its type owner's repository over Host file/catalog primitives. KO, firmware, raw inputs, scripts and WebUI bundles SHALL use Artifact storage. Data-only plugins MAY contribute package-backed configuration resources without executable code.

#### Scenario: Extractor produces a valid profile

- **WHEN** Host receives the Provider result
- **THEN** the owning repository serializes authoritative bytes and publishes one catalog record rather than storing the Document in plugin state

### Requirement: Session and product status have separate meanings

Host UI SHALL show Session Finished as the end of that attempt's resource/terminal facts only. AttackRun SHALL publish exactly one product terminal only after deciding no successor Session will be created. UI close SHALL NOT release the Session owner or imply success.

#### Scenario: Retry follows an attempt

- **WHEN** an attempt reaches Finished and retry policy permits a successor
- **THEN** its history remains visible/retained, and no AttackRun product terminal is published yet

### Requirement: Host owns the narrow running decision UI

The application-scoped AttackRun coordinator SHALL own each pending inner decision while the same Operation invocation and Session remain Running. RunPage SHALL only render the typed request and return Continue or Stop. Dismiss, unavailable UI or deadline SHALL resolve the pending decision conservatively to Stop. This control SHALL NOT expose arbitrary plugin UI RPC, generic routes, snapshots or logging transport.


#### Scenario: User leaves RunPage during a pending decision

- **WHEN** no interactive UI can return Continue before the decision deadline
- **THEN** the coordinator resolves Stop; Composition lifetime does not own or leak the worker wait

### Requirement: AttackRun Cancel keeps the Session result call open

User Cancel SHALL travel over the existing Session Transport request while Host keeps the call open for plugin cleanup and result. Transport or Host loss before a result SHALL leave cleanup UNKNOWN or FAILED until access cutoff is proven.

#### Scenario: User cancels a running AttackRun

- **WHEN** a user cancels while the Session Transport remains available
- **THEN** the plugin handles the stop at its safe point, cleans native/domain resources, and returns its existing Operation result before the call closes

#### Scenario: Transport is lost during cancellation

- **WHEN** the worker disappears before returning its result
- **THEN** cleanup remains UNKNOWN or FAILED, and no successor starts before access cutoff is proven
