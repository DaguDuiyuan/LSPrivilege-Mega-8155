## ADDED Requirements

### Requirement: Custom uses the Advanced dynamic Operation API

Lua, JavaScript and WebUI Custom plugins SHALL discover only published Operation descriptors and invoke them through the Host-provided registry-mediated dynamic invoker. Dynamic values SHALL be validated against generated owner/type/domain/ref guards.

#### Scenario: Script invokes an Extractor algorithm

- **WHEN** it selects a published OperationRef and supplies a valid request
- **THEN** the generated adapter and Registry reach the same provider implementation as a typed caller

### Requirement: Custom has no bypass

Custom SHALL NOT receive reflection access, provider implementation classes, ServiceContainer, Dispatcher, RunResources, Host native handles or script-only bindings.

#### Scenario: Script names a private helper

- **WHEN** no generated public Operation exists
- **THEN** the call is unavailable before provider/native entry

### Requirement: Direct attack invocation is not AttackRun

Custom MAY call a published attack root only with its complete Q. The call SHALL return ordinary OperationOutcome and SHALL NOT create AttackRun, outer retry or product terminal.

#### Scenario: Script calls attack root directly

- **WHEN** all Q and domain guards pass
- **THEN** Registry executes the Operation as an ordinary call and Host does not promote it to product execution
