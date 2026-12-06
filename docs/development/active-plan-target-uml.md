# 活跃计划最终目标全局 UML（**目标时间视点权威图**）

<a id="global-active-plan-target-view"></a>

> **时间视点**：当前有效活跃计划按依赖顺序完成后的合并目标。当前事实见[当前状态全局 UML](full-process-uml.md#global-current-view)。
>
> **导航**：本图是唯一的活跃计划目标全局 UML；现行开发入口见[开发环境与规划工具](development-environment.md#planning-tools)。
>
> **状态边界（2026-12-06）**：用户已认可 SDK 四层收缩、普通 AttackDefinition、完整单一 Q、Configuration type owner、plugin-owned native、Host-owned task/AttackRun，以及删除 Consumer、public Host SPI、aggregate exact-content identity、RunCleanupFact/cleanup verdict；当前对话进一步认可 JNA search-path setup 与按 target 派生 package manifest 的目标设计。root 保持 `OperationOutcome<R>`；SDK Logger 保持原生 Log4j Logger；Artifact 优先 generated hydration 为只读 run handle。implementation、Android Host-loss self-exit、native loading 接线、package build 接线、production cutover、AVD/真机仍 `NOT_RUN`。Desktop/Windows 仅 TODO，不阻断 Android。

**构建边界（目标，不是当前接线）**：`:androidApp` 唯一出产品 APK，依赖 KMP 库 `:shared`；Public Core、Public Advanced、Generated SPI 是 `plugin-devel/api` 内的逻辑 API surfaces，KSP processor 位于 `plugin-devel/operation-ksp`，不新增 `advanced/` 或 `generated-spi/` Gradle module。Host Internal 不成为插件作者 ABI。

## 1. 最终目标与四层 SDK

```mermaid
flowchart LR
  ZIP[Plugin package / builtins<br/>files sha256 integrity] --> SET[Fixed PluginSet<br/>logical id version target]
  SET --> CORE[Public Core<br/>typed Operation / AttackDefinition / Source / UI refs]
  SET --> ADV[Public Advanced<br/>dynamic Operation / repository owner / native bridge]
  CORE --> GEN[Generated SPI<br/>descriptor codec client collector guard hydration dispatcher]
  ADV --> GEN
  GEN --> INTERNAL[Host Internal<br/>Registry frozen resources storage wire Session]

  SRC[Interactive Provider UI] --> CLIENT[Generated typed Tool client]
  CLIENT --> TOOL[UI-free Tool Operation]
  SRC --> OUT[Document or ArtifactOutput]
  OUT --> REPO[Type-owner repository semantics]
  REPO --> LIB[Host physical config/artifact library]

  ATTACK[AttackDefinition<br/>parameters + request factory + UI/modal] --> HOST[Host task shell / source flow / Run]
  LIB --> HOST
  HOST --> Q[One complete Q<br/>parameters + refs + Payload + Finish]
  Q --> GEN
  INTERNAL --> RUN[Host-owned AttackRun<br/>outer retry + product terminal]
  RUN --> SESSION[Bounded Session<br/>Starting -> Running -> Cleaning -> Finished]
  SESSION --> MAT[Verified materialized frozen set]
  MAT --> CHECK[One-shot worker checks<br/>hash target ELF DT_NEEDED closure]
  CHECK --> SEARCH[One-shot worker sets preferred jna.library.path<br/>verified packaged dirs; standard JNA fallback remains]
  SEARCH --> LOAD[Load plugin/JNA class / service / operation]
  LOAD --> ROOT[ordinary method Q<br/>OperationOutcome R]
  ROOT --> NATIVE[Plugin Native.load<br/>logicalName, Binding::class.java]
  NATIVE -. actual linker / symbol / version failure .-> OPFAIL[Existing Operation failure path]
  NATIVE -. standard resolution may use platform/system/Android/classpath .-> JNAFALLBACK[Resolved bytes are not tracked by Host]
  ROOT --> OUTCOME[Received OperationOutcome R]
  SESSION --> CLOSE[Host runtime close<br/>best effort + diagnostic only]
  OUTCOME --> TERMINAL[Host product handling<br/>outcome is not rewritten by CLOSE]

  CUSTOM[Lua JS WebUI Custom] --> DYN[Advanced catalog + dynamic invoker]
  DYN --> INTERNAL
  INTERNAL --> ROOT
  OUTCOME --> CUSTOMOUT[ordinary direct result<br/>no AttackRun]
```

Package build flow: source-authoring fields + target variant + Gradle artifact bindings + KSP facts have single owners → Gradle Provider/task graph runs Kotlin/JAR, selected production KSP, CMake/NDK, resource/data and prebuilt producers from a clean tree → isolated per-target staging → derived final manifest and `files[]` SHA → ZIP to unconsumable temp → validate then atomically publish per-target `.glplugin.zip`. `glPluginElements`/target variants are `builtBy(packageTask)`; any producer/merge/ELF/schema/hash/ZIP failure prevents downstream use of old output and publishes no partial final artifact. `.so` remains a build output; prebuilt/data-only inputs use the same staging path without `packageDirectory`.

目标不变量：

- Plugin 是安装/生命周期单位；AttackDefinition/Source/Repository/Operation/UI/native 是普通 contribution。
- `ghostlock.consumer`、Consumer full page 和 BackendDefinition 平行 registry 不存在。
- Q 是唯一业务/ref authority；没有 Host envelope、Q 外 Payload/Finish 或第二 ref list。
- Public Core 不暴露 dynamic/wire value、Dispatcher、Registry、Binder、RunResources、Facts、storage transaction、RPC/AIDL。
- Generated SPI JVM public 只为 ClassLoader 装载，不面向作者手写。
- `semanticContentRoot` 不存在；每个 `files[].sha256` 只用于 integrity，不聚合为身份。
- Payload、Finish、领域 cleanup 在 Operation 内；Host runtime cleanup 不生成 cleanup facts/verdict，也不改写已收到的 outcome。
- Provider 不接触 raw storage/catalog/ArtifactManager；Custom 不能绕过 Registry。

## 2. 43499 A 与 Extractor B

```mermaid
sequenceDiagram
  actor User
  participant Host as Host task / AttackRun owner
  participant Provider as Extractor Provider UI
  participant Tool as UI-free Tool Operation
  participant Repo as Profile type repository
  participant Store as Host physical library
  participant Gen as Generated SPI
  participant Worker as Android worker
  participant Plugin as 43499 Kotlin/JNA Operation

  User->>Host: select 43499 / Load Configuration
  alt existing or import
    Host->>Repo: resolve/import typed profile
    Repo->>Store: semantic request via high-level library port
    Store-->>Host: ConfigurationRef
  else Provider
    Host->>Provider: open one source session(slot, target)
    Provider->>Tool: generated typed client request
    Tool-->>Provider: typed result
    Provider-->>Host: Document or ArtifactOutput
    alt Document
      Host->>Repo: validate/encode/create
      Repo->>Store: high-level publication request
      Store-->>Host: ConfigurationRef
    else ArtifactOutput
      Host->>Store: internal streaming ingest
      Store-->>Host: ArtifactRef
    end
  end
  User->>Host: parameters + Payload/Finish + Run
  Host->>Store: ingest file-bearing Payload/Finish
  Host->>Host: request factory creates Q once
  Host->>Gen: validate/encode/collect/freeze Q once
  Gen->>Worker: frozen value + refs
  Worker->>Gen: verify/predecode/hydrate
  Gen->>Plugin: method(Q)
  opt inner retry decision
    Plugin-->>Host: high-level Continue/Stop request
    Host-->>Plugin: Continue or conservative Stop
  end
  Plugin->>Plugin: core + Payload + Finish + domain cleanup
  Plugin-->>Host: OperationOutcome R
  Host->>Host: outer retry or terminal handling
  Host->>Worker: close runtime owners best effort
  Note over Host,Worker: close failures are diagnostics and never rewrite received outcome
```

Artifact refs 在 destination 由 Generated SPI 水合为只读 run handle/stream/controlled path；不新增通用 AttackExecutionContext artifact service。stop/decision/progress 只保留高层 entry；底层 transport internal。

## 3. C / Custom

```mermaid
sequenceDiagram
  participant Script as Lua JS WebUI
  participant Catalog as Advanced Operation catalog
  participant Invoker as Registry-mediated dynamic invoker
  participant Gen as Generated SPI guard/adapter
  participant Provider as Plugin Operation

  Script->>Catalog: list published descriptors
  Script->>Invoker: OperationRef + DynamicValue
  Invoker->>Gen: validate owner type domain refs
  Gen->>Provider: invoke same typed implementation
  Provider-->>Gen: OperationOutcome
  Gen-->>Script: dynamic result
  Note over Script,Provider: no reflection direct Dispatcher RunResources JNA handle or Host native path
  Note over Script,Provider: direct attack root call creates no AttackRun
```

## 4. Logging、native 与 Host loss

```mermaid
flowchart LR
  SDK[PluginContext.logger returns<br/>org.apache.logging.log4j.Logger] --> LOCAL[Process-local LoggerContext]
  NBR[NativeLoggerBridge<br/>caller-owned callback or FD] --> SDK
  LOCAL --> APPENDER[Host-owned appenders / internal logging RPC]
  APPENDER --> SINKS[UI / private file / logcat]

  MAT[Verified materialized native entries] --> UNIQUE[One-shot worker resolves unique logicalName mapping]
  UNIQUE --> PATH[One-shot worker sets preferred all-name jna.library.path<br/>verified packaged dirs; no restore/reuse]
  PLUGIN[Plugin code] --> LOAD[Native.load logicalName, Binding::class.java]
  LOAD --> JNA[Plugin-supplied JNA<br/>uncached lookup reads all-name property]
  JNA --> SO[Plugin-owned SO]
  HOST[Host] -. no symbol pointer ownership .-> SO
  PATH --> JNA
  LIMIT[APK/Host has no JNA dependency<br/>App / long-lived Host / reusable RunHost do not set property] -. boundary .-> PATH
  AMBIG[Ambiguous packaged logicalName / SONAME or setup failure] --> FAIL[Preparation fails before plugin code]
  CHECK[SHA / target / ELF / DT_NEEDED checks] --> FAIL
  JNA --> FALLBACK[Standard JNA may resolve platform/system/Android/classpath library<br/>Host does not inspect final file]
  JNA -. final linker / symbol / version failure .-> LOADFAIL[Operation failure path]

  HOSTLOSS[Host loss] --> DETECT[Worker local detection]
  DETECT --> STOP[Conservative Stop]
  STOP --> DOMAIN[Reachable plugin domain cleanup]
  DOMAIN --> EXIT[Worker self-exit]
```

Host loss 的行为是 Android 目标，须由实际 instrumentation/真机证明；当前 `NOT_RUN`。目标不包含 recovered Host adoption、reconnect/replay、restart slot fence、external death script/owner 或 force-kill system。Desktop/Windows carrier、UI-worker tools 和长 Session 只作后续 TODO。

## 5. 修订后的实施顺序

```mermaid
flowchart LR
  DESIGN[Approved contraction written into existing OpenSpec]
  DELETE[Delete unused Consumer / semantic root / cleanup facts / public Host SPI]
  CORE[Typed Public Core + Generated SPI]
  A[Real 43499 AttackDefinition vertical slice]
  B[Extractor Provider + repository / Artifact]
  C[Custom Dynamic Advanced]
  ANDROID[Android Host-loss + applicable gates / device proof]
  CUT[Atomic Diagnose production cutover]
  TODO[Desktop Windows and future tools TODO]
  DESIGN --> DELETE --> CORE --> A --> B --> C --> ANDROID --> CUT
  CUT -. does not require .-> TODO
```

本图是目标，不代表 source、API、Android carrier、AVD 或真机已经通过。当前未提交 3B-3 implementation 不因本次设计写回改变范围或状态。
