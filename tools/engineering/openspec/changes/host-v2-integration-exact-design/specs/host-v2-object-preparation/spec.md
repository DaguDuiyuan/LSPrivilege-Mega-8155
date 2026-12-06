## ADDED Requirements

### Requirement: Host owns physical storage and catalog

Host SHALL own controlled directories, package retention, metadata catalog, picker, staging, digest, revision CAS, atomic publish and corruption isolation. It SHALL expose only a high-level namespaced library port to type-owner repositories.

#### Scenario: Repository saves an edit

- **WHEN** it submits a semantic update
- **THEN** Host atomically publishes bytes/catalog or publishes neither without exposing raw storage

### Requirement: Configuration type owner supplies semantics

Type owner SHALL implement bytes↔Document, validation, CRUD, import/export, edit/fork, selection and metadata semantics. Host SHALL not add typed-JSON authority or interpret fields.

#### Scenario: User imports configuration

- **WHEN** repository accepts exact bytes
- **THEN** Host commits them and returns a ConfigurationRef through the high-level port

### Requirement: Provider output follows the owner path

Host source flow SHALL pass Document to its type-owner repository and ArtifactOutput to Host-internal ingest. Provider SHALL receive no raw storage/catalog or ArtifactManager.

#### Scenario: Artifact ingest fails

- **WHEN** stream/copy/catalog commit fails
- **THEN** Host publishes no ArtifactRef and keeps the prior slot selection

### Requirement: Run admission creates one complete Q

Before Run, Host SHALL complete all source/repository/Artifact publication, ingest Payload/Finish files, call the typed request factory once and call one generated binding once. Any failure SHALL create no AttackRun.

#### Scenario: Finish script ingest fails

- **WHEN** Artifact publication fails
- **THEN** Q/AttackRun/worker are not created

### Requirement: Generated hydration supplies frozen values

Host internal runtime SHALL predecode Configuration and hydrate Artifact refs to read-only run handles before author service/native construction. No live catalog, arbitrary Host path, RunResources or ArtifactManager SHALL reach author code.

#### Scenario: Artifact ref is absent from Q

- **WHEN** an Operation attempts to use it
- **THEN** admission refuses before native entry
