## ADDED Requirements

### Requirement: Host activates AttackSession before execution

PluginContext MUST NOT expose Container. During preparation Host SHALL establish the isolation domain rooted at the exact selected Attack contribution/installation plus the Host domain ID, resolve and activate caller-specific bindings, and only then create the AttackSession and show its Provider UI. At run time Host freezes those bindings, obtains complete Q from the AttackSession, binds the selected App UID or Shizuku Container, and calls `AttackSession.execute(boundContainer)`.

#### Scenario: preparation 失败

- **WHEN** AttackSession.getQ 抛出 AttackInputException
- **THEN** Host 把错误反馈给 preparation UI
- **AND** 不创建 RunHost physical operation

### Requirement: Container separates business outcome from infrastructure failure

Container MUST hide Binder, PFD, workspace and physical carrier. Attack execution SHALL follow `Host -> AttackSession.execute(boundContainer) -> core -> Container.execute(OperationRef,Q)`. A delivered OperationOutcome<R> is business output. Host MUST NOT force a KRPC interaction lane.

#### Scenario: Shizuku 攻击完成

- **WHEN** core plugin invokes its root Operation through the bound Shizuku Container
- **THEN** worker may deliver one OperationOutcome<R> through Container to AttackSession, which reports it to its runtime UI
- **AND** if no outcome arrives because the worker or transport fails, Host reports RunInfrastructureFailure and releases run occupancy without creating a business result

### Requirement: Infrastructure failure is observed outside business results

If worker death, panic or transport interruption prevents delivery, Container SHALL report distinct `RunInfrastructureFailure`. Host SHALL close run occupancy and notify the AttackSession/UI observation surface without fabricating R, OperationOutcome or plugin business failure.

#### Scenario: Worker panics after partial execution

- **WHEN** the attack worker panics before returning an OperationOutcome
- **THEN** the UI can observe RunInfrastructureFailure
- **AND** neither Host nor Container constructs a synthetic R or OperationOutcome

### Requirement: 合作式终止与日志收尾

取消 MUST 先传递 cooperative stop，由插件清理并退出；Host MUST NOT 默认 kill。cleanup failure MUST 写日志而不得覆写已产生的攻击 outcome。

#### Scenario: 攻击成功但清理日志失败

- **WHEN** Operation 已返回成功且之后 appender close 失败
- **THEN** Host 保留成功 outcome
- **AND** 记录 close failure
