# 活跃计划最终目标全局 UML（**目标时间视点权威图**）

<a id="global-active-plan-target-view"></a>

> **时间视点**：当前有效活跃计划按依赖顺序完成后的合并目标。当前事实见[当前状态全局 UML](full-process-uml.md#global-current-view)。
>
> **导航**：本图是唯一的活跃计划目标全局 UML；现行开发入口见[开发环境与规划工具](development-environment.md#planning-tools)，当前工作树事实见[当前状态全局 UML](full-process-uml.md#global-current-view)。
>
> **状态边界（2026-12-05）**：Daybreak Blue已对P-BACKEND-X-002/决策06 AttackRun/bounded Session顶层authority revision独立评审PASS，用户已批准；该批准不覆盖本次exact mapping、production source或设备证据。本图现投影的SDK/H6 exact mapping已完成非作者critic，用户于2026-12-05明确回复“认可 P-BACKEND-X-002/H6 exact mapping”并批准：普通Plugin贡献`AttackDefinition`并引用普通Operation；Q是一次execution的完整唯一业务输入，插件参数、Configuration/Artifact refs、Payload与Finish均在Q内，由同一generated binder一次encode/collect/freeze。Custom提供同一完整Q并只得OperationOutcome，不创建AttackRun。Operation内部编排core、内层step/race retry、Running期Continue/Stop、Payload、Finish与domain cleanup；外层overall rerun仅在前一Session Finished后创建successor并复用冻结Q。旧AttackRun terminal、Q变化、新boot auto attack或新调度均创建新AttackRun。Host-owned AttackRun拥有Session安全收束、attempt history与唯一产品terminal；产品SUCCESS仍要求同attempt完整cohort。App UID当前直接kill不证明安全cleanup，Shizuku缺Host-death cleanup/absence proof，Desktop只留TODO；攻击carrier、Shizuku/Desktop、AVD/真机均`NOT_RUN`。本exact mapping已完成作者自检和非作者critic；H6-EXACT-CRITIC-01/02均CLOSED，新增阻断0。DecisionRequest插件侧入口与Cancel bridge仍是实施前置阻断/NOT_RUN；用户批准不覆盖production source、Android/Shizuku/Desktop carrier、AVD、真机或设备cleanup行为。已实施`RunHostLoggingRpc`独立保留；当前事实图不因本批纯设计改变。

**构建边界（目标，不是当前接线）**：`:androidApp` 唯一出产品 APK，依赖 KMP 库 `:shared`；`plugin-devel/` 只提供插件作者直接使用的入口。具体构件、源码集和测试隔离只在[目录归位目标树](../../tools/engineering/openspec/changes/repository-layout-consolidation/design.md#layout-target)维护；下图的产品职责与原批准边界不变。

## 1. 最终目标

```mermaid
flowchart LR
  ZIP[Plugin package / builtins] --> SET[Fixed PluginSet]
  SET --> OPS[Generated Operation surfaces]
  SET --> SRC[Typed source Providers: one factory/session]
  SET --> REPO[Configuration type repository]
  SET --> ATTACK[ordinary contribution: AttackDefinition]
  TOOL[UI-free Tool] --> OPS
  SRC --> TOOL
  SRC --> HOST[Host task entry, catalog, AttackRun, Session controls]
  ATTACK --> HOST
  REPO --> HOST
  HOST --> STORE[Host physical config/artifact storage]
  ATTACK --> OPS
  HOST --> Q[One complete typed Q<br/>options + refs + Payload + Finish]
  Q --> FREEZE[One generated collector<br/>frozen files + exact closure]
  FREEZE --> RUN[Host-owned AttackRun]
  RUN -->|0..n sequential; max 1 active| SESSION[RunHost bounded Session<br/>Starting → Running → Cleaning → Finished]
  SESSION --> WORKER["execute(request, hostCommands): Flow<WorkerEvent><br/>binder hydrates Q, then method(Q)"]
  WORKER --> NATIVE[Plugin Kotlin/JNA/native]
  WORKER --> OUT[existing OperationOutcome / product facts]
  SESSION --> HISTORY[Selected attempt and full history<br/>root / Payload / Finish / decision / cleanup / carrier facts]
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

目标不变量：Host拥有任务入口、catalog/source flow、Q组装/冻结、AttackRun admission、Session状态/停止控制和产品terminal；Plugin UI只提供领域输入、参数与展示贡献。Provider在Run前发布Document/Artifact，文件型Payload/Finish也先进入ArtifactManager；KSP从完整Q生成唯一source-slot descriptors与ref collector，Host不复制运行ref列表。Operation内部编排core、Payload、Finish、domain cleanup和内层decision；application-scoped coordinator拥有decision状态，RunPage只投影。内层retry不创建attempt；外层successor只在Finished后创建并复用Q。所有出口经Cleaning；无successor后projector只用同一attempt完整cohort发布唯一terminal。Host重启不恢复旧Session，cutoff/slot release未证明时禁止同slot新AttackRun。logging RPC独立，不充当decision或产品facts。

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
  User->>Host: set CPU/tries, Payload/Finish and press Run
  Host->>Store: ingest Payload/Finish file URIs as managed ArtifactRefs
  Host->>Host: assembler builds one complete Q and generated collector validates every ref
  Host->>Host: create AttackRun and freeze Q, files and closure
  Host->>Worker: execute(request, hostCommands): Flow<WorkerEvent> with frozen Q/resources
  Worker->>Worker: decode refs, hydrate Q, invoke same method(Q)
  opt inner step/race decision while Running
    Worker-->>Host: WorkerEvent.DecisionRequest
    Host-->>Worker: HostCommand.DecisionResponse on the same Session call
    Note over Worker,Host: Target flow only, current H5 method(Q) has no reachable plugin-side decision request entry, exact mapping blocker, NOT_RUN
  end
  alt Session Transport remains connected
    Host->>Host: enter Cleaning and reject new dangerous work
    opt normal Cancel while Transport remains connected
      Host->>Worker: HostCommand.Cancel on the same Session call, keep call open
      Worker->>Worker: existing RUN_SESSION stop hook reaches plugin safe point
    end
    Worker->>Worker: at-most-once domain cleanup, record result and self-exit
    Worker-->>Host: existing OperationOutcome and sealed cleanup disposition
    Host->>Host: record plugin cleanup result and close Host-side producers/resources
    Host->>Carrier: observe worker safe self-exit
  else Host loss reaches worker-local stop handler
    Host->>Host: enter Cleaning and reject new dangerous work
    Worker->>Worker: observe Host callback death, plugin safe cleanup, record result and self-exit
    Host->>Carrier: observe actual worker death only
    Host->>Host: seal cleanup UNKNOWN if its disposition was not directly observed
  else worker/stop handler unreachable, crashed or dead
    Host->>Host: enter Cleaning, reject new dangerous work, mark cleanup UNKNOWN/FAILED/UNREACHABLE
    Host->>Host: send no stop or cleanup request to the unavailable worker
    Host->>Host: stop reachable logging, close only Host-side resources and retain worker-accessible resources
    Host->>Carrier: observe actual death or trusted OS absence, never terminate to release fence
  end
  alt access cutoff is unconfirmed
    Host->>Host: remain Cleaning, retain leases/resources/slot and forbid successor
  else cutoff confirmed and cleanup disposition sealed
    Host->>Host: seal this Session's attempt/resource facts as Finished
    Host->>Host: decide retry, stop, or finalization for AttackRun
    alt successor Session will be created and cleanup safety permits it
      Host->>Host: retain history, create successor with same frozen Q only after Finished
    else no successor Session
      Host->>Host: evaluate selected attempt and full history including missing, failed, and safety facts
      alt projected terminal is SUCCESS
        Host->>Host: require complete same-Session root/Payload/Finish/cleanup/cutoff cohort
      else projected terminal is non-SUCCESS
        Host->>Host: select conservative failure/cancelled/unknown terminal from facts
      end
      Host->>Host: publish exactly one AttackRun product terminal
    end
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

后继节点不因本图自动获批。2026-12-05 AttackRun/Session顶层authority已完成作者自检、Daybreak Blue独立critic PASS及用户批准；该批准仅限顶层owner/lifecycle/retry/product-terminal/supersession边界，不授权exact mapping、最终接口或production实现。`H6RUN`的bounded Session exact mapping已获用户批准；其实现前置阻断及carrier证明仍须关闭，真实攻击成功仍须目标真机。`H6BOOT`中的已实施logging RPC事实保留。`CUT`将App v2 bootstrap、format-2 builtin seed/runtime/UI与Android App UID/Shizuku carrier同批替换，并同批删除v1 catalog/UI/execution authority及`diagnostic-v1`，不得提供半套或双production authority。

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
  Host->>Host: resolve AttackDefinition and assemble complete Q including Payload and Finish
  Host->>Host: generated binder collects refs then freezes Q files and exact closure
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
  Carrier->>Worker: hydrate Q and invoke same ordinary Operation
  Session->>Session: Starting to Running
  Worker->>LogRpc: WorkerLogItem LogRecord/BarrierRequest Flow
  LogRpc-->>Host: quick LogRecord and ordered BarrierRequest
  Host->>LogRpc: BarrierResult after all sink ack/fail
  opt inner decision while Session stays Running
    Worker-->>Session: WorkerEvent.DecisionRequest
    Session-->>Worker: HostCommand.DecisionResponse on the same execute call
    Note over Worker,Session: Target flow only, current H5 method(Q) has no reachable plugin-side decision request entry, exact mapping blocker, NOT_RUN
  end
  alt Session Transport remains connected
    Session->>Session: enter Cleaning and reject new dangerous work
    opt normal Cancel
      Session->>Worker: HostCommand.Cancel on the existing Session call
    end
    Worker->>Worker: plugin safe point, at-most-once cleanup, record result and self-exit
    Worker-->>Session: existing OperationOutcome and cleanup disposition
    Session->>LogRpc: stop producers and settle applicable barrier
    Session->>Carrier: observe actual worker self-exit
  else Host loss reaches worker-local stop handler
    Session->>Session: enter Cleaning and reject new dangerous work
    Worker->>Worker: observe callback death, plugin safe cleanup, record result and self-exit
    Session->>Carrier: observe actual worker death only
    Session->>Session: seal cleanup UNKNOWN if its disposition was not directly observed
  else Transport lost, worker crashed, dead or unreachable
    Session->>Session: enter Cleaning, reject new dangerous work and seal cleanup UNKNOWN/FAILED/UNREACHABLE
    Session->>Session: send no stop/cleanup request to the unavailable worker
    Session->>LogRpc: stop reachable producers and settle Host-side barrier
    Session->>Session: close only Host-side resources, retain worker-accessible resources
    Session->>Carrier: observe actual death or trusted OS absence, never terminate worker
  end
  alt access cutoff is unconfirmed
    Session->>Session: remain Cleaning and retain leases resources and slot while forbidding successor
  else access cutoff is confirmed
    Session->>LogRpc: close logging
    Session->>Session: seal cleanup disposition and release safe Host resources/leases
    Session->>Session: seal attempt/resource facts as Finished, retaining prior history
    Session-->>Host: root + Payload + Finish + cleanup disposition + carrier cutoff
    alt cleanup disposition permits a safe successor
      Host->>Host: choose successor or finalize AttackRun
      opt successor
        Host->>Session: create next bounded Session with same frozen Q after Finished
      end
    else cleanup failed or remains unknown/unreachable
      Host->>Host: forbid successor and project only conservative non-SUCCESS terminal
    end
    opt no successor
      Host->>Host: project and publish exactly one product terminal
    end
  end
```

正常Cancel沿现有每Session Transport发送HostCommand.Cancel，保持同一调用以接收插件返回的Operation结果；插件通过既有RUN_SESSION `RunSessionStopHandler.requestStop()`入口，在自身安全点停止危险步骤、执行native/domain cleanup一次后返回。该at-most-once插件清理结果由Session记录；Host只收束Host-side资源、logging producer/barrier与cutoff，不再次调用domain cleanup。Host不得把取消Transport调用或直接kill当作正常Cancel/cleanup成功。异常失联或worker已崩溃/死亡时cleanup记UNKNOWN/FAILED；安全终结优先要求worker/plugin stop handler完成清理后自退出，外部owner只观察并确认实际退出/死亡。强杀若被明确触发，属于独立、非正常、非成功且可能不安全的处置，不证明cleanup安全，也不足以证明carrier受支持。cutoff/absence proof前Session保留Cleaning、资源与slot，禁止Finished/释放/successor。只有实际death/可信OS absence及slot isolation release都确认，restart admission fence才解除。Session Finished要求cutoff confirmed且cleanup disposition sealed；sealed的FAILED/UNKNOWN/UNREACHABLE虽可封存该attempt，仍阻止successor与product SUCCESS。当前真实H5接入点是`OperationRegistry.invoke(OperationCall)`→generated dispatcher→单参数`method(Q)`及RUN_SESSION stop handler；当前KRPC实际只有logging call，HostCommand.Cancel尚未桥接到H5运行期，这仍是exact mapping blocker而不是已实现能力。当前H5 `method(Q)`/插件没有可触达的DecisionRequest发起入口；DecisionRequest/Response虽保留为既有每Session Transport目标语义，此入口是独立exact blocker/NOT_RUN，不新增插件接口、Operation参数或Transport。其余carrier要求不变：App UID直接kill不证明安全cleanup，Shizuku缺callback-death cleanup与跨App absence proof，Desktop只留TODO，均不得冒充已实现。产品SUCCESS必须基于同attempt的root、required Payload、Finish、decision、cleanup与cutoff完整cohort。successor复用AttackRun冻结Q；terminal后、Q变化、新boot或新调度创建新AttackRun。Host重启不恢复旧Session，旧worker/slot未证明释放则fence。`RunHostLoggingRpc`独立建立/关闭，日志失败不改写typed facts或产品terminal。当前图不代表攻击carrier实现或设备通过。

### 4.1 Host restart safety admission fence

```mermaid
sequenceDiagram
  actor NewHost as Restarted Host
  participant History as Attempt history
  participant Admission as Slot admission
  participant Owner as Worker / death observer / OS
  NewHost->>History: observe old RunAttempt
  History-->>NewHost: classify old attempt as UNKNOWN with no Session owner
  NewHost->>Admission: request distinct AttackRun for same carrier/domain/resource slot
  Admission->>Owner: establish old-worker death and old-slot isolation release
  alt actual worker death is observed, or trusted OS absence proves death AND slot isolation release is confirmed
    Owner-->>Admission: actual-death/absence and isolation-release proof
    Admission-->>NewHost: admit distinct AttackRun with old Session unrecovered
  else death or isolation release is unproven
    Admission-->>NewHost: block this carrier/slot as NOT_RUN
  end
```

该fence只阻止新的AttackRun与可能仍活动的旧worker共享同一carrier/domain/resource slot；它不读取旧worker结果、不恢复或接管旧Session、不重连/replay/reconcile，也不把UNKNOWN改写为已完成。其它slot只有在资源隔离已证明时才可独立评估admission。
