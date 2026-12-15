## ADDED Requirements

### Requirement: Installed plugins are trusted code

Host SHALL treat actively installed plugins as trusted application extensions. The SDK SHALL not impose a sandbox, capability grant system or global JNA/JNI/reflection ban merely to constrain plugin authors.

#### Scenario: Trusted plugin uses JNI

- **WHEN** an enabled plugin loads its own JNI library
- **THEN** SDK does not reject it through a capability gate

### Requirement: Plugin versions can coexist

Multiple versions of one plugin MAY be installed and loaded simultaneously. Host SHALL resolve effective contributions per caller and isolation domain rather than globally replacing the previous version.

#### Scenario: Two versions coexist

- **WHEN** two versions are installed
- **THEN** each remains addressable by domain binding

### Requirement: Isolation domain is rooted in the selected Attack

The preparation isolation domain SHALL be identified by the exact selected Attack contribution/installation and the Host domain ID. Host SHALL resolve and activate the selected caller's Operation, Extension Point and ResourceCodec bindings before creating AttackSession or showing Provider UI. Run start freezes those bindings.

#### Scenario: Different Attack installations are selected

- **WHEN** two installations contribute the same Attack contract
- **THEN** selecting one contribution establishes a domain rooted in that exact installation and Host domain ID
- **AND** its UI and run use only the caller-specific bindings activated for that domain

### Requirement: Global and domain enable are conjunctive

An installation SHALL contribute to a domain only when it is globally enabled and enabled for that domain. Disabling either SHALL remove it from new resolution without rewriting its installed files.

#### Scenario: Domain disables one installation

- **WHEN** global enable is true and domain enable is false
- **THEN** the installation does not contribute in that domain

### Requirement: PluginSet is fixed for one active run

One active Attack run SHALL use the resolved installation/binding set captured for that run. Later install, update or enable changes SHALL affect new runs and SHALL not mutate an executing worker.

#### Scenario: Update during a run

- **WHEN** a new version is enabled during an active run
- **THEN** the active run retains its captured bindings

### Requirement: Contribution objects use ordinary ownership

Extension contributions SHALL be ordinary instances owned by the resolver/UI/session that created them. SDK SHALL not require a universal plugin lifecycle or return per-owner cleanup facts. Operation implementation instances SHALL be bound explicitly and owned by their execution/session runtime.

#### Scenario: UI contribution is replaced

- **WHEN** a UI contribution instance is detached
- **THEN** its ordinary owner releases it without publishing cleanup facts

### Requirement: Host loss is worker-local stop and exit

Android worker SHALL detect Host/transport loss, request plugin cooperative stop, finish possible local cleanup and exit. Host SHALL not maintain a restart-recovery protocol or fabricate business R after loss.

#### Scenario: Host process dies

- **WHEN** worker detects transport loss
- **THEN** it requests cooperative stop and exits without fabricating R

### Requirement: Safe minimal startup does not require a builtin backend

Host SHALL be able to start with zero installed/active Attack contributions and present no available backend. It SHALL not require diagnostic-v1 or another special builtin plugin for catalog readiness.

#### Scenario: Empty installation

- **WHEN** no Attack contribution is active
- **THEN** Host starts with an empty backend list

### Requirement: Bundled product plugins do not receive a runtime bypass

An APK-bundled standard plugin package SHALL use the same installer, installed-directory authority, Registry, exact global/domain activation, classloader and runtime as an imported package. Its bundled origin SHALL be metadata only after discovery.

#### Scenario: Bundled Diagnose is discovered

- **WHEN** Host finds the Diagnose archive in APK assets
- **THEN** it installs and activates the package through the ordinary plugin path
- **AND** no Diagnose-specific loader, projection or binding fallback is used
