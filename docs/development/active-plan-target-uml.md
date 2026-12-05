# 活跃计划最终目标全局 UML（**目标时间视点权威图**）

<a id="global-active-plan-target-view"></a>

> **时间视点**：当前有效活跃计划按依赖顺序完成后的合并目标。当前事实见[当前状态全局 UML](full-process-uml.md#global-current-view)。
>
> **导航**：本图是唯一的活跃计划目标全局 UML；现行开发入口见[开发环境与规划工具](development-environment.md#planning-tools)，当前工作树事实见[当前状态全局 UML](full-process-uml.md#global-current-view)。
>
> **状态边界（2026-12-05）**：Daybreak Blue已对本次P-BACKEND-X-002/决策06 AttackRun/bounded Session顶层authority revision独立评审PASS，用户于2026-12-05回复“好，批准”。批准仅涵盖顶层owner/lifecycle/retry/product-terminal/supersession边界，不含最终Kotlin API、manifest、wire/RPC、timeout/retry数值、production cutover或实现/设备证据。本图投影[决策06](../../tools/engineering/openspec/changes/plugin-architecture/design.md#p-backend-x-002-decision-06)及当前AttackRun authority修订。普通Plugin贡献暂称AttackDefinition并引用普通Operation；Custom直调只得OperationOutcome。Host-owned AttackRun拥有Payload/Finish、retry/stop、cleanup和唯一产品terminal；RunHost承载`Starting → Running → Cleaning → Finished`的有界Session。Session Finished只封存该attempt/session的root/Payload/Finish/cleanup/carrier与资源事实，不发布AttackRun产品terminal；AttackRun仅在决定没有successor后恰好一次发布产品terminal。产品SUCCESS必须绑定同一Session/attempt内同源的root、required Payload、Finish、cleanup与carrier cutoff完整成功cohort；早期attempt事实不得填补后继缺口，retry success覆盖可重试业务失败时仍保留全历史，跨attempt组合须另批显式协议。未确认access cutoff或cleanup安全失败阻止successor和最终success。每个active attempt一worker/一Session/一root/一Session terminal，同一AttackRun至多一个active Session。carrier必须有仍存活owner使worker自然终结或权威terminate并观察死亡；Host失联时worker自终止或外部owner终止，不恢复/reconnect。未确认cutoff时Session保持Cleaning，资源、lease与slot隔离保留，禁止successor与释放。App UID、Shizuku、Desktop各自的owner/cutoff证明是exact mapping前置门；不足即后续exact blocker/`NOT_RUN`，不宣称已实现。Host重启将旧RunAttempt保守归因UNKNOWN，不接管Session、不做重启恢复；若旧worker可能仍活着，同一carrier/domain/resource slot须由外部owner/worker/可信OS absence证明worker死亡及旧slot隔离释放后才能接收distinct AttackRun，否则该slot blocked/`NOT_RUN`。这是安全admission fence，不是重启恢复/reconcile。cleanup至多一次且一定尝试；不做daemon、worker pool、并发root、任意UI RPC、自动重连或跨Session native。该差异已完成作者自检与Daybreak Blue独立critic PASS并获用户批准；批准不授权后继exact mapping或production实现。已实施的Host内部logging RPC仍按原合同和证据保留：插件SDK/ABI不依赖kRPC，Android App UID日志链已有AVD证据，Shizuku实际运行、Desktop Ktor child与真机保持NOT_RUN；logging不拥有AttackRun或产品结果。H1–H5进程内runtime是迁移基线，`diagnostic-v1`仍是唯一production runtime。当前源码事实见[当前状态图](full-process-uml.md#global-current-view)，本批未改该图。

**构建边界（目标，不是当前接线）**：`:androidApp` 唯一出产品 APK，依赖 KMP 库 `:shared`；`plugin-devel/` 只提供插件作者直接使用的入口。具体构件、源码集和测试隔离只在[目录归位目标树](../../tools/engineering/openspec/changes/repository-layout-consolidation/design.md#layout-target)维护；下图的产品职责与原批准边界不变。

## 1. 最终目标

```mermaid
flowchart LR
  ZIP[Plugin package / builtins] --> SET[Fixed PluginSet]
  SET --> OPS[Generated Operation surfaces]
  SET --> SRC[Typed source Providers: one factory/session]
  SET --> REPO[Configuration type repository]
  SET --> ATTACK[ordinary contribution: temporary AttackDefinition]
  TOOL[UI-free Tool] --> OPS
  SRC --> TOOL
  SRC --> HOST[Host task entry, catalog, AttackRun, Session controls]
  ATTACK --> HOST
  REPO --> HOST
  HOST --> STORE[Host physical config/artifact storage]
  ATTACK --> OPS
  HOST --> Q[One typed root Operation request Q + generated ref collector]
  Q --> FREEZE[Frozen files, Payload/Finish, exact closure]
  FREEZE --> RUN[Host-owned AttackRun]
  RUN -->|0..n sequential; max 1 active| SESSION[RunHost bounded Session<br/>Starting → Running → Cleaning → Finished]
  SESSION --> WORKER["Worker binder hydrates Q, then method(request)"]
  WORKER --> NATIVE[Plugin Kotlin/JNA/native]
  WORKER --> OUT[OperationOutcome + observable facts]
  SESSION --> HISTORY[Selected attempt and full history<br/>root / Payload / Finish / cleanup / carrier / safety facts]
  OUT --> HISTORY
  RUN --> FINALIZE[Decide no successor]
  FINALIZE --> PROJECT[Evaluate selected attempt and full history]
  HISTORY --> PROJECT
  PROJECT -->|projected SUCCESS| COHORT[Require complete same-Session success cohort]
  PROJECT -->|projected non-SUCCESS| CONSERVATIVE[Conservative failure / cancelled / unknown terminal]
  COHORT --> TERMINAL[Publish exactly one product terminal]
  CONSERVATIVE --> TERMINAL
  WORKER --> LOGCTX[Worker Log4j Context / appender]
  LOGCTX --> LOGRPC["Session RunHostLoggingRpc.connect(runId, generation, hostReplies)"]
  LOGRPC -->|LogRecord / BarrierRequest Flow| APPLOG[App Log4j reader]
  APPLOG -->|BarrierResult only| LOGRPC
  LOGRPC --> AIDL[Android actual: symmetric one-way AIDL endpoints<br/>tagged String or ByteArray]
  AIDL --> BINDER[Binder Shizuku or App UID<br/>single sender + unlimited receive channel]
  LOGRPC --> KTOR[Desktop actual: official Ktor WebSocket transport]
  KTOR --> KTOROPEN[Child Ktor server on 127.0.0.1 random port<br/>Host client / one-time handshake token / one connection]
  APPBOOT -->|HostedFileRef only| FILEACT[Platform file actual: PFD or local worker file]
```

目标不变量：Host拥有任务入口、catalog/source flow、AttackRun admission、Session状态/停止控制和产品terminal；Plugin UI只提供领域输入、参数与展示贡献，不独占完整运行页或取得任意worker RPC。用户可选择的外部Provider由单个factory创建同一session，在Host输入流程显示Compose UI并由Host触发produce；Host existing/import是直接入口；package source不自报免UI类别。Provider对Document或受管Artifact输出负责；Tool无UI。KSP从单个Operation request Q生成source-slot descriptors与ref collector，Host不复制运行ref列表。Provider生产、提取、下载与发布在AttackRun admission前完成；source UI只得到Host持有的child Tool OperationExecutor，不能启动攻击root。需要耐久结构化配置的type owner贡献唯一repository，Host只提供文件/catalog事务。AttackRun冻结Q、files/digests、closure、locale/domain与Host Payload/Finish；普通Operation直调不读取这些Host输入。UI session与已接受AttackRun的Session lease独立。所有正常/失败/取消/超时/worker崩溃/失联出口均转入Cleaning；停止资源访问后cleanup至多发起一次且一定尝试。无successor后，product projector先评估所选attempt与完整history中的成功、缺失、失败和安全事实；只有投影为SUCCESS时才要求同一Session/attempt内root、required Payload、Finish、cleanup与carrier cutoff构成完整成功cohort，不能用前次attempt事实填补；投影为failure/cancelled/unknown等非成功terminal时按完整history保守发布，不要求成功cohort。跨attempt拼接须另批协议。所有分支都只发布一次AttackRun product terminal。Host重启对旧attempt记UNKNOWN但不恢复；只要worker死亡与slot隔离释放未获证明，禁止在相同carrier/domain/resource slot admission distinct AttackRun。日志RPC保持独立，不要求run control采用同一调用形状。

### 应用日志目标结构

```mermaid
flowchart LR
  APPBOOT[App main process: App LoggerContext / product appenders] --> CENTER[App Log4j2 product chain]
  RUNHOST[App UID, Shizuku, or Desktop child worker] --> RUNCTX[Local LoggerContext]
  RUNCTX --> RUNAPP[Host-owned worker appender / unlimited Flow queue]
  SDK[PluginContext returns native org.apache.logging.log4j.Logger]
  SDK --> CALLER[Caller holds local native Logger]
  APP[Host UI / extractor / attack component loggers] --> CENTER
  CALLER -->|App process local Logger| CENTER
  CALLER -->|RunHost local Logger| RUNAPP
  RUNAPP -->|RunHostLoggingRpc LogRecord / BarrierRequest Flow| RECEIVER[App logging RPC reader]
  RECEIVER -->|quick LogRecord handoff / ordered local barrier| CENTER
  RECEIVER -->|BarrierResult after all App sinks ack/fail| RUNAPP
  CENTER --> UI[UI view]
  CENTER --> APPFILE[Private app file: run and non-run]
  CENTER -->|same run-filtered events and encoding, independent async sink| RUNFILE[Private per-run file: stable completed share / diagnostic prefix]
  CENTER -->|same run-filtered events and encoding, independent async sink| MEDIA[Optional MediaStore]
  CENTER --> LOGCAT[Logcat]
  SESSION[Bounded RunHost Session owner] -. current logging association .-> APP
```

App主进程与每个worker各自在本地LoggerContext取得原生Logger。Session owner在允许归属producer发出日志前建立独立logging call，并在Cleaning中停止producer、完成适用barrier后关闭；当前实现用`runId + generation`关联日志，但这不预定新AttackRun/Session的最终identity字段。worker Log4j appender发送`LogRecord`与`BarrierRequest`；App reader快速交付日志到本地Log4j2，遇barrier则按序插入App-local barrier并继续接收后续日志。所有参与sink各自ack/fail后回`BarrierResult`；private file须force/fsync后ack。Android actual以对称oneway AIDL搬运KRPC `StringMessage`或`BinaryMessage`，保留single sender、无固定容量receive、8 KiB record与IBinder建议大小合同。Desktop child的Ktor server/Host client、loopback随机端口、一次性token和pre-upgrade认证仍是目标，实际NOT_RUN。日志不拥有AttackRun、cleanup或terminal，也不要求run control采用`execute` Flow；文件服务按平台actual独立。当前图是目标，不代表攻击carrier或设备通过。

## 2. 43499输入到运行

```mermaid
sequenceDiagram
  actor User
  participant Host as Host task entry / AttackRun owner
  participant Provider as Extractor Provider UI
  participant Tool as Generic Extractor Tool
  participant Repo as 43499 type repository
  participant Store as Host storage
  participant Worker as RunHost worker
  User->>Host: select 43499 and Load Configuration
  Host->>Repo: AUTO exact target / PINNED exact ref
  alt existing READY record
    Repo-->>Host: ConfigurationRef
  else no AUTO candidate
    Host->>Provider: open exact source session(slot, target)
    Provider-->>Host: interactive session with Content + produce
    Host->>Provider: compose Content and user edits Provider input
    Host->>Provider: produce() on same session
    Provider->>Host: generated typed Tool client via Host child executor
    Host->>Tool: frozen input in child RUN_SESSION
    Tool-->>Provider: typed result
    Provider-->>Host: Complete Document or Partial/Failed/Cancelled
    alt Complete valid or warning confirmed
      Host->>Repo: Document + exact Provider origin and request target + READY
      Repo->>Repo: existing type-owner validation determines verification
      Repo->>Store: stage bytes and commit origin + validation result in envelope with record CAS
      Repo-->>Host: READY ref, VERIFIED only if exact-target proof, otherwise UNVERIFIED
    else Partial
      Host->>Repo: Document + same exact Provider origin and request target + DRAFT/UNVERIFIED
    else Failed or warning rejected
      Host-->>User: no publication, retry current session or close
    end
  end
  Host->>Host: associate each completed ref with its generated Q source-slot identity
  User->>Host: set CPU/tries and press Run
  Host->>Host: AttackDefinition-associated input builds Q and collector validates refs
  Host->>Host: create AttackRun and freeze Q, files, closure, Payload/Finish
  Host->>Worker: create bounded Session and deliver frozen Q/resources
  Worker->>Worker: decode refs, hydrate Q, invoke method(request)
  Worker-->>Host: OperationOutcome and observable facts
  Host->>Host: enter Cleaning, stop new work, attempt cleanup once
  Host->>Carrier: confirm worker access cutoff or retain Session in Cleaning
  Host->>Host: seal this Session's attempt/resource facts as Finished
  Host->>Host: decide retry, stop, or finalization for AttackRun
  alt successor Session will be created
    Host->>Host: retain this attempt history, create successor only after Finished
  else no successor Session
    Host->>Host: evaluate selected attempt and full history including missing, failed, and safety facts
    alt projected terminal is SUCCESS
      Host->>Host: require complete same-Session root/Payload/Finish/cleanup/cutoff cohort
    else projected terminal is non-SUCCESS
      Host->>Host: select conservative failure/cancelled/unknown terminal from facts
    end
    Host->>Host: publish exactly one AttackRun product terminal
  end
```

用户导入经过Host picker和type repository.import，Host提供UserImport且repository保留被接受的exact bytes；用户新建为UserCreated；二者默认UNVERIFIED。Provider result不含origin/verification，Host source coordinator以picker已选exact contribution identity生成per-call origin，并在同一request传入本次exact target和READY/DRAFT。type-owner既有验证只有明确证明不可变内容适用于该exact target才能写VERIFIED；Provider Complete、warning确认和普通Operation outcome都不是证明，不能证明时READY仍是UNVERIFIED。Partial恒为DRAFT/UNVERIFIED，失败或拒绝不发布；repository context identity仍只是type owner。普通update保留原origin，bytes或target变化重置UNVERIFIED，display-name-only更新保留verification；无变化fork记UserFork(previous record id)并继承verification。更新revision冲突零发布、旧值不变。未来在线Provider经过同一source/result边界，并在AttackRun admission前完成。43284当前`.incbin` KO仍是native内嵌资源；只有单独批准未来外部KO迁移时才以ArtifactRef接入。攻击失联只进入Host保守终态/历史事实，不改变配置有效性，也不恢复旧Session。

## 3. 修订后的串行实施

```mermaid
flowchart LR
  BASE[H1-H5 implemented baseline]
  AUDIT[Cross-plan supersession audit]
  SDK[Replace SDK business contracts]
  STORE[Replace configuration semantics]
  LOG[Log4j2 app log center; remove LogHub]
  H6BOOT[Dual-process Log4j2 and SDK logger bridges]
  H6RUN[AttackRun + bounded Session exact mapping and carriers]
  CUT[Android Diagnose production cutover]
  REAL[43499 / 43284 / 98260 / Custom]
  BASE --> AUDIT --> SDK --> STORE --> H6BOOT --> H6RUN --> CUT --> REAL
  LOG --> H6BOOT
```

后继节点不因本图自动获批。2026-12-05 AttackRun/Session顶层authority已完成作者自检、Daybreak Blue独立critic PASS及用户批准；该批准仅限顶层owner/lifecycle/retry/product-terminal/supersession边界，不授权exact mapping、最终接口或production实现。`H6RUN`仍须单独完成bounded Session exact mapping及其批准门，真实攻击成功仍须目标真机。`H6BOOT`中的已实施logging RPC事实保留。`CUT`将App v2 bootstrap、format-2 builtin seed/runtime/UI与Android App UID/Shizuku carrier同批替换，并同批删除v1 catalog/UI/execution authority及`diagnostic-v1`，不得提供半套或双production authority。

## 4. AttackRun与bounded RunHost Session目标边界

```mermaid
sequenceDiagram
  actor User
  participant Host as Host AttackRun owner and UI shell
  participant Session as Bounded RunHost Session owner
  participant Carrier as Android/Desktop carrier
  participant Worker as Android or Desktop child worker
  participant LogRpc as Session RunHostLoggingRpc
  User->>Host: press unified Run
  Host->>Host: resolve AttackDefinition and validate root Q
  Host->>Host: create AttackRun and freeze files, Payload/Finish, exact closure
  Host->>Session: create Starting owner and resource ledger
  alt Android worker
    Session->>Carrier: IRunHost bootstrap + platform file hosting
  else Desktop child worker
    Session->>Worker: spawn child with single-use token in environment
    Worker->>Worker: bind 127.0.0.1 random Ktor RPC server before plugin load/logging
    Worker-->>Session: fixed-prefix bootstrap port before plugin load/logging
    Session->>Carrier: Host client authenticates before WebSocket upgrade
  end
  Session->>LogRpc: establish association before attributed producers
  Session->>Carrier: start root with frozen Q/logical refs
  Carrier->>Worker: hydrate request and invoke ordinary Operation
  Session->>Session: Starting to Running
  Worker->>LogRpc: WorkerLogItem LogRecord/BarrierRequest Flow
  LogRpc-->>Host: quick LogRecord and ordered BarrierRequest
  Host->>LogRpc: BarrierResult after all sink ack/fail
  Worker-->>Session: OperationOutcome / failure / cancel / loss facts
  Session->>Session: enter Cleaning and reject new dangerous work
  Session->>Carrier: live owner allows natural exit or terminates and observes death
  alt access cutoff is unconfirmed
    Session->>Session: remain Cleaning, retain leases/resources/slot, forbid successor
  else access cutoff is confirmed
  Session->>Session: attempt cleanup gate at most once and record unreachable work
  Session->>LogRpc: stop producers, settle applicable barrier, close logging
  Session->>Session: seal attempt/resource facts and Finished, retain prior attempt history
  Session-->>Host: root + Payload + Finish + cleanup + carrier facts
  Host->>Host: choose successor or finalize AttackRun
  alt successor
    Host->>Session: create next bounded Session after previous Finished
  else no successor
    Host->>Host: project and publish exactly one product terminal
  end
  end
```

Run control的最终RPC形状不在本图冻结。每个平台都须先证明仍存活owner能等待worker自然终结，或权威terminate并观察死亡；Host失联时worker须自终止或由外部owner终止。未确认access cutoff时Session保持Cleaning并保留资源、file/PluginSet lease和slot隔离，不能Finished、释放或创建successor。App UID、Shizuku、Desktop的具体owner/cutoff证据均属后继exact mapping门；能力不足即为exact blocker/NOT_RUN，不能标成当前实现。Host重启把旧RunAttempt保守归因为UNKNOWN，不接管旧Session、不恢复/重连。产品SUCCESS必须基于一个被选中的完整同Session/attempt cohort：root、required Payload、Finish、cleanup与carrier cutoff均同源；较早attempt事实不能填补后继缺口，retry success覆盖可重试业务失败仍保留全部history，跨attempt组合须另批显式协议。AttackRun只在决定不再创建successor后发布唯一产品terminal。Host重启后若同一carrier/domain/resource slot仍可能存在旧worker且cutoff未确认，新Host不得admit distinct AttackRun；只有worker自终止、外部owner终止并观察死亡，或可信OS absence proof确认worker死亡且slot隔离已释放，才解除fence。无法证明则carrier/slot blocked/NOT_RUN；这只是安全admission fence，不是重启恢复/reconcile。每个active attempt一worker/一Session/一root/一Session terminal，同一AttackRun同时至多一个active Session。cleanup至多一次且一定尝试。平台文件托管独立并只提供opaque Host逻辑引用。`RunHostLoggingRpc`是已实现的独立Host日志合同：Session owner在归属producer前建立，在Cleaning中停止producer、完成适用barrier后关闭；日志失败不改写产品terminal。Desktop Ktor bootstrap/auth目标及其NOT_RUN状态保持。当前图不代表攻击carrier实现或设备通过。

### 4.1 Host restart safety admission fence

```mermaid
sequenceDiagram
  actor NewHost as Restarted Host
  participant History as Attempt history
  participant Admission as Slot admission
  participant Owner as Worker or still-living external owner / OS
  NewHost->>History: observe old RunAttempt
  History-->>NewHost: classify old attempt as UNKNOWN with no Session owner
  NewHost->>Admission: request distinct AttackRun for same carrier/domain/resource slot
  Admission->>Owner: establish old-worker death and old-slot isolation release
  alt worker death is proven by self-termination, observed external termination, or trusted OS absence AND slot isolation release is confirmed
    Owner-->>Admission: death and isolation-release proof
    Admission-->>NewHost: admit distinct AttackRun with old Session unrecovered
  else death or isolation release is unproven
    Admission-->>NewHost: block this carrier/slot as NOT_RUN
  end
```

该fence只阻止新的AttackRun与可能仍活动的旧worker共享同一carrier/domain/resource slot；它不读取旧worker结果、不恢复或接管旧Session、不重连/replay/reconcile，也不把UNKNOWN改写为已完成。其它slot只有在资源隔离已证明时才可独立评估admission。
