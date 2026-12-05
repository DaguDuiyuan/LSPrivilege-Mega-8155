## ADDED Requirements

### Requirement: KMP extraction is limited to plugin shell contracts

Shared App code SHALL contain Compose plugin shell/i18n/common state only; Android/Desktop adapters remain platform-owned. Plugins use responsive UI and target declarations rather than Host-specific module knowledge.

#### Scenario: Desktop lacks an Android adapter

- **WHEN** plugin UI runs in Desktop Host
- **THEN** the shared shell is available but Android-only picker/process services are not advertised.

### Requirement: Application-scoped coordinator owns AttackRun

Production SHALL evolve the current RunSessionCoordinator behind RunBackendUseCase into the application-scoped AttackRunCoordinator. RunViewModel SHALL submit and observe only through that owner. Plugin UI, PluginRunCoordinator and RunHost worker SHALL NOT create or finalize AttackRun.

#### Scenario: User presses the unified Run button

- **WHEN** RunViewModel submits the selected AttackDefinition
- **THEN** the application coordinator assembles/freezes Q and creates AttackRun before dispatching a bounded Session
