## ADDED Requirements

### Requirement: Diagnose waits for the contracted Android path

Diagnose SHALL migrate only after AttackDefinition, one-Q Generated SPI, Host configuration/artifact consumers, Android stop/decision/progress mapping, worker Host-loss self-exit and applicable gates are implemented and verified. Desktop SHALL not block Android.

#### Scenario: Prerequisites remain NOT_RUN

- **WHEN** cutover readiness is evaluated
- **THEN** diagnostic-v1 remains the sole production runtime

### Requirement: Diagnose is an ordinary trusted plugin contribution

Diagnose SHALL use the same installer, PluginSet, extensions/services, Operation, plugin-owned native, Host task and AttackRun path as external plugins. The SDK/Host SHALL provide the shared JNA classes and Android Host target's matching `jnidispatch`; Diagnose remains free to use JNA/JNI/other FFI within its trusted plugin owner. Builtin status SHALL change seed/update/removal policy only.

#### Scenario: Diagnose loads native code

- **WHEN** its Operation starts
- **THEN** Diagnose plugin code uses the shared SDK JNA identity to load its packaged binding, while Host validates/materializes packaged artifacts and does not load/bind Diagnose symbols or impose the retired v1 APK/Host JNA isolation gate

### Requirement: Production cutover is atomic

One cutover SHALL route App bootstrap/task/runtime and Diagnose through v2 and remove reachable v1 catalog/UI/execution authority. No compatibility shim SHALL create dual production authorities.

#### Scenario: Diagnose v2 becomes selectable

- **WHEN** the production build is inspected
- **THEN** the same build has no reachable diagnostic-v1 production registration or second result authority

### Requirement: Diagnose outcome is not rewritten by Host cleanup

Diagnose SHALL return ordinary OperationOutcome. Host runtime close diagnostics SHALL not change a received outcome or create cleanup facts/verdicts.

#### Scenario: Runtime owner close fails after result

- **WHEN** Host already received the Diagnose outcome
- **THEN** that outcome remains unchanged and the close error is logged separately
