# Host v2 replacement design：保留迁移资产，重做业务接线

## 0. Authority与当前状态

本设计依赖[P-BACKEND-X-002/决策06](../plugin-architecture/design.md#p-backend-x-002-decision-06)。原Decision06 Host输入及H1–H5历史批次曾获批准并已产生实现；该批准只证明历史基线，不授权2026-11-28 replacement合同、caller migration或任何新的production source。

用户在H6批准前取代了旧`Backend + PreparationTool + Host typed JSON + primary Operation terminal + no RunTransport`目标。旧H3–H6 exact正文从现行authority移除，由Git历史和[跨计划取代矩阵](../plugin-architecture/design.md#cross-plan-supersession-audit)保留沿革。2026-12-04用户授权面向日志需求实施Host内部kotlinx-rpc；该logging RPC及其App UID证据保持原范围。2026-12-05 Daybreak Blue独立critic对AttackRun/bounded Session顶层authority revision给出PASS，用户回复“好，批准”。批准范围仅为P-BACKEND-X-002/决策06的顶层owner/lifecycle/retry/product-terminal/supersession边界；不覆盖exact mapping、最终Kotlin API、manifest、wire/RPC、timeout或retry数值、production cutover、production implementation或设备证据。该批准取代此前每run execute/snapshot/restart-reconcile目标；不得用旧H6批准扩展其范围。`diagnostic-v1`仍是唯一production truth；除已实施logging RPC范围外的攻击run production source、carrier cutover、Shizuku/Desktop运行与真机均NOT_RUN。

## 1. 已实现且可复用的Host资产

### 1.1 H1/H2/H2.5

- expanded installed directories、filesystem scan、selection/disabled state、固定PluginSet和safe mode；
- required/optional dependency、module loader、ExtensionArea、ServiceContainer、PersistentStateStore；
- format-2 exact plugin/module/extension identity、Operation/KSP基础和plugin-owned native path。

### 1.2 H3

- Android/JVM共享的KMP Compose宿主；
- PluginContext、UI_SESSION owner、统一i18n/message基础和精确generation retention；
- Composition detach后逆序关闭session的物理生命周期。
旧Backend/Custom顶层枚举、Tool页面和固定Host攻击结果布局不是未来合同。

### 1.3 H4

- 受控文件目录、package resource projection、metadata catalog、artifact大字节文件、staging、digest和atomic commit；
- immutable snapshot/lease、卸载后package unavailable和活动snapshot继续可读的物理能力。
旧Host generated serializer、typed JSON内容authority、Host通用CRUD、Preparation直接发布Document及独立Importer/Exporter所有权不是未来合同。

### 1.4 H5

- exact dependency closure、verified materializer、PluginPaths、独立PluginRunRuntime和module loaders；
- RunResources、OperationRegistry、RUN_SESSION service、有限stop和逆序cleanup；
- 平台中立`HOST`与Android专用`SHIZUKU_SHELL`执行身份。
旧JSON ConfigurationSnapshot、Backend primary outcome即产品结果、OperationFacts充当产品模型、Payload/Finish排除和“不需要RunTransport”不是未来合同。

<a id="host-h6-exact-slice"></a>

## 2. AttackDefinition、Operation 与 AttackRun

本次采用 CDA **EVOLUTION**：保留已经工作的 Plugin/Module/Dependency/Extension Point/Extension/Service/Repository/Source/Tool/Operation、物理 RunHost 与日志 RPC，只替换它们之上错误的“万能 Consumer 即产品运行器”目标。

普通 Plugin 可以贡献一个暂称 `AttackDefinition` 的普通扩展。它只把可发现的攻击入口、所需输入与可供 Host 组合的展示贡献关联起来；它不是 Plugin 子类型，不建立 `BackendDefinition`、外层 definition registry、UI/runtime 双投影或特殊安装路径。最终名称、Kotlin 类型、字段、包名和 manifest 表示不在本批冻结。

攻击 root 继续是通用公开 `Operation`。Custom、Tool 或其它普通调用者直接调用它时，只获得原 `OperationOutcome`，调用者自己拥有该次调用；这条路径不读取 Host 的 Payload/Finish、不创建 `AttackRun`，也不产生 GhostLock 产品成功。只有 Host 接受 `AttackDefinition` 后创建的 `AttackRun` 才拥有攻击重试/停止策略、Host 冻结的 Payload/Finish、Session、cleanup、事实汇总与唯一产品终态。

```mermaid
flowchart LR
  DEF[普通 Plugin contribution\n暂称 AttackDefinition] --> HOST[Host task/admission]
  HOST --> RUN[Host-owned AttackRun]
  RUN --> SESSION[RunHost bounded Session]
  SESSION --> ROOT[普通 root Operation]
  ROOT --> OUT[OperationOutcome]
  RUN --> PF[Host-frozen Payload / Finish]
  RUN --> CLEAN[Host cleanup attempt]
  OUT --> TERM[Host product projector]
  PF --> TERM
  CLEAN --> TERM
  CUSTOM[Custom / ordinary caller] --> ROOT
  OUT --> CUSTOMOUT[ordinary caller result only]
```

## 3. Host、Plugin UI 与配置 owner

Host拥有攻击任务入口、`AttackRun` admission、受控 configuration/artifact 文件动作、Session 控制、停止/取消、状态展示与产品终态投影。Plugin 继续通过普通 UI/Extension 机制贡献输入选择、参数与领域展示；Host 组合这些贡献，但不再要求一种通用 Consumer 独占完整运行页、modal、decision dialog 或任意 worker RPC。UI 关闭不能转移 Session owner，也不能让在途攻击变成成功。

需要耐久结构化配置的 type 仍由唯一 repository 拥有 CRUD、bytes/Document 转换、验证、导入/导出、编辑/fork 与 metadata 语义；Host只提供受控文件、catalog transaction、picker、staging、digest 和 atomic commit。Provider/Source 必须在攻击 admission 前产出并提交 ConfigurationRef 或 ArtifactRef；AttackRun 冻结精确 revision/bytes、digest、closure、locale/domain 与 Host Payload/Finish，不能在 worker 中回读 latest catalog。43284 当前 build-time `.incbin` KO 与现有 configuration/source 事实保持，不在本批强制改成 ArtifactRef、ByteArray 或 Document。

## 4. Bounded RunHost Session

RunHost 是 Host 管理的 Session carrier 与资源 owner，不是产品定义或产品成功 owner。当前每个 active attempt 使用一 worker、一 Session、一 root 调用与一 Session terminal；同一 AttackRun 同时至多一个 active Session。Host决定retry时，必须等前一Session进入Finished，再为同一AttackRun创建后继Session；这些是首个实现的默认拓扑，不是把 `worker == Session == AttackRun == root == terminal` 写成永久架构恒等式。扩大 worker pool、并发 root 或跨 Session native 状态必须由真实 caller 重新设计。

Session 状态固定为下列抽象状态；本批不冻结 wire enum、持久化字段或接口方法：

```mermaid
stateDiagram-v2
  [*] --> Starting: Host accepts AttackRun
  Starting --> Running: worker/resources ready and root begins
  Starting --> Cleaning: admission after allocation fails / cancel / carrier loss
  Running --> Cleaning: return / failure / stop / timeout / carrier loss
  Cleaning --> Finished: access cutoff confirmed, cleanup attempted, session facts sealed
  Finished --> [*]
```

- `Starting`：Host 已创建 Session owner，并开始取得 worker、文件 lease、PluginSet/module closure、logging ownership 与运行资源；尚未把 root Operation 的结果当作产品结果。
- `Running`：root Operation 已开始，所有在途调用和 native/resource 使用均登记在同一 Session owner 下。
- `Cleaning`：禁止启动新的危险动作；等待或收束仍在访问资源的 work，并对该 Session 的 cleanup **至多发起一次且一定尝试**。正常返回、失败、取消、超时、worker 崩溃和失联都必须经过此状态。`Finished`的前置条件是已确认carrier access cutoff；未确认时保持Cleaning并保留资源、file/PluginSet lease与slot隔离，禁止创建successor。
- `Finished`：只封存该Session/attempt可观察到的root Operation、Payload、Finish、cleanup、carrier和资源事实；不发布、不暗示AttackRun产品terminal。它保证Session无仍可访问其资源的worker owner。

“一定尝试”不等于“cleanup 一定执行成功”。worker 已死亡或失联时，Host仍执行其实际可达的本地/平台 cleanup，并把不可到达的 worker cleanup 记录为未知或失败事实；不得把无法确认清理改写为成功。每个平台必须有仍存活owner能等待worker自然终结，或权威terminate并观察死亡。Host失联时worker必须自终止，或由外部仍存活owner终止并观察死亡；不恢复/reconnect旧Session。App UID必须证明进程/服务owner的存活与worker cutoff；Shizuku必须证明service/process owner可达并可观察worker死亡；Desktop必须证明child owner在Host失联时仍存活并可等待退出或terminate及观察死亡。这些都是carrier exact mapping前置证明，不代表现状已实现。任何平台当前能力不足，就记录为后续exact blocker并保持该carrier `NOT_RUN`。资源释放遵守：停止新工作 → 确认access cutoff → 尝试攻击cleanup → 停止日志producer并完成适用barrier → 释放run resources、文件与PluginSet lease → Session Finished。cutoff未确认时保持Cleaning，slot/leases/resources隔离保留，不允许successor。

## 5. Payload、Finish、重试与产品终态

Payload/Finish 是 Host-owned `AttackRun` 输入与产品事实，不是所有 Operation 的通用参数，也不由 AttackDefinition 或 root Operation 重解释。公共执行设计中 Payload fail-fast、Finish best-effort/severity 与 root-script 单一 writer 的既有语义继续有效；它们只在 Host-owned AttackRun 中被调用。Operation 的 `SUCCESS` 只说明该 Operation 合同成功，不能单独升级为产品 `SUCCESS`。

Host product projector可保留并评估同一AttackRun各attempt的root、Payload、Finish、cleanup与carrier事实，但产品 `SUCCESS` 必须绑定到一个被选中的successful attempt/session fact cohort：该attempt的root、所需Payload、Finish、cleanup与carrier access cutoff必须全部来自同一Session/attempt，且满足各自成功/安全条件。较早attempt的片段不得填补后继attempt缺失或失败的事实；每个Session分别记录完整可观察事实。retry只有在后继Session形成完整合法cohort时，才可让该cohort覆盖先前可重试业务失败的产品投影，不能抹去任何历史。若未来确需跨attempt组合成功事实，必须另批定义显式协议，本设计不默许拼接。AttackRun只在决定不再创建successor后恰好一次发布产品terminal；Session Finished本身从不发布产品terminal。未确认access cutoff、cleanup安全失败或其它仍可能访问资源的不确定事实阻止successor及最终success。日志、progress、UI文案或“已dispatch”不能补造成功。终态具体枚举保持OPEN。

重试是 AttackRun 的 Host policy：Host只在上一个Session已停止继续危险动作、其资源访问已收束、cleanup已尝试并进入Finished后，才可在同一AttackRun下创建后继Session。普通 Operation 调用不自动重试；worker 崩溃、失联或结果未知不触发自动重放。次数、deadline、用户决策与attempt记录位置在实施前exact mapping中确定，不预造通用retry framework。

## 6. 崩溃、进程死亡与明确非目标

Host owns 收束：worker 崩溃、Binder/KRPC 断开或 child death 都使当前 Session 转入 `Cleaning`。Host先阻止新 work，使用已证明的carrier owner确认或终结仍可能执行的worker，再做可达cleanup；没有足够产品事实时以保守非成功终态结束。Host不能证明某个平台仍有存活owner和access cutoff前，不得把Session标为Finished。Host/app重启后旧RunAttempt只保守归因为UNKNOWN历史，不重新取得旧Session owner，不恢复旧执行、不从worker snapshot或reboot handoff reconcile产品结果。若该历史attempt可能仍有worker存活且cutoff未确认，新Host不得在同一carrier/domain/resource slot接受新的AttackRun；只有worker自终止、外部仍存活owner终止并观察死亡，或可信OS absence proof确认worker死亡且旧slot隔离已释放，才可解除该slot的admission fence。无法证明则该carrier/slot保持blocked/NOT_RUN。此为防止跨distinct AttackRun并发触碰旧资源的安全admission fence，不恢复、接管、重连、replay或reconcile旧Session；不同slot只有在其资源隔离已得到证明时才不受该slot fence影响。

明确不做：设备/应用重启恢复、后台 daemon、worker pool、并发 root、任意 UI RPC、自动重连、旧调用 replay、跨 Session native 状态共享。进程重启后可以读取历史记录用于展示或诊断，但不得把旧 Session 恢复为活跃 owner，也不得从旧日志、marker 或 partial file 推断成功。旧v1 durable handoff/snapshot/reconcile仅为历史/当前实现事实，不进入本目标合同。

## 7. Carrier、execution 与 logging 边界

Android `IRunHost` 继续提供 App UID/Shizuku service 的 bootstrap、权限/执行域核验、PFD/平台文件托管、Binder death 与授权 close/destroy；Desktop child 继续由Host持有process/client。后继mapping必须先证明各平台carrier的仍存活owner、Host失联时的自终止/外部终止、终止观察与access cutoff；任一平台无法证明即为该carrier的exact blocker，相关实现及设备行为保持`NOT_RUN`。RunHost Session的控制消息只服务启动root、停止/取消、有限状态/事实与cleanup协调，不继承旧RunTransport、StartedAck或terminal snapshot authority。

已实现的 `RunHostLoggingRpc` 继续按 [logging-runtime](../logging-runtime/design.md#logging-library-migration-draft)作为 Host 内部日志传输：它可与某个 Session 关联并由同一 owner 协调关闭，但不拥有 AttackRun、Payload/Finish、cleanup 或产品 terminal。日志 RPC 的建立/关闭、barrier、无重连/无重放、Android one-way AIDL transport 与现有 App UID 设备证据保持原范围；不能据此推导 run execution RPC 必须采用同一调用形状，也不能用日志 incomplete 改写 typed 产品事实。平台文件仍走独立 actual/lease，不把 PFD、路径或大字节塞入日志或控制消息。

## 8. Diagnose 与 production cutover

Diagnose最终是普通 trusted builtin Plugin 的普通贡献；如需进入产品攻击运行，它贡献暂称 AttackDefinition 并引用普通 root Operation、repository/source/UI 与 plugin-owned JNA/native。Builtin差异只在 seed/update/removal 政策。Custom 直接调用同一个 Operation 时仍只得到 OperationOutcome。

在 AttackRun/Session exact mapping、caller migration、Android carrier测试和适用门通过前，`diagnostic-v1`保持唯一 production runtime。最终 production cutover 必须同时切换 App caller、format-2 builtin seed/runtime/UI 与 Android App UID/Shizuku carrier，并删除旧 v1 catalog/UI/execution authority；不保留两套 production owner。已有日志 RPC 实现和验证不需要回滚，也不证明这次攻击运行 cutover 已完成。

## 9. 后继实现前 exact mapping

后继细化只能把已定 owner 映射到现有 Host/SDK/carrier，不能重开本设计边界。必须回答：

1. 暂称 AttackDefinition 如何引用普通 Operation 与普通 UI/source contribution，且不增加特殊 Plugin、BackendDefinition 或 manifest 双投影；
2. Host caller 如何创建 AttackRun，Session 关联信息在 UI、Android/Desktop carrier 与历史记录中的最小范围；
3. App UID、Shizuku与Desktop各自仍存活owner是谁；Host失联时由worker自终止还是外部owner终止并观察死亡；如何确认access cutoff。Host重启后，同一carrier/domain/resource slot若仍可能有旧worker，如何由worker自终止、外部owner终止并观察死亡，或可信OS absence proof确认旧worker死亡且隔离释放，才允许新AttackRun admission。无法证明即记录carrier/slot exact blocker并保持NOT_RUN；该门不接管或恢复旧Session。
4. Starting/Running/Cleaning/Finished 如何映射现有 `IRunHost` lifecycle、Desktop child 与 worker control，如何确认失联 worker 不再执行；
5. 每类 Session 资源的创建者、owner、访问截止、cleanup 执行者与逆序释放，如何保证 cleanup 至多一次且一定尝试；
6. root attempt、Host Payload/Finish、retry/stop/cancel、cleanup failure 与唯一产品 terminal 如何合成；
7. Host Compose 状态/决策怎样消费AttackRun；Session Finished与AttackRun product terminal如何分离；
8. logging call 与 Session producer/cleanup/lease 的关闭顺序，同时保留logging-runtime已实现事实。

本批故意不定义最终 Kotlin 接口、字段、包名、manifest schema、wire enum、超时或重试次数。Production source、攻击 execution carrier、Shizuku实际运行、Desktop Ktor child、AVD攻击链与真机攻击成功保持 `NOT_RUN`；已有 App UID logging RPC 证据仍只证明日志链。

## 10. 串行批次与依赖

1. 本轮上层 authority 修订完成作者自检、非作者 design-critic 与用户认可；在此之前不修改受影响的攻击 run production source。
2. 在同一 OpenSpec 中完成§9的 exact mapping，并同步 SDK/Host caller 与目标 UML；若实质边界改变，重新走对应批准门。
3. 分批实现 SDK/Host contribution 接线、Session/carrier 与 product projector；每批只在前置产出通过适用门后进入下一批，logging RPC 现有实现作为保留依赖而非待重写项。
4. 原子切换 Diagnose production caller并删除旧 authority；随后依次执行 Host/Android 集成、AVD/进程死亡与目标真机门。43499、43284、98260与Custom仍按各自真实 caller/deferred状态推进，不因本设计自动获批。

## 11. 验收与作者自检场景

| 层级 | 必须观察 | 只能证明 |
| --- | --- | --- |
| 设计/静态 | 单一 AttackDefinition contribution；Operation/AttackRun边界；Host/UI/Session owner；四态与所有出口经Cleaning；无重启恢复/daemon/pool/任意UI RPC；目标UML与Beads同步 | 设计自洽，可进入critic/批准；不证明实现 |
| SDK/Host JVM | 普通Operation直调只返回OperationOutcome；Host AttackRun冻结exact refs与Payload/Finish；retry前收束旧attempt；cleanup一次门覆盖正常/失败/取消/崩溃/失联；product projector拒绝缺失事实 | 进程内合同；不证明Binder或设备 |
| Android/Desktop集成 | App UID、Shizuku、Desktop各自真实carrier把Starting/Running/Cleaning/Finished、worker death、停止新work、cleanup尝试、资源释放和logging关闭顺序落实；无自动重连/replay | 对应carrier集成；不证明攻击成功 |
| 目标真机 | 明确设备serial/固件/PluginSet/config revision/artifact digest；root攻击事实、实际Payload效果、Finish、cleanup与Host唯一terminal原始记录 | 仅该设备与运行；未执行保持NOT_RUN |

作者自检反例：

- root Operation返回成功后，required Payload失败；若 UI 显示产品成功，说明 OperationOutcome 被错误提升为产品 authority，设计失败。
- worker在root仍可能执行时失联；若Host先释放workspace或创建retry的后继Session，旧访问者可能继续使用已释放资源或与新attempt并行，设计失败。正确行为是进入Cleaning、阻止新work、确认/终结worker、尝试一次cleanup并Finished，之后同一AttackRun才可创建后继Session。
- cleanup在worker正常返回和Binder death两条回调同时到达；若两边都能调用cleanup，设计失败。Session owner必须让至多一个调用取得cleanup执行权，同时保留另一条事实。
- 应用重启后发现旧日志或partial result；若系统恢复旧Session或推断成功，违反明确非目标。它只能显示历史/未知记录并创建全新AttackRun。
- 前次Session有成功的required Payload片段，后继Session的required Payload未知；若projector跨attempt拼出SUCCESS，违反单cohort合同。只有后继Session自身完整满足root、Payload、Finish、cleanup与carrier cutoff，才可形成产品SUCCESS。
- Host重启后旧worker仍可能访问同一slot；若新Host接受另一个AttackRun而未证明worker死亡及slot隔离释放，两个distinct AttackRun可能触碰同一资源。Admission fence只封锁该slot并等待证明，不接管或恢复旧Session。

这些是设计推演，不是运行证据。Daybreak Blue已对本次顶层authority修订给出独立critic PASS，用户于2026-12-05回复“好，批准”；批准仅限顶层owner/lifecycle/retry/product-terminal/supersession边界，exact mapping及实现、cutover和设备门仍未获批准或验证。
