## ADDED Requirements

### Requirement: ResourceLibrary returns typed objects transparently

ResourceLibrary SHALL expose typed query/CRUD through ResourceRef<T> and ResourceType<T>. Host SHALL invoke the registered/default codec so callers read and write T without manually moving serialized bytes; Host SHALL not interpret T fields.

#### Scenario: Caller reads a saved profile

- **WHEN** a caller opens ResourceRef<ProfileDocument>
- **THEN** ResourceLibrary returns ProfileDocument or a typed decode failure
- **AND** the caller does not manually locate or parse storage bytes

### Requirement: Codec is optional and type-owned

SDK/KSP SHALL provide a default codec for a ResourceType. A type owner MAY contribute ResourceCodec<T> to override it for a caller/domain binding and SHALL own semantic validation/editor rules. Host SHALL own physical transaction, indexing and file/database placement. Host SHALL resolve one codec by `(ResourceType, domain, caller)`; it SHALL NOT choose by plugin load order.

#### Scenario: Type uses default codec

- **WHEN** a resource type has no custom codec
- **THEN** SDK uses its generated/default codec

#### Scenario: Multiple plugin versions provide a codec

- **WHEN** multiple ResourceCodec contributions for the same ResourceType are visible to a caller
- **THEN** Host uses the explicit caller/domain binding if present
- **AND** otherwise activation reports an unresolved conflict instead of selecting by load order

### Requirement: Matcher and CRUD hooks preserve Host ownership

A ResourceType MAY have caller/domain-bound ResourceMatcher and ResourceCrudHooks contributions. Matcher SHALL only decide semantic suitability of a candidate. CRUD hooks MAY validate or normalize before Host commit and observe a completed commit, but Host SHALL remain the sole transaction/index/path owner.

#### Scenario: Validation rejects an update

- **WHEN** the type hook rejects the proposed value before commit
- **THEN** ResourceLibrary does not publish a new revision
- **AND** the previous ResourceRef remains selected

### Requirement: Provider publishes before selection changes

Provider SHALL publish T to ResourceSelector. ResourceSelector SHALL commit T through ResourceLibrary before writing ResourceRef<T> into AttackSession. Failed, cancelled or stale publication SHALL leave the previous selection unchanged.

#### Scenario: Commit fails

- **WHEN** ResourceLibrary cannot commit published T
- **THEN** Selector leaves the previous ResourceRef selected

### Requirement: Package and user resources share one query view

Data-only package resources, user imports and generated resources SHALL be queryable through the same ResourceLibrary type view. Package resources SHALL remain read-only; editing one SHALL copy it into the user-owned group library.

#### Scenario: Edit packaged resource

- **WHEN** an editor modifies a read-only packaged resource
- **THEN** ResourceLibrary creates a user-owned copy

### Requirement: User resources survive plugin update

User-generated resources SHALL be stored by plugin group independently of installed version directories. Updating, uninstalling or installing another plugin version SHALL not silently delete them.

#### Scenario: Plugin version updates

- **WHEN** a plugin version is replaced or added
- **THEN** group-scoped user resources remain available

### Requirement: Artifact is a file reference, not a fake Document

ArtifactStore SHALL ingest/open/materialize large or opaque files such as KO and boot.img through ArtifactRef. SDK SHALL NOT require them to be loaded into ByteArray or represented as a structured Document.

#### Scenario: Provider publishes KO

- **WHEN** a Provider supplies a KO file
- **THEN** ArtifactStore returns ArtifactRef without loading all bytes as Document

### Requirement: PluginStorage remains available

PluginStorage SHALL expose scoped install/data/cache FileSystem paths. SDK-managed ResourceLibrary SHALL not prevent a trusted plugin from using files, JSON, Room, DataStore or another store directly.

#### Scenario: Plugin stores private JSON

- **WHEN** a plugin chooses its scoped data path
- **THEN** it can persist JSON outside ResourceLibrary

### Requirement: Aggregate identity and cleanup facts are absent

Public values, generated descriptors and RPC SHALL not contain semanticContentRoot, aggregate ZIP identity, RunCleanupFact, cleanup owner ids or cleanup verdicts. Optional per-file SHA remains integrity metadata only.

#### Scenario: Runtime cleanup fails

- **WHEN** cleanup fails after an outcome exists
- **THEN** failure is logged without a public cleanup fact
