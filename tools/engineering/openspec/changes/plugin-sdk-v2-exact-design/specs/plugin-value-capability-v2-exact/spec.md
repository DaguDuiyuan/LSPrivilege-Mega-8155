## ADDED Requirements

### Requirement: Configuration bytes are the content authority

Each durable configuration type owner SHALL own bytes↔Document, validation, CRUD, import/export, edit/fork, selection and metadata semantics. Host SHALL own physical files/catalog and SHALL not interpret plugin fields.

#### Scenario: Provider returns a Document

- **WHEN** Host accepts it
- **THEN** the type owner validates/encodes it and Host atomically publishes bytes before a ref is selectable

### Requirement: Configuration owner uses a high-level library port

Public repository context SHALL provide only namespaced high-level record/picker/stream/logging capabilities. Raw ConfigurationStorage, stage/publication, catalog transaction, Host path, digest/fsync, FrozenConfigurationSnapshot, run decoder and ArtifactManager SHALL be Host internal.

#### Scenario: Repository updates a record

- **WHEN** it issues a semantic update through the library port
- **THEN** Host performs revision CAS and atomic publication without exposing storage implementation

### Requirement: Default repository helper is optional

SDK MAY offer an explicit opt-in helper for ordinary file-backed types. The type owner SHALL remain format/validation/semantic authority and no Host typed-JSON or StorageCodec authority SHALL be created.

#### Scenario: Type uses the default helper

- **WHEN** it supplies codec and validation semantics
- **THEN** Host helper performs common physical work while the type remains owner

### Requirement: Provider attribution is Host derived

Provider result SHALL carry no self-selected origin/verification. Host SHALL derive origin from the currently opened contribution and selected target; type-owner validation decides semantic acceptance.

#### Scenario: Provider attempts to claim another origin

- **WHEN** it returns a result
- **THEN** no public result field can override Host attribution

### Requirement: Artifact output has one physical owner

Provider SHALL return read-only ArtifactOutput. Host internal ingest SHALL validate kind, stream bytes, compute digest and atomically publish or publish nothing. Provider SHALL not create ArtifactRef.

#### Scenario: Artifact stream fails

- **WHEN** copy or commit fails
- **THEN** staging is reclaimed and no new ref is selected

### Requirement: Frozen runs use generated hydration

Generated SPI SHALL predecode frozen Configuration bytes through type-owner codec and hydrate Artifact refs to read-only handles before Operation service/native construction. Plugin code SHALL not query live catalog or arbitrary Host paths.

#### Scenario: Frozen configuration fails decode

- **WHEN** type-owner codec rejects it
- **THEN** run admission fails before constructing the Operation service

### Requirement: Package and Host-owned records share one query

Package-backed resources, imports, Provider outputs and forks SHALL be queryable together while retaining physical ownership. Editing package bytes SHALL fork a Host-owned record; uninstall SHALL not delete Host-owned records.

#### Scenario: Data-only plugin is removed

- **WHEN** its package record becomes unavailable
- **THEN** Host-owned imports and forks remain and no silent replacement occurs

### Requirement: PINNED and AUTO remain selection semantics

PINNED SHALL resolve only its fixed ref. A product flow such as 43499 MAY use AUTO exact-target ranking then offer Providers; SDK SHALL not impose preparation on every attack.

#### Scenario: Pinned ref is missing

- **WHEN** Run admission resolves it
- **THEN** admission blocks without choosing another record

### Requirement: Dynamic value belongs to Advanced only

Dynamic value/descriptor/catalog/invoker SHALL be Public Advanced for C. It SHALL not be the typed author API or Host wire authority. Generated typed clients and Host wire MAY adapt internally.

#### Scenario: Typed Provider calls Tool

- **WHEN** it uses generated client
- **THEN** Provider code handles typed request/result and does not manipulate DynamicValue

### Requirement: Aggregate content identity is removed

Plugin/API value types SHALL not contain semanticContentRoot or aggregate exact-content identity. Per-file hashes remain internal integrity evidence only.

#### Scenario: Two installs share logical coordinates

- **WHEN** Host selects one installed version in a fixed PluginSet
- **THEN** runtime retains that installed directory owner without publishing a content-root identity

### Requirement: Cleanup facts are not value contracts

RunCleanupFact, cleanup owner ids, cleanup assertions and cleanup verdicts SHALL not appear in public values, generated descriptors or RPC wire. Host close diagnostics SHALL not mutate OperationOutcome.

#### Scenario: Runtime close reports an exception

- **WHEN** a valid outcome already exists
- **THEN** the exception is logged separately and the value contract is unchanged
