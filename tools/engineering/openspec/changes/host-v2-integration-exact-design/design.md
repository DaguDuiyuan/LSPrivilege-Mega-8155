# Host v2 replacement design：保留迁移资产，重做业务接线

## 0. Authority与当前状态

本设计依赖[P-BACKEND-X-002/决策06](../plugin-architecture/design.md#p-backend-x-002-decision-06)。原Decision06 Host输入及H1–H5历史批次曾获批准并已产生实现；该批准只证明历史基线，不授权2026-11-28 replacement合同、caller migration或任何新的production source。2026-12-05用户明确批准AttackRun/bounded Session顶层owner边界；其后48fdee75所录OperationControl、第二Operation参数及AttackExecutionFacts SDK框架未获批准。本纠正按历史H6批准记录恢复每Session双向execute语义，但仅保留本文件定义的最小事件流；48fdee75由本纠正取代，不视为获批。

用户在H6批准前取代了旧`Backend + PreparationTool + Host typed JSON + primary Operation terminal + no RunTransport`目标。旧H3–H6 exact正文从现行authority移除，由Git历史和[跨计划取代矩阵](../plugin-architecture/design.md#cross-plan-supersession-audit)保留沿革。2026-12-04用户授权面向日志需求实施Host内部kotlinx-rpc；该logging RPC及其App UID证据保持原范围。2026-12-05 Daybreak Blue独立critic对AttackRun/bounded Session顶层authority revision给出PASS，用户回复“好，批准”。批准范围仅为P-BACKEND-X-002/决策06的顶层owner/lifecycle/retry/product-terminal/supersession边界；不覆盖exact mapping、最终Kotlin API、manifest、wire/RPC、timeout或retry数值、production cutover、production implementation或设备证据。该批准取代此前SnapshotAvailable/durable snapshot/restart-reconcile目标；按本纠正恢复历史上批准的每Session双向execute控制调用，不恢复持久快照或重启交接。`diagnostic-v1`仍是唯一production truth；除已实施logging RPC范围外的攻击run production source、carrier cutover、Shizuku/Desktop运行与真机均NOT_RUN。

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

普通Plugin可以贡献一个`AttackDefinition`普通扩展。该名称在本exact design中定稿，因为它只表达“一个可被Host选择的攻击定义”，不把Plugin、Operation或产品运行器改成特殊种类。贡献的最小职责固定为exact contribution identity、一个普通root `OperationRef`、`AttackRequestAssembler<Q>`和可组合领域UI factory。root Q的source slots仍只来自KSP descriptor；contribution不得复制slot/ref清单，不建立`BackendDefinition`、外层definition registry、UI/runtime双投影或特殊安装路径。最终Kotlin包名和manifest字段布局留给ABI实现批，不影响这些已冻结职责。

攻击root继续是通用公开`Operation`，其唯一业务输入Q必须完整包含插件参数、Configuration/Artifact refs、`PayloadDefinition`与`FinishDefinition`。Host在点击运行时把已完成source选择、插件UI options及当前Host Payload/Finish状态交给assembler，一次构造Q；generated binder对整个Q执行一次encode/ref collection/freeze，worker一次decode/hydrate后调用同一`method(Q)`。Q外不得再有ProductInvocationEnvelope、Payload/Finish副本或隐藏RUN_SESSION执行capability。每Session由Host调用`execute(request, hostCommands): Flow<WorkerEvent>`；HostCommand限Cancel与DecisionResponse，WorkerEvent限Started、必要Progress、DecisionRequest及完成该Session所需的最小结果/terminal事件。kRPC提供调用关联与取消，不另造route/router/direction envelope/generic correlation/replay，也不增加Operation参数或SDK控制框架。

Custom、Tool或其它普通调用者调用同一Operation时也提供该Operation要求的完整Q；若Q合同允许，可显式使用empty Payload/Finish。调用者只获得`OperationOutcome`，不创建`AttackRun`或GhostLock产品终态。Host不为可信Plugin增加per-call权限系统；产品owner的区别来自是否存在Host-owned AttackRun，而不是阻止普通Operation调用。

```mermaid
flowchart LR
  DEF[普通 Plugin contribution\nAttackDefinition] --> HOST[Host task/admission]
  HOST --> Q[assemble one complete Q<br/>options + refs + Payload + Finish]
  Q --> RUN[Host-owned AttackRun]
  RUN --> SESSION[RunHost bounded Session]
  SESSION --> ROOT[same ordinary root Operation<br/>one Q]
  ROOT --> OUT[existing OperationOutcome / product facts]
  SESSION --> SAFE[carrier / resource / logging facts]
  OUT --> TERM[Host product projector]
  SAFE --> TERM
  CUSTOM[Custom / ordinary caller] --> ROOT
  OUT --> CUSTOMOUT[ordinary caller result only]
```

## 3. Host、Plugin UI 与配置 owner

Host拥有攻击任务入口、`AttackRun` admission、受控 configuration/artifact 文件动作、Session 控制、停止/取消、状态展示与产品终态投影。Plugin 继续通过普通 UI/Extension 机制贡献输入选择、参数与领域展示；Host 组合这些贡献，但不再要求一种通用 Consumer 独占完整运行页、modal、decision dialog 或任意 worker RPC。UI 关闭不能转移 Session owner，也不能让在途攻击变成成功。

需要耐久结构化配置的type仍由唯一repository拥有CRUD、bytes/Document转换、验证、导入/导出、编辑/fork与metadata语义；Host只提供受控文件、catalog transaction、picker、staging、digest和atomic commit。Provider/Source必须在攻击admission前产出并提交ConfigurationRef或ArtifactRef。当前Android domain中的`PayloadDefinition`、`FinishDefinition`及其item/enum迁到`plugin-devel/api`共享Operation DTO合同，Host UI/repository与Plugin Q都引用同一类型；旧Host包定义删除而不是保留adapter副本。script/LKM等文件字段从URI字符串迁为`ArtifactRef`，picker URI只可停留在导入中的UI临时状态，须先经现有ArtifactManager原子ingest。Host点击Run后才把同一当前状态值放入Q，AttackRun冻结Q collector指向的exact revision/bytes/digest、closure、locale/domain；worker不能回读latest catalog或ContentResolver。43284当前build-time`.incbin` KO保持，不在本批强制改成外部ArtifactRef。

现有root-script plan/renderer/result语义继续作为可迁移资产，但产品执行owner从Host `ProductRunPreparer`迁入builtin攻击Plugin的Operation实现：Operation用Q中的Payload/Finish和RunResources解析的managed artifacts，在真实root window编排core、Payload、Finish与domain cleanup。Host preview可继续调用纯renderer，但Host run path不得另建PayloadExecutor、FinishExecutor或在Operation返回后补跑脚本。

## 4. Bounded RunHost Session

RunHost 是 Host 管理的 Session carrier 与资源 owner，不是产品定义或产品成功 owner。当前每个 active attempt 使用一 worker、一 Session、一 root 调用与一 Session terminal；同一 AttackRun 同时至多一个 active Session。Host决定retry时，必须等前一Session进入Finished，再为同一AttackRun创建后继Session；这些是首个实现的默认拓扑，不是把 `worker == Session == AttackRun == root == terminal` 写成永久架构恒等式。扩大 worker pool、并发 root 或跨 Session native 状态必须由真实 caller 重新设计。

Session 状态固定为下列抽象状态；本批不冻结 wire enum、持久化字段或接口方法：

```mermaid
stateDiagram-v2
  [*] --> Starting: Host accepts AttackRun
  Starting --> Running: worker/resources ready and root begins
  Starting --> Cleaning: admission after allocation fails / cancel / carrier loss
  Running --> Cleaning: return / failure / stop / timeout / carrier loss
  Cleaning --> Finished: access cutoff confirmed and cleanup disposition sealed, session facts sealed
  Finished --> [*]
```

- `Starting`：Host 已创建 Session owner，并开始取得 worker、文件 lease、PluginSet/module closure、logging ownership 与运行资源；尚未把 root Operation 的结果当作产品结果。
- `Running`：root Operation已实际进入，所有在途调用和native/resource使用均登记在同一Session owner下。内层step/race retry及pending decision都是Running子状态，不改变attempt/Session identity。
- `Cleaning`：禁止启动新的危险动作。若worker及插件stop handler可达，正常完成或Cancel都由插件在安全点通过at-most-once gate执行domain cleanup、返回结果并安全自退出，Session记录结果；Host停止日志producer并完成适用barrier，只观察实际退出。若worker不可达、崩溃或已死亡，Host不发送stop/cleanup请求，cleanup记为UNKNOWN/FAILED/UNREACHABLE，仅收束Host-side资源并等待实际death/可信OS absence。cutoff未确认时保留slot/lease/resource隔离，不得Finished或创建successor。
- `Finished`：只有在worker access cutoff confirmed且cleanup disposition已sealed后，才封存该Session/attempt的root Operation、Payload、Finish、cleanup、carrier和资源事实；cleanup disposition可记录success、failed、unknown或unreachable。Finished不发布、不暗示AttackRun产品terminal。cleanup不安全或未知仍按既有规则阻止successor与product SUCCESS。

cleanup disposition sealed不等于cleanup成功。worker及插件stop handler可达时，插件必须在安全点至多一次执行domain cleanup、报告结果并自退出；owner只观察实际退出/死亡。worker不可达、崩溃或已死亡时，Host不得向其发送stop/cleanup请求或补做插件domain cleanup，只将cleanup记为UNKNOWN/FAILED/UNREACHABLE，收束自身可达的平台资源与logging，并等待实际death或可信OS absence。实际死亡/absence证明access cutoff，但不把cleanup改写为成功。强杀若被单独触发属非正常、可能不安全、非成功处置；强杀动作本身不证明cutoff，不证明cleanup安全，也不支持carrier。Restart admission fence只在实际worker death或可信OS absence和旧slot隔离释放都确认后解除，不采取外部terminate worker的正常路径。App UID、Shizuku及Desktop都必须证明活着的worker/stop handler能安全清理并自退出，以及owner能观察退出；不具备该路径或证据时为exact blocker/NOT_RUN。Session只在cutoff confirmed且cleanup disposition sealed后Finished，即使cleanup为failed/unknown/unreachable也可封存attempt；但这些非安全结果仍阻止successor与product SUCCESS。资源收束顺序为：插件安全点domain cleanup及结果 → Host停止logging producer/完成适用barrier → worker安全自退出与owner观察cutoff，或不可达时只等待实际death/OS absence → cutoff确认后释放Host-side resources、文件与PluginSet lease并seal cleanup disposition → Session Finished。cutoff未确认时仍Cleaning且不释放、不successor。

## 5. Payload、Finish、重试与产品终态

Payload/Finish由Host UI/repository拥有编辑状态，但在一次Operation execution中只以Q字段出现。Host组装Q后不得另存可执行副本；root Operation内部按现有Payload fail-fast、Finish best-effort/severity与root-script单一writer语义决定core/root window、step retry、Payload、Finish和domain cleanup顺序。Operation返回其现有`OperationOutcome<Result>`，不能单独升级为产品`SUCCESS`。

继续使用现有单参数`method(Q)`、`OperationOutcome<Result>`与既有产品事实/terminal合同，不新增强制SDK事实模型。Session事件流在Operation返回后携带现有结果，并在worker死亡/调用异常时以最小terminal事实结束；Session owner封存同attempt可观察到的Operation、Payload、Finish、domain/resource cleanup、logging disposition与carrier cutoff事实。日志、文案、progress和退出码不得补造业务事实。

Host product projector可保留并评估同一AttackRun各attempt的root、Payload、Finish、cleanup与carrier事实，但产品 `SUCCESS` 必须绑定到一个被选中的successful attempt/session fact cohort：该attempt的root、所需Payload、Finish、cleanup与carrier access cutoff必须全部来自同一Session/attempt，且满足各自成功/安全条件。较早attempt的片段不得填补后继attempt缺失或失败的事实；每个Session分别记录完整可观察事实。retry只有在后继Session形成完整合法cohort时，才可让该cohort覆盖先前可重试业务失败的产品投影，不能抹去任何历史。若未来确需跨attempt组合成功事实，必须另批定义显式协议，本设计不默许拼接。AttackRun只在决定不再创建successor后恰好一次发布产品terminal；Session Finished本身从不发布产品terminal。未确认access cutoff、cleanup安全失败或其它仍可能访问资源的不确定事实阻止successor及最终success。日志、progress、UI文案或“已dispatch”不能补造成功。终态具体枚举保持OPEN。

两类retry严格分离：

- **内层step/race retry与用户decision**由同一次Operation invocation拥有，发生在同一attempt/Session Running期间，可继续持有native上下文。目标消息语义是在同一Session调用内由WorkerEvent.DecisionRequest与HostCommand.DecisionResponse往返，不增加Operation参数、OperationControl或替代控制框架；但当前H5 `method(Q)`/插件侧没有可触达的DecisionRequest发起入口，该映射是独立exact blocker/NOT_RUN。dismiss、UI不可用、deadline、Host cancel或Host失联一律按Stop并进入同一Operation cleanup。每个request在同一invocation内只有一个terminal decision；它不得使用外层attempt counter或产品terminal。
- **外层overall Operation rerun**由AttackRun policy拥有。只有前一Session Finished后，Host才能为同一AttackRun创建successor attempt/worker/Session/root invocation；successor复用该AttackRun冻结的完整Q，不重新读UI/catalog。旧AttackRun已terminal、Q任一字段改变、新boot auto attack或新外部调度都创建新AttackRun并重新组装/冻结Q。boot auto AttackRun内部仍可按policy有successor。worker崩溃、失联、cutoff未知或cleanup安全失败不触发自动重放。

AttackRun最小状态固定为`Active`、`AwaitingOverallDecision`与`Terminal`；创建后直接进入首个active attempt。attempt只关联一个Session并在Finished后封存facts，不另建可漂移的业务状态机。Session仍只有四态；`PendingDecision`只是Running期间的关联记录。外层Continue创建successor，Stop/dismiss/deadline发布保守terminal；产品terminal后任何“再次运行”都是新AttackRun。

## 6. 崩溃、进程死亡与明确非目标

Host owns 收束：worker崩溃、Binder/KRPC断开或child death都使当前Session转入`Cleaning`。Host先阻止新work。Session Transport仍连接时，Host经该Transport请求合作Stop，插件安全cleanup、报告结果并自退出，owner只观察；Host loss时若worker内callback-death路径仍能触达插件stop handler，则worker本地执行安全cleanup、记录结果并自退出，owner只观察实际退出。worker/stop handler不可达、崩溃或已死亡时不向worker发stop/cleanup请求，cleanup记UNKNOWN/FAILED/UNREACHABLE，Host仅收束Host-side资源/logging并等待实际death或可信OS absence。若Session owner未直接取得插件结果，sealed cleanup disposition保持UNKNOWN。强杀可能不安全、非正常且非成功，不能证明cleanup安全或carrier支持。没有足够产品事实时以保守非成功终态结束。Host不能证明access cutoff前不得把Session标为Finished。Host/app重启后旧RunAttempt只保守归因为UNKNOWN历史，不重新取得旧Session owner，不恢复旧执行、不从worker snapshot或reboot handoff reconcile产品结果。若该历史attempt可能仍有worker存活且cutoff未确认，新Host不得在同一carrier/domain/resource slot接受新的AttackRun；只有观察到worker实际死亡或可信OS absence proof确认worker死亡，且旧slot隔离已释放，才可解除该slot的admission fence；外部owner不主动terminate worker作为解封路径。无法证明则该carrier/slot保持blocked/NOT_RUN。此为防止跨distinct AttackRun并发触碰旧资源的安全admission fence，不恢复、接管、重连、replay或reconcile旧Session；不同slot只有在其资源隔离已得到证明时才不受该slot fence影响。

明确不做：设备/应用重启恢复、后台 daemon、worker pool、并发 root、任意 UI RPC、自动重连、旧调用 replay、跨 Session native 状态共享。进程重启后可以读取历史记录用于展示或诊断，但不得把旧 Session 恢复为活跃 owner，也不得从旧日志、marker 或 partial file 推断成功。旧v1 durable handoff/snapshot/reconcile仅为历史/当前实现事实，不进入本目标合同。

## 7. Carrier、execution 与 logging 边界

Android `IRunHost.prepare`继续只做App UID/Shizuku service bootstrap、权限/执行域核验、PFD/平台文件托管与物理资源准备，不执行Provider或插件prepare。H5已有的真实插件调用链是`PluginRunSession` → `OperationRegistry.invoke(OperationCall)` → generated `OperationDispatcher` → 单参数`method(Q)`；同一RUN_SESSION可由插件贡献既有`RunSessionStopHandler.requestStop()`。历史H6已批准的HostCommand.Cancel/DecisionResponse与WorkerEvent仍可使用每Session execute调用承载，不增加Operation参数或新wire/transport。当前Android `IRunHost`只实现旧prepare/start/cancel/requestClose/destroy生命周期，现有KRPC `KrpcTransport`接入的是logging RPC；尚无run execute service把该双向调用连到H5 `PluginRunSession`/OperationRegistry。因此“existing Transport → Session stop entry → method(Q)”是exact mapping blocker：须在已批准的Transport与现有H5调用链之间完成映射，不能把它描述为已经接通，也不得据此增造插件接口或第二控制框架。

正常Cancel是Host经每Session Transport发送既有`HostCommand.Cancel`并保持调用可用，等待WorkerEvent中的现有Operation结果/最小Session terminal；它不是取消底层kRPC调用或直接kill worker。Session stop须走现有RUN_SESSION插件停止入口，让插件在自身安全点停止启动危险步骤、执行native/domain cleanup，再返回结果。当前`PluginRunSession.requestStop()`虽通知`RunSessionStopHandler`，同时立即cancel Operation job，因此不能证明正常Cancel已等到插件cleanup并取得结果；此调用时序也属于exact mapping blocker，当前不得宣称该能力已实现。Host loss时若worker内callback-death路径仍能触达插件stop handler，则该handler安全cleanup、记录结果并让worker自退出，owner只观察实际退出；若Session owner收不到结果，cleanup disposition保持UNKNOWN。worker/stop handler不可达、崩溃或已死亡时不向worker发stop/cleanup请求，cleanup记UNKNOWN/FAILED/UNREACHABLE，仅收束Host-side资源/logging并等待实际death/可信OS absence。强杀若被单独触发属非正常、可能不安全、非成功处置，不能证明cleanup安全或支持carrier；在cutoff/absence proof前Session保持Cleaning并保留资源与slot，禁止successor。

App UID首版由`:flowhost` worker内Session controller在App callback Binder death后请求插件Stop；若worker/stop handler仍可达，则在安全点cleanup、报告结果并自退出，owner观察实际死亡。当前`AppUidRunHostService`在callback death/unbind直接`killProcess`不证明安全cleanup；只有实际死亡观察或可信OS absence可证明cutoff，cleanup仍UNKNOWN/FAILED。该强杀路径可能不安全且不能支持carrier，production mapping必须改造并在AVD/process-death门验证。Host自身重启后须等实际死亡/absence与slot释放后才解除同slot fence，不接管旧Session。

Shizuku worker须证明Host callback death时可在worker内触发插件stop handler、安全cleanup并自退出；App存活时Host只观察UserService Binder death。当前`ShizukuShellRunHostService`没有等价callback-death cleanup owner，client的in-memory quarantine也不能跨App死亡，且`.daemon(false)`的安全自退出/absence proof尚无真机证据。因此Shizuku保持exact blocker/NOT_RUN；不得假定Shizuku manager会代为安全cleanup或以主动terminate worker解封。Desktop TODO也必须证明child内插件安全cleanup后自退出、owner只观察death/absence，不设计外部主动terminate。

已实现的 `RunHostLoggingRpc` 继续按 [logging-runtime](../logging-runtime/design.md#logging-library-migration-draft)作为 Host 内部日志传输：它可与某个 Session 关联并由同一 owner 协调关闭，但不拥有 AttackRun、Payload/Finish、cleanup 或产品 terminal。日志 RPC 的建立/关闭、barrier、无重连/无重放、Android one-way AIDL transport 与现有 App UID 设备证据保持原范围；不能据此推导 run execution RPC 必须采用同一调用形状，也不能用日志 incomplete 改写 typed 产品事实。平台文件仍走独立 actual/lease，不把 PFD、路径或大字节塞入日志或控制消息。

## 8. Diagnose 与 production cutover

Diagnose最终是普通trusted builtin Plugin的普通贡献；如需进入产品攻击运行，它贡献AttackDefinition并引用普通root Operation、repository/source/UI与plugin-owned JNA/native。Builtin差异只在seed/update/removal政策。Custom直接调用同一个Operation时仍只得到OperationOutcome。

在 AttackRun/Session exact mapping、caller migration、Android carrier测试和适用门通过前，`diagnostic-v1`保持唯一 production runtime。最终 production cutover 必须同时切换 App caller、format-2 builtin seed/runtime/UI 与 Android App UID/Shizuku carrier，并删除旧 v1 catalog/UI/execution authority；不保留两套 production owner。已有日志 RPC 实现和验证不需要回滚，也不证明这次攻击运行 cutover 已完成。

## 9. Exact caller与实现映射

真实production入口固定映射为：`RunViewModel.onPrimaryAction` → `RunBackendUseCase.start` → application-scoped `RunSessionCoordinator`。H6把最后者替换/演进为`AttackRunCoordinator`，而不是让Plugin UI、`PluginRunCoordinator`或worker创建AttackRun。RunPage保留Host顶层AttackDefinition selector、配置/source入口、统一运行按钮、日志/状态区域和Host dialog shell；Plugin只贡献领域设置/UI。Provider UI只在generated slot的Host source flow按需打开。

点击运行的线性化点依次为：确认exact AttackDefinition/root/domain → 完成Provider与repository/Artifact提交 → 取得Host Payload/Finish状态并把URI文件ingest为ArtifactRef → assembler产出完整Q → generated binder一次encode/collect并交叉校验 → 冻结collector refs/bytes、exact closure、locale/domain → 创建AttackRun。任一步失败都不创建AttackRun。successor attempt只复用这份冻结Q与owners；新AttackRun重新走全链。

worker用现有H5 materializer、PluginRunRuntime、RunResources、OperationRegistry与generated dispatcher打开同一root。Host通过每Session双向execute Flow启动同一Operation的单参数`method(Q)`；Session向AttackRun交付既有OperationOutcome/产品事实，并附该Session carrier/resource/logging事实。runtime close拆为domain cleanup、producer/barrier、cutoff后resource/lease释放阶段。现有runtime只支持`ExecutionDomain.HOST`，Android App UID/Shizuku materializer仍未实现，属于后继production实现而非设计事实。

本设计修正明确了Transport目标、复用的H5 Operation/stop入口及当前缺少的连接。非作者critic已完成，H6-EXACT-CRITIC-01/02均CLOSED，新增阻断0；用户于2026-12-05明确批准本H6 exact mapping（原话：“认可 P-BACKEND-X-002/H6 exact mapping”）；批准范围为当前设计映射，包括既有Transport、协作Cancel/plugin cleanup、四态Session及cleanup disposition/cutoff。DecisionRequest插件侧入口与Cancel bridge仍是实施前置阻断/NOT_RUN；该批准不证明production source、Android/Shizuku/Desktop carrier、AVD、真机或设备cleanup行为。仍故意不冻结无消费者字段、Kotlin包名、manifest字段布局、Binder/kotlinx-rpc具体message、timeout/retry数值或Desktop实现。Production source、攻击carrier、Shizuku实际运行、Desktop child、AVD攻击链与真机攻击成功保持`NOT_RUN`；已有App UID logging RPC证据仍只证明日志链。

## 10. 串行批次与依赖

1. 本轮上层 authority 修订完成作者自检、非作者 design-critic 与用户认可；在此之前不修改受影响的攻击 run production source。
2. 本批完成§9 exact mapping并同步SDK/Host caller与目标UML；作者自检、非作者critic及2026-12-05用户批准均已完成。实施仍须先关闭已批准映射中的插件侧DecisionRequest入口与Transport-to-H5 Cancel bridge阻断。
3. 分批实现 SDK/Host contribution 接线、Session/carrier 与 product projector；每批只在前置产出通过适用门后进入下一批，logging RPC 现有实现作为保留依赖而非待重写项。
4. 原子切换 Diagnose production caller并删除旧 authority；随后依次执行 Host/Android 集成、AVD/进程死亡与目标真机门。43499、43284、98260与Custom仍按各自真实 caller/deferred状态推进，不因本设计自动获批。

## 11. 验收与作者自检场景

| 层级 | 必须观察 | 只能证明 |
| --- | --- | --- |
| 设计/静态 | 单一AttackDefinition；完整Q含Payload/Finish且只有一份collector；内外retry分离；Host/UI/Session owner；四态与所有出口经Cleaning；无重启恢复/daemon/pool/任意UI RPC；目标UML与Beads同步 | 设计自洽，可进入critic/批准；不证明实现 |
| SDK/Host JVM | Custom与Host使用同一Q/Operation；generated binder一次freeze；Running期DecisionRequest/DecisionResponse；successor复用Q；cleanup一次门覆盖正常/失败/取消/崩溃/失联；projector拒绝缺失事实 | 进程内合同；不证明Binder或设备 |
| Android/Desktop集成 | App UID、Shizuku、Desktop各自真实carrier把Starting/Running/Cleaning/Finished、worker death、停止新work、cleanup尝试、资源释放和logging关闭顺序落实；无自动重连/replay | 对应carrier集成；不证明攻击成功 |
| 目标真机 | 明确设备serial/固件/PluginSet/config revision/artifact digest；root攻击事实、实际Payload效果、Finish、cleanup与Host唯一terminal原始记录 | 仅该设备与运行；未执行保持NOT_RUN |

作者自检五条完整调用链：

- **43499内层retry**：Host用profile ConfigurationRef、CPU/attempt options、PayloadDefinition和FinishDefinition组装一个Q并一次冻结；worker进入同一43499 Operation/native race。达到插件判据时，目标语义是在当前Session Transport内由WorkerEvent.DecisionRequest与HostCommand.DecisionResponse往返，继续后仍在同一invocation、同一native上下文，不增加attempt。但当前H5 `method(Q)`/插件侧没有可触达的DecisionRequest发起入口；该映射是独立exact blocker/NOT_RUN，不能描述为当前能力或增造API。随后Operation按既有合同完成Payload、Finish、domain cleanup并返回结果；required Payload失败不得投影为产品成功。
- **boot auto外层rerun**：每次boot事件创建新AttackRun并重新组装/冻结Q。attempt 1完整Operation失败且Session Finished后，overall policy才可用同一冻结Q创建attempt 2；attempt 2形成完整cohort后覆盖可重试业务投影但保留attempt 1，最后只发布一次terminal。boot事件不得接到上一AttackRun历史上。
- **Custom直调**：Custom为同一公开Operation构造完整Q；合同允许时显式使用empty Payload/Finish。generated dispatcher调用既有`method(Q)`并返回当前`OperationOutcome<Result>`；没有AttackRun、successor、Host projector或产品terminal，且不以permission阻止可信Plugin调用。
- **App UID Host死亡**：若callback death时worker及stop handler仍可达，插件安全cleanup、报告结果并自退出；若worker不可达/已死亡或只有强杀路径，则不发送cleanup请求，记UNKNOWN/FAILED并等待实际death/OS absence。App重启后须在实际死亡/absence与slot释放前拒绝同slot新AttackRun。当前直接killProcess不证明安全cleanup，可能不安全且不能支持carrier，故实现/AVD门仍NOT_RUN。
- **Shizuku Host死亡**：worker/stop handler仍可达时须Stop、插件安全cleanup、返回结果并自退出；若不可达/已死亡，不发送cleanup请求，Host记录UNKNOWN/FAILED并等待实际death或可信OS absence。新Host须同时证明death/absence与slot释放才admit。当前service缺callback-death cleanup且in-memory quarantine不跨App死亡，必须保持exact blocker/NOT_RUN，不能假设`.daemon(false)`已证明。

其它反例：

- worker在root仍可能执行时失联；若Host先释放workspace或创建retry的后继Session，旧访问者可能继续使用已释放资源或与新attempt并行，设计失败。正确行为是进入Cleaning并阻止新work；可达stop handler安全cleanup并自退出，owner只观察；worker不可达时不发送stop/cleanup请求，记录UNKNOWN/FAILED并等待实际death/OS absence。只有cutoff确认且cleanup disposition sealed后才可Finished；cleanup不安全/未知仍阻止successor及product SUCCESS。
- cleanup在worker正常返回和Binder death两条回调同时到达；若两边都能调用cleanup，设计失败。Session owner必须让至多一个调用取得cleanup执行权，同时保留另一条事实。
- 应用重启后发现旧日志或partial result；若系统恢复旧Session或推断成功，违反明确非目标。它只能显示历史/未知记录并创建全新AttackRun。
- 前次Session有成功的required Payload片段，后继Session的required Payload未知；若projector跨attempt拼出SUCCESS，违反单cohort合同。只有后继Session自身完整满足root、Payload、Finish、cleanup与carrier cutoff，才可形成产品SUCCESS。
- Host重启后旧worker仍可能访问同一slot；若新Host接受另一个AttackRun而未证明worker死亡及slot隔离释放，两个distinct AttackRun可能触碰同一资源。Admission fence只封锁该slot并等待证明，不接管或恢复旧Session。

这些是设计推演，不是运行证据。Daybreak Blue已对本次顶层authority修订给出独立critic PASS，用户于2026-12-05回复“好，批准”；批准仅限顶层owner/lifecycle/retry/product-terminal/supersession边界，H6 exact mapping已于2026-12-05获用户明确批准；production source、cutover和设备门仍未获批准或验证。
