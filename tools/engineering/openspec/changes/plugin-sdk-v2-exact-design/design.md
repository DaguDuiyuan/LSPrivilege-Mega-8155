# SDK-v2 replacement exact design：四层公共面与真实 A/B/C 闭环

## 0. Authority

本设计细化 [P-BACKEND-X-002/决策06](../plugin-architecture/design.md#p-backend-x-002-decision-06)，模式为 **CDA EVOLUTION**。历史 H1–H5、SDK-R1 与2026-12-05 H6 资料只作为实现/沿革输入；不再作为 Consumer、public Host SPI、aggregate exact-content identity、cleanup facts、Host recovery/slot fence 或 Desktop gate 的现行 authority。

2026-12-06 用户认可四层 SDK 收缩，并明确：

- SDK logger 继续返回原生 `org.apache.logging.log4j.Logger`；
- root 继续返回 `OperationOutcome<R>`，不增加固定 `AttackResult`/projector；
- Artifact 优先 generated-hydrate 为只读 run handle，不增加通用 `AttackExecutionContext.artifacts`；
- 保留 `files[].sha256` 完整性校验，只删除 aggregate `semanticContentRoot` 及身份传播；
- worker 自行检测 Host 失联、cleanup、退出是 Android 目标；Host 恢复、外部脚本、death owner、强杀和 Desktop/Windows 实现不进入当前目标。

production、source migration、API dump、carrier、AVD 与真机均 `NOT_RUN`。

## 1. 保留的实现资产

- Plugin/Content Module/dependency/target/fixed PluginSet；
- ExtensionArea、ServiceContainer、PersistentState、PluginContext/messages；
- typed Operation annotation/KSP 的单 Q 基础；
- Repository/Source 的业务需求与 Host physical storage 能力；
- verified module native artifacts、Host-owned JNA search-path setup 与 plugin-owned JNA binding；
- KMP Compose Host shell、UI session/generation ownership；
- Host-internal logging RPC implementation。

复用实现不等于保留旧 public ABI。旧 `ghostlock.consumer`、Consumer UI、public Registry/Dispatcher/Binder/RunResources、Host storage transaction、semantic root 和 cleanup facts 全部按本设计替换。

## 2. Public Core

### 2.1 Plugin 与 UI

Public Core 保留 `PluginContext`、messages、typed extension/service、state 与 `PluginUiContext`。`PluginContext.logger(name)` 返回 `org.apache.logging.log4j.Logger`。

Attack UI 分成三个普通 contribution：typed parameter session、domain display、run modal content。Host 组合它们；Host owns task shell、source picker、Run、decision shell、progress projection、AttackRun、outer retry、Session 和 product terminal。Composition 不取得 Registry、transport 或 Session controller。

### 2.2 Typed Operation

作者声明：

```kotlin
@GhostLockOperationSurface(...)
interface Operations {
    @GhostLockOperation(...)
    suspend fun run(request: Q): OperationOutcome<R>
}
```

Public Core 仅暴露 annotation、typed DTO、`OperationOutcome<R>`、typed generated client、typed root `OperationRef<Q,R>`、`ConfigurationRef<T>`、`ArtifactRef` 与 source-slot annotations。`AttackDefinition<Q,R>` 使用此 Core `OperationRef<Q,R>`；它是唯一的 Operation/ref authority，普通 A 插件只依赖 Core 即可声明 root。`OperationValue`、`OperationType`、descriptor、Dispatcher、Registry、Binder、facts 和 wire 不属于普通 author API。

### 2.3 AttackDefinition

`AttackDefinition<Q,R>` 是普通 contribution，关联：

- one root `OperationRef<Q,R>`；
- typed parameter factory/session；
- `AttackRequestFactory<P,Q>`；
- parameter/domain/modal UI contributions。

Request factory 接收 Host 已完成的 slot refs、typed parameters、`PayloadDefinition` 与 `FinishDefinition`，只返回 root 的精确 Q。KSP/admission 验证 Q 与 root/generated binding 一致。AttackDefinition 不保存 Provider ids、slot 副本、ref list、Session 或 terminal owner。

### 2.4 Source

External Provider 使用一个 interactive source session 同时持有 Compose input state 和 `produce()`。它可通过 generated typed client 调无 UI Tool，返回：

- `SourceResult<ConfigurationDocument>`；或
- `SourceResult<ArtifactOutput>`，其中 payload 是 caller-owned read-only stream。

Provider 不取得 repository storage、catalog transaction、ArtifactManager、Registry、RUN_SESSION scope 或 arbitrary worker RPC。Host 将 Document 交 type-owner repository，将 ArtifactOutput 交 Host-internal ingest。

### 2.5 高层 run entries

作者只见：

- `StopToken`：查询/等待 stop，在安全点收束；
- `DecisionPort`：Continue/Stop；未回答一律 Stop；
- `ProgressSink`：向 Host UI 提交 typed/structured progress，不生成业务结果。

这些入口由 RUN_SESSION service/context 注入，不是第二 Operation 参数。Transport、correlation、cancel message 与 deadline scheduling 均 internal。

Artifact 不走通用 context service：generated hydration 根据 Q 内 `ArtifactRef` 填入只读 `RunArtifactHandle`/stream/controlled path 派生字段。Q 外 ref 在 service/native 构造前拒绝。

## 3. Public Advanced

### 3.1 Dynamic Operation for C

Advanced 稳定 API 只增加 read-only dynamic catalog、descriptor/value 和 `DynamicOperationInvoker`；它复用 Public Core 的 `OperationRef<Q,R>`，不声明第二种 Operation/ref authority。Invoker 是唯一 dynamic call path，并总是进入 Host Registry/generated guard。它不公开 Dispatcher、implementation class、ServiceContainer、reflection 或 JNA handle。

Custom 调 attack root 时必须提供完整 Q 的 dynamic representation，只获得 `OperationOutcome<DynamicValue>`；不创建 AttackRun。

### 3.2 Configuration type owner

需要耐久 structured records 的 owner 公开实现高层：

- type id/document class；
- decode/encode/validate；
- CRUD；
- import/export；
- edit/fork；
- selection/preference/metadata semantics；
- optional editor factory。

Public context 只提供 namespaced high-level library port、picker/stream/logging 等必要能力。它不提供 `ConfigurationStorage`、stage/publication、catalog transaction、Host path、digest/fsync、`FrozenConfigurationSnapshot`、run decoder 或 ArtifactManager。

Host 可以提供 opt-in default repository helper；type owner 仍负责格式、验证和语义。配置 bytes 是 authority，Document 是 typed snapshot。

### 3.3 Native

不提供 `PluginPaths` 或 `PluginContext.paths`。APK 与 Host runtime 不含 JNA class/dependency；插件自带 JNA。只有设置后必退出的 one-shot worker execution process 才能在任何 plugin/JNA class load 前设置进程属性 `jna.library.path`，其输入仅为本次 materialized frozen closure 中已验证 packaged-native entry 的实际目录并按 `File.pathSeparator` 拼接。该属性是 all-name 优先搜索路径，不是 per-library 路径，也不是允许调用的 native name allowlist；标准 JNA 算法仍可继续搜索 platform/system、Android fallback 与 classpath。App、长寿命 Host、可复用 RunHost 不得设置，worker也不得恢复/复用前一 attempt 的值。插件通过 `Native.load(logicalName, Binding::class.java)` 加载 package binding，也可按普通 JNA 语义加载 platform/system/classpath 库。JNA `NativeLibrary` 在每次未缓存的首次 library lookup 中读取该属性；Host 不追踪或证明最后解析的文件/bytes。Android JNA 内部可能使用 `System.loadLibrary` fallback，但不要求插件作者另写 fallback。

插件代码之前只执行对随包 native artifacts 的结构/preparation 检查：本 frozen closure 中 packaged logicalName 与 SONAME 必须唯一；每个 materialized packaged entry 必须存在且 per-file SHA、target、ELF facts 匹配；声明的 package-private `DT_NEEDED` closure 必须完整。平台 allowlist 依赖由平台提供；其它随包私有依赖由同 target packaged closure 唯一提供并可在优先目录中解析。`nativeLibraries`/Gradle binding 只声明随包 artifact，不枚举插件可调用的所有名字；未随包的 system/platform/classpath library 不因缺少 manifest binding 而被拒绝。上述 hash/target/ELF/closure 检查证明 packaged payload 与声明完整性，不证明 JNA 最终 resolved bytes。随后 Host-internal adapter 才调用 `System.setProperty("jna.library.path", exactMaterializedDirsJoinedByFilePathSeparator)` 设置精确的优先物化目录；标准 JNA 仍可 fallback 到 platform/system、Android `System.loadLibrary` 或 classpath resource。它不会加载/验证最终 library。linker/symbol/version 错误若最终未能解析仍沿既有 Operation failure 处理；若 fallback 成功则按标准 JNA 行为继续。Host 不加载插件 binding、不绑定 symbol、不保留 pointer/address，也不 post-load 检查实际文件。JNA 属性读取见 [NativeLibrary.java](https://github.com/java-native-access/jna/blob/5.19.1/src/com/sun/jna/NativeLibrary.java)，插件入口见 [Native.load(String, Class)](https://github.com/java-native-access/jna/blob/5.19.1/src/com/sun/jna/Native.java) 和 [Android System.loadLibrary](https://developer.android.com/reference/java/lang/System#loadLibrary(java.lang.String))。公开 native 能力必须包装为 Operation。

## 4. Generated SPI

KSP 为每个 typed Operation 生成：

- descriptor resource；
- request/result codec；
- typed client；
- Advanced dynamic adapter；
- recursive Configuration/Artifact ref collector；
- frozen membership/type/domain guard；
- Configuration Document / Artifact handle hydration adapter；
- destination dispatcher。

这些类因 Host/Plugin ClassLoader 边界而 JVM `public`，但位于 generated SPI namespace，并不作为作者手写接口。Host internal adapter 为 generated dispatcher 提供 frozen cache 与 high-level stop/decision/progress；generated SPI 再调用作者 `method(Q)`。

同一 binding 负责完整 Q：

```text
Q -> validate -> encode -> collect refs -> freeze
frozen value/refs -> verify -> hydrate -> method(Q)
```

禁止第二 binder authority、Host envelope、手写 slot schema 或 UI-state reflection。

## 5. Host Internal

下列类型/职责不进入 SDK 公共面：

- Registry/dispatcher wiring/request encoder/binder Host interface；
- OperationValue wire、RPC DTO、facts/telemetry；
- frozen resources/cache/snapshots/run decoders；
- ConfigurationStorage/stage/publication/catalog transaction；
- ArtifactManager physical CRUD/ingest；
- AttackRun/Session/outer retry/product terminal；
- worker/session/call identity、workspace/PFD/file/PluginSet lease；
- logging RPC/barrier、AIDL/kotlinx-rpc；
- runtime cleanup/close diagnostics。

Host runtime cleanup 是 best-effort/logged。删除 `RunCleanupFact`、per-owner cleanup wire/assertion/verdict 和 cleanup cohort。Host 一旦收到合法 `OperationOutcome<R>`，后续 logger/decoder/service/file/workspace close failure不得替换或修改该 outcome。未收到结果时才可保守记录 UNKNOWN。

## 6. Configuration 与 Artifact exact boundary

### 6.1 Configuration

Type owner 的 public repository 决定业务动作，Host library port 只接受 typed semantic request/result。物理实现内部完成 immutable bytes、revision CAS、stage、digest、atomic publish、common envelope、opaque metadata 与 corruption isolation。

Package-backed、UserImport、Provider output、fork 可出现在同一 typed query。package bytes 留在 retained install root，编辑先 fork。Provider attribution 由 Host 从当前 loaded contribution 生成；Provider 自身不能设置 origin/verification。PINNED 只解析 exact ref；AUTO/selection 继续由 type/Host product flow定义，不强加给所有 attack。

Run 时 Generated SPI 使用已冻结 bytes 和 type-owner codec 预解码 Document；插件作者不实现 run decoder，不见 FrozenSnapshot，也不能查询 live catalog。

### 6.2 Artifact

Host 只在 source result/warning/kind 校验后 ingest `ArtifactOutput`。成功时返回 immutable `ArtifactRef`，失败零发布。Q collector 冻结 refs；destination hydration 产生 read-only handle。Provider/Operation 不见物理 ArtifactManager，也不能打开 Q 外内容。

## 7. Operation、Payload/Finish 与 cleanup

`PayloadDefinition`、`FinishDefinition` 是共享 immutable Operation DTO；file items 只含 managed ArtifactRef。picker URI 只存在于 Host 导入临时状态。

root Operation 在一次 invocation 内编排 core、内层 retry、Continue/Stop、Payload、Finish 和领域 cleanup。插件自行选择 `OperationOutcome.Completed/Refused/Failed/Cancelled/Unknown` 和结果 `R`；SDK 不增加固定 AttackResult 或 projector。

Normal stop 通过 high-level StopToken 到达插件安全点。DecisionPort 只暴露 Continue/Stop；direct Custom call 没有 Host AttackRun decision owner时保守 Stop。Progress 只用于展示。

## 8. A/B/C exact walkthrough

### 8.1 A / 43499

Host 取得 profile ref、参数、Payload/Finish 后调用 request factory 一次。Generated binding 收集所有 refs 并 freeze。worker 预解码 Profile Document、水合 Artifact handles，再构造 Operation service。插件使用原生 Logger、StopToken、DecisionPort、ProgressSink 与自己的 JNA SO。Operation 完成 Payload/Finish/领域 cleanup并返回 OperationOutcome。Host outer retry/terminal 保留该 outcome；Host close failure只记诊断。

### 8.2 B / Extractor Provider

Host 打开 exact source session；Provider UI 编辑输入，并通过 generated typed client 调 Tool。Tool result 回到同一 Provider；Provider 返回 Document 或 ArtifactOutput。Document 由 type owner repository publish，Artifact 由 Host ingest。late/cancelled/wrong-type/wrong-kind/warning-rejected/commit-failed 均不更新 slot。

### 8.3 C / Custom

Custom 从 Advanced catalog 选 OperationRef，把脚本值转换成 DynamicValue并调用 invoker。Registry/generated guard 检查 public descriptor、owner/type/domain/ref membership后调用同一 service。没有 reflection/direct Dispatcher/Host native path。attack root direct call 不创建 AttackRun。

## 9. Identity 与 lifecycle

Plugin identity 只含 id/version/target 等逻辑安装坐标。Format 2 保留每个 `files[].sha256` 用于安装和 workspace 完整性；删除 aggregate `semanticContentRoot`、ExactPackageObject 及其 selection/state/retention/RPC propagation。

Fixed PluginSet 与进程内 retained directory owner 保持 active UI/run 所需目录；不发明替代 content hash identity。

Host loss target：worker 本地检测、保守 Stop、可达的领域 cleanup、自退出。Host restart recovery、reconnect/replay、external death observer/slot fence、force-kill orchestration不属于本合同。Desktop/Windows 仅 TODO，不是 Android gate。

## 10. Manifest 与迁移

Manifest 删除 `ghostlock.consumer` 及旧 Backend/Preparation/Extractor/Custom business beans。保留 ordinary points：operation surface、configuration source、configuration repository、configuration/artifact resource、extraction catalog，以及新的 AttackDefinition contribution。

源码 manifest 只包含稳定语义；native artifact 的 logicalName 由 package Gradle binding 单处声明。构建按 target 分别 staging Kotlin/JAR、merged KSP、CMake/NDK、resource/data 和 prebuilt provider outputs，派生 final runtime manifest（target、codeRoots、native payload path、available ELF facts、自动生成的 `files[]` SHA）并产出 target-specific `.glplugin.zip`。`.so` 是构建输出；prebuilt/data-only 也使用该 staging 流程，不允许 prepared-directory 旁路。

迁移无 compatibility period：

1. 删除旧 public API/schema/generated output；
2. 建 typed Core + Generated SPI；
3. 先完成无 UI Tool fixture；
4. 完成真实 43499 AttackDefinition；
5. 完成 Extractor Provider/repository/Artifact；
6. 完成 C dynamic Advanced；
7. Android gates/真机完成后才原子 production cutover。

## 11. Verification contracts

- API dump layer allowlist/forbidden type scan；fitness SHALL prove typed root `OperationRef<Q,R>` is in Public Core and is the only Operation/ref authority, while Public Advanced adds dynamic catalog/value/invoker without declaring another Operation/ref type；
- schema rejects Consumer/old points and has no semanticContentRoot；
- KSP compile fixture proves one Q/one collector/generated hydration；
- A fixture proves stop/decision/progress/native/Payload/Finish/domain cleanup and outcome preservation after Host close failure；
- B fixture proves typed Tool call and zero-publication failure paths without storage access；
- C negative fixtures prove Registry cannot be bypassed and direct attack call creates no AttackRun；
- configuration round-trip/import exact bytes/CRUD/edit/fork/revision conflict via high-level library port；
- Artifact hydration admits Q refs only and yields read-only handle；
- Android Host-loss behavior remains NOT_RUN until instrumentation/device evidence。

## 12. Open implementation details

- final Kotlin names/packages for AttackDefinition, generated SPI and stop/decision/progress；
- exact default repository helper signature；
- Android worker Host-loss detection/exit implementation and device gate；
- Desktop/Windows carrier and future UI-worker tool are deferred, not current blockers。
