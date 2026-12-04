# 活跃计划最终目标全局 UML（**目标时间视点权威图**）

<a id="global-active-plan-target-view"></a>

> **时间视点**：当前有效活跃计划按依赖顺序完成后的合并目标。当前事实见[当前状态全局 UML](full-process-uml.md#global-current-view)。
>
> **导航**：本图是唯一的活跃计划目标全局 UML；现行开发入口见[开发环境与规划工具](development-environment.md#planning-tools)，当前工作树事实见[当前状态全局 UML](full-process-uml.md#global-current-view)。
>
> **状态边界（2026-12-04）**：本图投影[P-BACKEND-X-002/决策06](../../tools/engineering/openspec/changes/plugin-architecture/design.md#p-backend-x-002-decision-06)及已获用户认可的跨批修订。H6 replacement exact design 已起草，原 H6-CRITIC-01/02 已关闭；H6-CRITIC-03..06 修订待用户认可。用户已认可[Log4j2应用日志系统目标](../../tools/engineering/openspec/changes/logging-runtime/design.md#logging-library-migration-draft)并授权开始实施，最终完全删除LogHub；H6细化为 App 主进程、App UID `:flowhost` 与 Shizuku RunHost 三个独立 Log4j2 Context；两个 RunHost 的 transport appender 均经 IPC 重投 App LoggerContext；native callback/FD 桥接到 caller 传入 Logger。Host contextual loggerProvider 为每条事件注入 reserved plugin/module 与可选 run identity。插件 Logger 不跨进程，日志 sequence/terminal/dropped 只属于私有 logging transport，不进 RunTransport。此图仅表达目标，不宣称产品链或设备验证已通过。v2 不修改 format-2 manifest 或新增 module 字段。H1–H5进程内runtime已实现，但部分业务目标仅作迁移基线；`diagnostic-v1`仍是唯一production runtime；replacement source、Android `IRunHost`/PFD、App UID/Shizuku进程、AVD或真机均未通过。

**构建边界（目标，不是当前接线）**：`:androidApp` 唯一出产品 APK，依赖 KMP 库 `:shared`；`plugin-devel/` 只提供插件作者直接使用的入口。具体构件、源码集和测试隔离只在[目录归位目标树](../../tools/engineering/openspec/changes/repository-layout-consolidation/design.md#layout-target)维护；下图的产品职责与原批准边界不变。

## 1. 最终目标

```mermaid
flowchart LR
  ZIP[Plugin package / builtins] --> SET[Fixed PluginSet]
  SET --> OPS[Generated Operation surfaces]
  SET --> SRC[Typed source Providers: one factory/session]
  SET --> REPO[Configuration type repository]
  SET --> CON[Consumer root Operation + full Compose run UI]
  TOOL[UI-free Tool] --> OPS
  SRC --> TOOL
  SRC --> HOST[Host task entry, catalog, Run, modal container]
  CON --> HOST
  REPO --> HOST
  HOST --> STORE[Host physical config/artifact storage]
  HOST --> Q[One typed root request Q + generated ref collector]
  Q --> FREEZE[Frozen files, Payload/Finish, exact closure]
  FREEZE --> WORKER[Worker binder hydrates Q, then method(request)]
  WORKER --> NATIVE[Plugin Kotlin/JNA/native]
  WORKER --> TRANSPORT[RunTransport control + typed decision + snapshot ref notification]
  WORKER --> SNAPSHOT[Identity-bound immutable terminal snapshot]
  SNAPSHOT --> SNAPREAD[Host reads and verifies terminal snapshot]
  TRANSPORT --> SNAPREAD
```

目标不变量：Host拥有任务入口、catalog/source flow与modal容器；Consumer拥有完整Compose运行页，可通过Host组合Provider/Middleware UI，不自行枚举Provider。用户可选择的外部Provider由单个factory创建同一session，在Load Configuration显示其Compose UI并由Host触发produce；Host existing/import是直接入口；所有package source都提供交互UI，未来Host/KSP实际生成的内部入口才可省UI，package不自报来源类别。Provider对Document或受管Artifact输出负责；Tool无UI。SDK/Host-owned source point发现Provider；KSP从单个Q中带slot标记的ref字段生成含精确type/kind、required/optional和domain的source-slot descriptors，Host只匹配兼容source。Load Configuration按generated source-slot identity分别完成选择/产出，临时映射交Consumer assembler，组装后的唯一run输入root `Q`仍是ref/options权威，refs由KSP collector提取，Host不复制列表。Provider生产、提取、下载与发布在Run之前完成；source UI只得到Host持有的child Tool OperationExecutor，不能直接dispatch或启动Consumer root Operation；Run只组装、校验、冻结已完成refs和options，不调用Provider。worker在单参数调用前由生成binder预解码并注入Document。需要耐久结构化配置的type owner贡献repository，可显式选择SDK简单默认实现；Host以一次stage发布不可变bytes、common envelope、opaque repository metadata；preferred仍由独立的selection CAS维护，失败零发布。Provider Artifact经Host ArtifactManager流式ingest后才取得ref。43284当前build-time `.incbin` KO仍嵌在native，Host不冻结为外部ArtifactRef；仅未来单独批准外部KO选择迁移使用ArtifactRef/file ref，均不强制ByteArray/Document。UI插件代码在主进程，攻击/native在worker；UI session与已接受run的lease独立。`IRunHost.prepare`保留物理意义；H6细化见Host exact design §9，具名未知、独立审查、批准与真机判据仍保持原门。

### 应用日志目标结构

```mermaid
flowchart LR
  APPBOOT[App main process: App LoggerContext / product appenders] --> CENTER[App Log4j2 product chain]
  FLOW[App UID :flowhost: independent LoggerContext] --> FLOWAPP[Log4j2 transport appender]
  SHIZ[Shizuku RunHost: independent LoggerContext] --> SHIZAPP[Log4j2 transport appender]
  SDK[SDK returns native org.apache.logging.log4j.Logger from local Context]
  SDK --> CALLER[SDK caller holds native Logger]
  APP[Host UI / extractor / attack component loggers] --> CENTER
  CALLER -->|App process local Logger| CENTER
  CALLER -->|:flowhost local Logger| FLOWAPP
  CALLER -->|Shizuku local Logger| SHIZAPP
  FLOWAPP -->|Binder IPC| RECEIVER[App main receiver: reconstruct event and re-log]
  SHIZAPP -->|Shizuku Binder IPC| RECEIVER
  RECEIVER --> CENTER
  CENTER --> UI[UI view]
  CENTER --> APPFILE[Private app file: run and non-run]
  CENTER -->|same run-filtered events and encoding; independent async sink| RUNFILE[Private per-run file: stable completed share / diagnostic prefix]
  CENTER -->|same run-filtered events and encoding; independent async sink| MEDIA[Optional MediaStore]
  CENTER --> LOGCAT[Logcat]
  RUN[Typed execution session: admission / cancel / report] -. optional run identity .-> APP
  RUN -. optional run identity .-> FLOW
  RUN -. optional run identity .-> SHIZ
  NATIVE[SDK native tools: callback / FD bridge] --> CALLER[Caller-supplied local Logger]
```

App主进程、App UID `:flowhost` 与 Shizuku RunHost 各自启动 LoggerContext。两个 RunHost appenders 分别经 Binder/Shizuku IPC 送往 App main receiver，再重投 App LoggerContext；未ack事件留在无固定容量积压队列，断连重连后按streamId/sequence续传并去重。SDK `PluginContext.logger(name)` 仍返回本进程原生 Logger；Host contextual loggerProvider 在事件发出时注入保留的 `ghostlock.plugin.id`、`ghostlock.module.id`，RUN_SESSION 另注入 `ghostlock.run.id`、`ghostlock.run.generation`；无 run 的 UI event 不含后两字段。native SDK callback/FD helper只接收 caller Logger。日志 sequence/terminal/dropped只属于各私有logging transport，不进入 RunTransport。RunHost退出时先停新事件并排空已接受前缀；重连后恢复同一 App 产品链。当前图是目标，不表示生产接线或设备验收通过。

## 2. 43499输入到运行

```mermaid
sequenceDiagram
  actor User
  participant Host as Host task entry / Consumer page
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
    Host->>Provider: compose Content; user edits Provider input
    Host->>Provider: produce() on same session
    Provider->>Host: generated typed Tool client via Host child executor
    Host->>Tool: frozen input in child RUN_SESSION
    Tool-->>Provider: typed result
    Provider-->>Host: Complete Document or Partial/Failed/Cancelled
    alt Complete valid or warning confirmed
      Host->>Repo: Document + exact Provider origin; request target + READY
      Repo->>Repo: existing type-owner validation determines verification
      Repo->>Store: stage bytes; commit origin + validation result in envelope with record CAS
      Repo-->>Host: READY ref, VERIFIED only if exact-target proof; otherwise UNVERIFIED
    else Partial
      Host->>Repo: Document + same exact Provider origin; request target + DRAFT/UNVERIFIED
    else Failed or warning rejected
      Host-->>User: no publication; retry current session or close
    end
  end
  Host->>Host: associate each completed ref with its generated Q source-slot identity
  User->>Host: set CPU/tries and press Run
  Host->>Host: assembler builds Q from slot-keyed refs and options; collector validates refs
  Host->>Host: freeze Q, files, closure, Payload/Finish; take run lease
  Host->>Worker: frozen Q and resources via existing carrier
  Worker->>Worker: decode refs, hydrate Q, invoke method(request)
  Worker-->>Host: unique terminal or UNKNOWN after cleanup disposition
```

用户导入经过Host picker和type repository.import，Host提供UserImport且repository保留被接受的exact bytes；用户新建为UserCreated；二者默认UNVERIFIED。Provider result不含origin/verification，Host source coordinator以picker已选exact contribution identity生成per-call origin，并在同一request传入本次exact target和READY/DRAFT。type-owner既有验证只有明确证明不可变内容适用于该exact target才能写VERIFIED；Provider Complete、warning确认和攻击RunAttempt都不是证明，不能证明时READY仍是UNVERIFIED。Partial恒为DRAFT/UNVERIFIED，失败或拒绝不发布；repository context identity仍只是type owner。普通update保留原origin，bytes或target变化重置UNVERIFIED，display-name-only更新保留verification；无变化fork记UserFork(previous record id)并继承verification。更新revision冲突零发布、旧值不变。未来在线Provider经过同一source/result边界，并在Load Configuration阶段完成。43284当前`.incbin` KO仍是native内嵌资源；只有单独批准未来外部KO迁移时才以ArtifactRef接入，未被此图的43499配置分支约束。危险entry后无terminal只记录`ABRUPT_END_UNKNOWN`，不改变配置有效性。

## 3. 修订后的串行实施

```mermaid
flowchart LR
  BASE[H1-H5 implemented baseline]
  AUDIT[Cross-plan supersession audit]
  SDK[Replace SDK business contracts]
  STORE[Replace configuration semantics]
  LOG[Log4j2 app log center; remove LogHub]
  H6BOOT[Dual-process Log4j2 and SDK logger bridges]
  H6RUN[RunTransport, RunAttempt and Android v2 wire]
  CUT[Android Diagnose production cutover]
  REAL[43499 / 43284 / 98260 / Custom]
  BASE --> AUDIT --> SDK --> STORE --> H6BOOT --> H6RUN --> CUT --> REAL
  LOG --> H6BOOT
```

后继节点不因本图自动获批。H6 已由用户明确恢复；当前 H6-CRITIC-03..06 设计修订待用户认可。SDK和新H6都属于实质L级差异，必须完成作者自检、非作者design-critic和用户明确认可后才能修改production；真实攻击成功仍须目标真机。`H6BOOT`、`H6RUN`均无用户可达v2入口。`CUT`将App v2 bootstrap、format-2 builtin seed/runtime/UI与Android App UID/Shizuku IRunHost同批替换，并同批删除v1 catalog/UI/execution authority及`diagnostic-v1`，不得提供半套或双production authority。

## 4. 新H6边界

```mermaid
sequenceDiagram
  actor User
  participant Host as Host container and Consumer UI
  participant Freeze as Host run coordinator
  participant Binder as Existing IRunHost lifecycle carrier
  participant Worker as App UID or Shizuku RunHost
  participant Event as Oneway worker-to-Host event binder
  participant Control as Oneway Host-to-worker control binder
  participant Snapshot as Immutable worker terminal snapshot
  User->>Host: press unified Run
  Host->>Freeze: generated root Q and collected refs
  Freeze->>Freeze: validate/freeze files, Payload/Finish, exact closure
  Freeze->>Freeze: take independent generation/run lease
  Freeze->>Binder: prepare / start with metadata and read-only PFDs
  Binder->>Worker: materialized workspace and Q
  Worker->>Worker: hydrate typed Document; method(request)
  Worker-->>Event: phase/progress/decision/StartedRequest
  Event-->>Host: ordered event; callback never carries terminal facts
  Host-->>Control: StartedAck/Reject or DecisionResponse
  Control-->>Worker: enqueue on serial session executor
  Worker->>Worker: root, Payload/Finish, cleanup
  Worker->>Snapshot: write + flush + atomic commit
  Worker-->>Event: SnapshotAvailable(identity, snapshotRef)
  Event-->>Host: ref/revision notification only
  Host->>Binder: getTerminalSnapshot(identity, snapshotRef)
  Binder-->>Host: immutable snapshot bytes + digest
  Host->>Host: verify identity/digest; CAS RunAttempt terminal
  Binder-->>Freeze: close / destroy / death
  Freeze-->>Host: terminal or abrupt UNKNOWN disposition
```

worker-to-Host callback 只传 correlated control events 与 terminal snapshot ref；Host-to-worker control binder 传 StartedAck/Reject、DecisionResponse、Cancel。worker 先 durable commit identity-bound terminal snapshot，再发可重复的 ref notification；App 永远 pull/read snapshot、核验并提交 RunAttempt terminal，绝不信任 callback 携带的结果事实。日志 receiver 是独立 IPC；App、`:flowhost`、Shizuku 三个 process 各有 Log4j Context，两个 RunHost logger transport 到 App receiver。配置文件仍经PFD，日志不进RunTransport。SDK Logger API不变，由 Host contextual provider 在 emission 时写 reserved ThreadContext，异步 Appender 和 IPC codec保留 event context。该图是目标，不代表设计批准、实现或设备验收通过。
