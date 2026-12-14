## ADDED Requirements

### Requirement: Host activates AttackSession before execution

PluginContext MUST NOT expose Container. Host SHALL activate exact caller/domain bindings before creating AttackSession. At run time it SHALL bind the applicable Container and call `execute(boundContainer)` exactly once. App UID is first-loop; Shizuku is later.

#### Scenario: preparation 失败

- **WHEN** AttackSession.getQ 抛出 AttackInputException
- **THEN** Host 把错误反馈给 preparation UI
- **AND** 不创建 RunHost physical operation

### Requirement: Container separates business outcome from infrastructure failure

Container MUST hide Binder, PFD, workspace and physical carrier. Attack execution SHALL follow `Host -> AttackSession.execute(boundContainer) -> core -> Container.execute(OperationRef,Q)`. Only AttackSession orchestrates Operation calls; Host MUST NOT call Container a second time. A delivered OperationOutcome<R> is business output. Host MUST NOT force a KRPC interaction lane.

#### Scenario: Later Shizuku increment completes

- **WHEN** core plugin invokes its root Operation through the bound Shizuku Container
- **THEN** worker may deliver one OperationOutcome<R> through Container to AttackSession, which reports it to its runtime UI
- **AND** if no outcome arrives because the worker or transport fails, Host reports RunInfrastructureFailure and releases run occupancy without creating a business result

### Requirement: Infrastructure failure is observed outside business results

Container SHALL throw the public `RunInfrastructureFailure` Exception (message and optional cause) when it cannot deliver an OperationOutcome. AttackSession.execute SHALL propagate it; Host SHALL catch it at that call boundary, release occupancy and display it through AttackUiScope. `onResult` SHALL receive only a delivered OperationOutcome. No result union or failure callback is added.

#### Scenario: Worker panics after partial execution

- **WHEN** the attack worker panics before returning an OperationOutcome
- **THEN** Container throws RunInfrastructureFailure through AttackSession.execute
- **AND** Host catches it at the execute call boundary, releases occupancy and displays it in AttackUiScope without calling onResult

### Requirement: Host freezes generated reference sidecars without interpreting Q

Host MUST use generated transport metadata to enumerate ResourceRef sidecars required by the first loop and freeze their exact revisions in the run snapshot; ArtifactRef uses the same mechanism in a later consumer increment. Worker-scoped ports expose only frozen refs. Host MUST NOT reflect over or interpret business Q fields.

#### Scenario: Declared plan cannot be materialized

- **WHEN** the exact ResourceRef revision is missing or fails decode before Operation entry
- **THEN** Container throws RunInfrastructureFailure through AttackSession.execute and Host releases run occupancy at that call boundary
- **AND** the Diagnose root is not invoked

### Requirement: 合作式终止与日志收尾

取消 MUST 先传递 cooperative stop，由插件清理并退出；Host MUST NOT 默认 kill。cleanup failure MUST 写日志而不得覆写已产生的攻击 outcome。

#### Scenario: 攻击成功但清理日志失败

- **WHEN** Operation 已返回成功且之后 appender close 失败
- **THEN** Host 保留成功 outcome
- **AND** 记录 close failure

### Requirement: Bundled source does not alter runtime identity

After APK discovery, a bundled API-v2 package MUST use the installed-directory, Registry, caller/domain activation, classloader and Container path shared with imported packages. Source provenance MUST NOT select a different loader or grant implicit binding priority.

#### Scenario: Imported Diagnose version overrides a domain binding

- **WHEN** the user binds one domain to an imported exact Diagnose version while the bundled version remains installed
- **THEN** new sessions in that domain use the imported exact binding
- **AND** other domains may continue using the bundled version
