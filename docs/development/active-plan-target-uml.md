# 活跃计划最终目标全局 UML（目标时间视点权威图）

<a id="global-active-plan-target-view"></a>

> 时间视点：当前有效活跃计划按依赖顺序完成后的合并目标；当前事实见[当前状态全局 UML](full-process-uml.md#global-current-view)。
>
> 状态边界（2026-12-13）：SDK v2 replacement 与真正 bundled Diagnose v2 纵切目标已按用户要求收敛；实现、production cutover、Android App/Shizuku运行与设备证据仍为 NOT_RUN。真实43499/Extractor、Desktop Container、optional native Diagnose probe、writer/post-processing、contract工件发布、D8-only-JAR、advanced KRPC/custom scripting均为后继项目，不在本图细化。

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

Attack 可提供多个 UI profile，或明确选择 Host 最简日志终端模板；SDK 不强制每个插件实现专属 UI。普通 Operation proxy 直达已绑定 dispatcher，不经过 Container。只有 AttackSession 的攻击路径经过 Host 提供的 Container：Host只调用一次`AttackSession.execute(bound Container)`，core再调用`Container.execute(OperationRef,Q)`。Container成功交付OperationOutcome<R>，或抛RunInfrastructureFailure；session透传，Host在execute边界捕获、释放run占用并由当前AttackUiScope显示。`onResult`只接收真实OperationOutcome。Operation保留函数或类合同，普通与suspend签名原样代理；不设OperationClient、OperationExecutor或OperationCatalog。PluginContext提供插件身份、logger、文件/存储/资源、typed proxy与contribution访问，但不暴露Container。公共ServiceContainer、ProviderSlot、PluginStateComponent/PersistentStateStore、RunCleanupFact、semanticContentRoot和强制interaction lane均不属于目标。

## 3. Bundled Diagnose v2 产品纵向调用链

```mermaid
sequenceDiagram
  actor User
  participant Host as Host run page
  participant Core as Diagnose AttackSession
  participant Selector as ResourceSelector<DiagnosePlan>
  participant Provider as Live Plan Provider UI
  participant Library as ResourceLibrary
  participant Container as App UID Container (first loop)
  participant Worker as Diagnose worker
  participant Operation as Diagnose root Operation

  Host->>Host: establish domain rooted at exact Attack contribution/install + Host domain ID
  Host->>Host: resolve exact root and Provider bindings
  Host->>Core: create AttackSession and show selected UI
  User->>Selector: choose Live Provider plan
  Selector->>Provider: embed provider-specific options
  Provider-->>Selector: publish DiagnosePlanDocument T
  Selector->>Library: generated/default codec + commit T
  Library-->>Selector: committed ResourceRef<T>
  Selector->>Core: accept ref after commit
  User->>Host: click unified Run
  Host->>Core: getQ()
  alt invalid preparation
    Core-->>Host: AttackInputException
    Host-->>User: remain on preparation page
  else complete Q
    Core-->>Host: first-loop Q with ResourceRef
    Host->>Host: bind App UID Container
    Host->>Core: execute(bound Container)
    Core->>Container: execute(root OperationRef, Q)
    Container->>Worker: materialize and dispatch
    alt OperationOutcome delivered
      Worker->>Operation: invoke(Q)
      Operation-->>Worker: OperationOutcome<DiagnoseReport>
      Worker-->>Container: one final outcome
      Container-->>Core: OperationOutcome<R>
      Host->>Core: onResult(actual OperationOutcome)
      Host-->>User: AttackUiScope renders final R
    else worker panic/death or transport interruption
      Container-->>Core: throw RunInfrastructureFailure
      Core-->>Host: propagate exception from execute
      Host->>Host: catch at execute boundary + release occupancy
      Host-->>User: AttackUiScope renders infrastructure failure
      Note over Core,Host: No R or OperationOutcome is synthesized
    end
  end
```

首闭环使用真正 bundled Diagnose package、Live Provider、generated/default codec、ResourceLibrary commit/select、一个 suspend transported root、App UID Container与final R，并验证fresh install与restart后的exact binding。Existing/import、Artifact、hooks、额外Operation/EP、Payload/Finish、Fluent/settings/files/logs/decision、Shizuku及多版本管理均为后续增量，不是首闭环gate。后续每项须有Diagnose production consumer、具名实现边界和用户可观察作用；fixture不算consumer。RunInfrastructureFailure作为异常经AttackSession.execute传播，Host在该调用边界释放occupancy并由AttackUiScope单独显示；onResult只接收真实OperationOutcome。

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

## 5. 消费者驱动的活跃计划增量

```mermaid
flowchart LR
  START[approved Diagnose v2 vertical] --> FIRST[First runnable increment<br/>real bundled source + package<br/>Attack/Session + one Document/Provider<br/>one transported Operation + App UID<br/>Host Run/overlay + final R]
  FIRST --> OBSERVE[first product loop evidence<br/>fresh install + restart binding + run]

  OBSERVE --> OP[Later only with named caller:<br/>additional Operation/EP]
  OBSERVE --> DATA[Later only with named caller:<br/>import/Artifact/custom hooks]
  OBSERVE --> CTX[Later only with named caller:<br/>Fluent/settings/files/logs]
  OBSERVE --> HOST[Later Diagnose consumer:<br/>Shizuku + multi-version UI]

  OP --> FULL[active-plan Diagnose coverage]
  DATA --> FULL
  CTX --> FULL
  HOST --> FULL
  FULL --> DEVICE[capability-specific Android/device proof]
  DEVICE -. later .-> FUTURE[43499/Extractor, optional native probe, Desktop, contract publishing, D8, writer, advanced KRPC/custom]
```

首增量不是先完成SDK/Host foundation再接插件，而是同批创建真实Diagnose源码、最小最终合同、Host通路和fixture。后续能力可以并行规划；每一项开始实现前都按具名production caller、实现/物理/版本边界与用户可观察作用再审，fixture不能替代consumer。未完成后续项不阻断已观察的首闭环。本图只陈述活跃计划目标，不把设计批准、已有旧实现或fixture测试冒充production实现。
