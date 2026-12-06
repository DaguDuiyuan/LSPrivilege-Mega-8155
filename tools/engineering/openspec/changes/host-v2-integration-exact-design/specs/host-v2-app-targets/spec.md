## ADDED Requirements

### Requirement: KMP extraction is limited to plugin shell contracts

Shared App code SHALL contain Compose plugin shell, i18n and common state only; Android adapters remain platform-owned. Desktop/Windows remain later TODOs and SHALL NOT gate Android production work.

#### Scenario: Android-only adapter is required

- **WHEN** the plugin task needs picker/process services
- **THEN** Host advertises only the Android adapter available on the current target

### Requirement: Application coordinator owns AttackRun

RunViewModel SHALL submit the selected AttackDefinition to an application-scoped coordinator. The coordinator SHALL assemble/freeze Q once and own AttackRun, outer retry and product terminal. Plugin UI and worker SHALL not create or finalize AttackRun.

#### Scenario: User presses Run

- **WHEN** inputs are complete
- **THEN** Host constructs one Q and creates AttackRun before starting a bounded Session
