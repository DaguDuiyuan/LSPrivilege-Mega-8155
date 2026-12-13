# 活跃计划最终目标全局 UML（目标时间视点权威图）

<a id="global-active-plan-target-view"></a>

> 时间视点：当前有效活跃计划按依赖顺序完成后的合并目标；当前事实见[当前状态全局 UML](full-process-uml.md#global-current-view)。
>
> 状态边界（2026-12-13）：SDK v2 replacement 目标已按用户确认收敛；实现、production cutover、真实43499/Extractor、Android App/Shizuku运行与设备证据仍为 NOT_RUN。Desktop Container、writer/post-processing、contract工件发布、D8-only-JAR、advanced KRPC/custom scripting均为远期项目，不在本图细化。

## 1. 包、安装、Registry 与 isolation domain

```mermaid
flowchart LR
  SRC[plugin sources<br/>Kotlin Java C C++] --> BUILD[Gradle package plugin + KSP]
  BUILD --> GROUP[glplugin.zip<br/>group directory]
  GROUP --> P1["plugins/&lt;plugin&gt;/plugin.conf"]
  P1 --> INSTALL[unified installer]
  APK[builtin package in APK assets] --> INSTALL
  IMPORT[external imported package] --> INSTALL
  INSTALL --> DIR[versioned install directories<br/>authority]
  DIR --> REG[rebuildable persistent Registry cache]
  REG --> DOMAIN[isolation domain<br/>global enabled AND domain enabled]
  DOMAIN --> OPB[caller + contract binding to one Operation implementation]
  DOMAIN --> EP1[caller + SINGLE EP to one contribution]
  DOMAIN --> EPN[MULTIPLE EP to effective contribution list]
```

每个插件有自己的 HOCON plugin.conf；组只组织分发，不成为插件内容权威。files[]以usage识别用途，sha256非空才校验。插件多版本可并存，选择实现由Host域绑定解决，不由调用者搜索磁盘。builtin与外置插件进入同一installer/runtime。

## 2. SDK surfaces 与 Attack 所有权

```mermaid
flowchart TB
  CT[generated contract classes] --> PROXY[typed Operation proxy]
  BIND[implementation binding<br/>static/object/companion/manual instance/factory] --> DISPATCH[generated dispatcher]
  PROXY --> DISPATCH[generated dispatcher<br/>ordinary in-process proxy call]
  DISPATCH --> IMPL[bound plugin implementation]

  EP[ExtensionPoint = ordinary interface] --> CONTRIB[uniform Contribution implementation]
  CONTRIB --> ATTACK[AttackDefinition]
  ATTACK --> SESSION[AttackSession<br/>preparation state + complete Q + final R callback]
  ATTACK --> PREPUI[optional plugin preparation UI<br/>or explicitly selected Host template]
  ATTACK --> RUNUI[optional runtime UI profiles<br/>graphical/terminal/custom]
  HOST[Host frame] --> SELECT[Attack selector]
  HOST --> BUTTON[one Host run button]
  HOST --> OVERLAY[runtime overlay]
  SELECT --> ATTACK
  PREPUI --> HOST
  RUNUI --> OVERLAY
  BUTTON -->|Host calls execute with bound Container| SESSION
  SESSION -->|core orchestrates| CORE[Attack core]
  CORE -->|Container.execute(OperationRef,Q)| CONTAINER[Host-bound Container<br/>App UID or Shizuku]
  CONTAINER -->|dispatch in worker| DISPATCH
```

Attack 可提供多个 UI profile，或明确选择 Host 最简日志终端模板；SDK 不强制每个插件实现专属 UI。普通 Operation proxy 直达已绑定 dispatcher，不经过 Container。只有 AttackSession 的攻击路径经过 Host 提供的 Container：Host → `AttackSession.execute(bound Container)` → core → `Container.execute(OperationRef,Q)`。Container 成功交付 OperationOutcome<R>，或报告独立 RunInfrastructureFailure；基础设施失败只释放 run 占用并通知 session/UI，不生成业务 outcome。Operation保留函数或类合同，普通与suspend签名原样代理；不设OperationClient、OperationExecutor或OperationCatalog。PluginContext提供插件身份、logger、文件/存储/资源、typed proxy与contribution访问，但不暴露Container。公共ServiceContainer、ProviderSlot、PluginStateComponent/PersistentStateStore、RunCleanupFact、semanticContentRoot和强制interaction lane均不属于目标。

## 3. 43499 + Extractor 的资源与攻击调用链

```mermaid
sequenceDiagram
  actor User
  participant Host as Host run page
  participant Core as 43499 AttackSession
  participant Selector as ResourceSelector<Profile>
  participant Provider as Extractor Provider UI
  participant Tool as typed Extractor proxy
  participant Library as ResourceLibrary
  participant Container as bound App/Shizuku Container
  participant Worker as attack worker
  participant Operation as 43499 root Operation

  Host->>Host: establish domain rooted at exact Attack contribution/install + Host domain ID
  Host->>Host: resolve/activate caller-specific Operation, EP and ResourceCodec bindings
  Host->>Core: create AttackSession and show selected UI
  User->>Selector: choose live extraction
  Selector->>Provider: embed provider-specific options
  Provider->>Tool: extract(request)
  Tool-->>Provider: ProfileDocument T
  Provider-->>Selector: publish T
  Selector->>Library: create/update T
  Library-->>Selector: committed ResourceRef<T>
  Selector->>Core: accept ref after commit
  User->>Host: click unified Run
  Host->>Core: getQ()
  alt invalid preparation
    Core-->>Host: AttackInputException
    Host-->>User: remain on preparation page
  else complete Q
    Core-->>Host: Q
    Host->>Core: execute(bound Container)
    Core->>Container: execute(root OperationRef, Q)
    Container->>Worker: materialize and dispatch
    alt OperationOutcome delivered
      Worker->>Operation: invoke(Q)
      Operation-->>Worker: OperationOutcome<R>
      Worker-->>Container: one final outcome
      Container-->>Core: OperationOutcome<R>
      Core-->>Host: onResult updates runtime UI
    else worker panic/death or transport interruption
      Container-->>Host: RunInfrastructureFailure
      Host->>Host: release run occupancy
      Host-->>Core: notify infrastructure failure observer
      Note over Core,Host: No R or OperationOutcome is synthesized
    end
  end
```

Provider只输出T。ResourceSelector按需嵌入，自动保存后才更新core；失败、取消或迟到结果不覆盖当前引用。ResourceLibrary托管group-scoped typed resource CRUD/index，ArtifactStore托管KO、boot image等stream/path/ref；PluginStorage提供plugin-scoped install/data/cache，PluginFiles读取manifest引用文件，示例 manifest 路径为 `plugins/<plugin>/plugin.conf`。Host scoped DataStore是便利入口，不禁止插件自行使用DataStore、Room或文件。

## 4. Container、日志与UI环境

```mermaid
flowchart LR
  UI[Compose Multiplatform plugin UI] --> ENV[Host standard Compose environment<br/>owners/theme/window/locale/resources]
  ENV --> FLUENT[recommended Fluent integration<br/>not mandatory]

  HOST[Host global execution domain] --> CONT[Container]
  CONT --> APP[App UID RunHost]
  CONT --> SHI[Shizuku RunHost]
  CONT -. future .-> DESK[Desktop TODO]

  JVM[plugin JVM logger] --> L4J[Log4j2]
  NATIVE[native callback or fd] --> L4J
  L4J --> RPC[worker RPC appender]
  RPC --> APPLOG[App Log4j2 context]
  APPLOG --> VIEW[filtered runtime UI/log terminal]
  APPLOG --> SINK[product sinks]
```

Host运行按钮是唯一普通攻击入口，但core插件拥有攻击编排并自行经Container调用一个或多个Operation。高级控制通信可后续用KRPC扩展，不是SDK v2首批强制合同。取消先请求插件合作式清理；cleanup或日志收尾失败只记录，不重写已经产生的攻击结果。插件为主动安装的可信代码；Host不额外禁止其JNA/JNI/System.load或内部优化。

## 5. 目标实施顺序

```mermaid
flowchart LR
  DOC[SDK/Host authority replacement] --> API[typed proxy + ordinary EP/Contribution]
  API --> PACK[HOCON package + unified installer/Registry/domain bindings]
  PACK --> RESOURCE[ResourceLibrary/ArtifactStore/Selector]
  RESOURCE --> ATTACK[AttackDefinition/Session + Host UI frame]
  ATTACK --> ANDROID[App/Shizuku Container integration]
  ANDROID --> SLICE[43499 + Extractor production vertical slice]
  SLICE --> DEVICE[applicable Android/AVD/device proof]
  DEVICE -. later .-> FUTURE[Desktop, contract publishing, D8, writer, advanced KRPC/custom]
```

本图只陈述最终目标，不把设计批准、已有旧实现或fixture测试冒充production实现。
