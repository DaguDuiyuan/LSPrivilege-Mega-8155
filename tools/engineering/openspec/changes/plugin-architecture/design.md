# P-BACKEND-X-002/决策06：IntelliJ-style Plugin 架构与 SDK 收缩

<a id="record-plugin-sdk-v2"></a>
<a id="record-gl-sfg"></a>
<a id="p-backend-x-002-decision-06"></a>
<a id="retained-i18n-goal"></a>
<a id="current-requirements-ledger"></a>

## 0. Authority 与取代关系

本文以 **CDA EVOLUTION** 维护既有 Plugin/Module/Dependency/Extension/Service 架构。2026-11-26 用户认可决策06；2026-11-28 用户认可 Repository/Source/Host task shell 修订；2026-12-05 用户认可 Host-owned AttackRun、bounded Session 与完整单一 Q 的方向。上述批准只保留为沿革，不证明 production、carrier 或真机通过。

2026-12-06 用户明确认可 SDK 收缩：四层 API、普通 `AttackDefinition`、完整单一 Q、Configuration type owner、plugin-owned native、Host-owned task/AttackRun，以及删除 Consumer、public Host SPI、aggregate exact-content identity 和 cleanup-fact verdict。该裁定取代本文和后继 exact design 中仍冲突的旧合同，包括：万能 Consumer/full run page、`semanticContentRoot`、`RunCleanupFact`、cleanup cohort 改写产品结果、Host restart recovery/slot fence、外部 death owner/强杀系统和 Desktop gate。

2026-12-06 后续用户裁定明确取代 commit `d104535e` 中 plugin-supplied JNA 与 `jna.library.path` property 目标方案，以及沿用的 APK/Host JNA 排除门禁。v2 中 GhostLock plugin SDK Maven artifact 以固定 JNA 版本提供传递依赖；插件作者只需依赖 SDK 即可编译 JNA binding，Host/RunHost 依赖同一 SDK/runtime，并通过 plugin module 的 parent classloader 提供唯一 `com.sun.jna` 类型身份。Android Host target 负责同版本 `jnidispatch` 的 runtime packaging。普通 plugin package task 默认只打项目 outputs，不把 Maven dependencies fat-jar 进去；但不增加 validator 去禁止 plugin 自带/relocated JNA 或其 Pointer/Structure/Callback 用法。Host 只支持随包 native artifact 的打包、验证、物化及标准 JNA 搜索路径，不是 sandbox/allowlist；可信 plugin 可使用普通 JNA、JNI、`System.loadLibrary`/`System.load`、bootstrap/dlopen 或其它 FFI。此修订不改变 strict repo layout、B1 Provider package graph、per-target thin packages、无 `PluginPaths`/absolute-path SDK API、plugin-owned binding/native object 与 Host 不 load/bind/pointer ownership；Consumer→AttackDefinition 仍为后续批次。旧 B1 APK/Host JNA 隔离门禁退役为待删除 v1 residue。implementation、production cutover、Android Host target 实测与 AVD/真机仍 `NOT_RUN`；这不是兼容目标。

现行约束：

- production 仍是 `diagnostic-v1`；v2 replacement implementation 与 Android 真机均 `NOT_RUN`。
- 2026-12-04 已实施的 Host 内部 logging RPC 只作为实现事实保留；它不进入 SDK ABI，不决定 run control 形状。
- `org.apache.logging.log4j.Logger` 仍是 SDK logger，不增加 `PluginLogger` 包装。
- root 继续返回 `OperationOutcome<R>`；不新增固定 `AttackResult` 或 projector。
- Desktop 只记录远期需求，不阻断 Android，不在本目标中设计 Ktor/Windows/恢复/强杀实现。

## 1. Capabilities 与最简架构

### 1.1 三个真实闭环

- **A / 43499 attack**：Compose 参数、配置来源、插件 Kotlin/JNA/native、完整 Q、Payload/Finish、内层 retry/Continue-Stop decision、安全 stop、插件领域 cleanup、运行弹窗。
- **B / Provider**：按需 Compose source UI，可调用无 UI Tool，产出 `ConfigurationDocument` 或待 Host 发布的 Artifact 内容。
- **C / Custom**：Lua/JavaScript/WebUI 通过公开 Operation 调任意已发布插件能力；必须经过 Registry；直接调用 attack root 不创建 AttackRun。

### 1.2 最简拓扑

```text
PluginManager / fixed PluginSet
├── Plugin + main/content modules + dependencies
├── ExtensionArea / ServiceContainer / PersistentState
├── Public Core: typed Operation / AttackDefinition / Source / UI refs
├── Public Advanced: dynamic Operation / repository owner / native bridge
├── Generated SPI: descriptors / codecs / clients / dispatcher / hydration
└── Host Internal
    ├── task shell / source flow / configuration library / artifact storage
    ├── Registry / frozen resources / physical workspace
    ├── AttackRun / bounded Session / outer retry / product terminal
    └── RPC / AIDL / logging transport / best-effort runtime cleanup
```

Plugin 是安装、更新、启停和资源归属单位。Tool、Source、Repository、AttackDefinition、Operation、UI 与 native 都是普通 contribution；不是互斥 Plugin kind，也不增加 BackendDefinition/AttackDefinition 平行 registry。

## 2. 四层 SDK 边界

### 2.1 Public Core

普通 A/B 作者只使用：

- Plugin context、messages、typed extension/service、state；
- `@GhostLockOperationSurface`、`@GhostLockOperation`、typed DTO、`OperationOutcome<R>`；
- `ConfigurationDocument`、`ConfigurationRef<T>`、`ArtifactRef`、`@RequestSlot`；
- `AttackDefinition<Q, R>`、typed parameters/request factory、参数区/领域展示/运行弹窗 UI；
- interactive Source factory/session、`SourceResult<Document|ArtifactOutput>`；
- 原生 `org.apache.logging.log4j.Logger`；
- 最小 stop token、Continue/Stop decision 与 progress sink。

Artifact 优先由 generated hydration 变成当前 run 的只读 handle/派生字段。不得新增通用 `AttackExecutionContext.artifacts` 或 author-visible `ArtifactManager` 服务。普通作者不接触 live catalog、Host path 或 transport。

### 2.2 Public Advanced

只为真实高级用法公开：

- C 使用的 `OperationRef`、只读 operation catalog、dynamic value 与 registry-mediated invoker；
- configuration type owner 的 codec/validation/CRUD/import/export/edit/fork 语义；
- 自定义 Extension Point/Service；
- `NativeLoggerBridge`。SDK Maven artifact 以 `api`/compile-transitive 语义提供固定 JNA 版本；插件通过普通 JNA API 编译和调用 binding，Host 不向插件作者 API 暴露物理路径。

Dynamic invoker 只能到达 manifest/KSP 明确发布的 Operation。它不公开实现类、Dispatcher、ServiceContainer 或反射后门；同一进程内的 operation、extension、service 与 generated SPI 可按 owner 合同传递 JNA/native 引用。调用 attack root 仍只返回 `OperationOutcome`。

### 2.3 Generated SPI

KSP 生成 descriptor、codec、typed client、dynamic adapter、ref collector、frozen-input guard、hydration adapter 和 destination dispatcher。它们因跨 ClassLoader 装载而 JVM `public`，但不面向作者手写或调用。Generated SPI 与 Host internal 交接，不把 binder/dispatcher/frozen resources 变成普通 SDK API。

### 2.4 Host Internal

Registry、dispatcher wiring、encoded/wire value、frozen resource cache、facts/telemetry、Session/AttackRun、RPC/AIDL/kotlinx-rpc、physical storage/catalog transaction、workspace/PFD/file lease、logging barrier 和 runtime cleanup 都属于 Host internal。

## 3. Plugin、Content Module、包与身份

Plugin descriptor 的作者输入与构建派生的 runtime manifest 是不同文档。Content Module 是同一 Plugin 内完整 fragment，不是独立安装子插件； REQUIRED closure 全有或全无，OPTIONAL fragment 整体装载或跳过。字段权威如下；重复或冲突必须报错，不得静默覆盖或合并：

| Authority | 唯一拥有的字段/事实 |
| --- | --- |
| Source authoring manifest | `plugin id/version/hostApi`；`module id/loading/dependencies` 与作者语义声明。它不是 runtime schema，且不声明 native `logicalName`。 |
| Gradle target variant | Requested `platform/architecture/minPlatform`; package outputs are inspected and must match this selection. |
| Gradle artifact binding | artifact 的 `module` 归属、`role`、provider，以及 native `logicalName`。每个 native artifact 只在这里声明一次。 |
| KSP output | generated Operation descriptors、adapters 与 registration facts。 |
| 本 target staging 的实际 outputs | 派生 `codeRoots`、native physical payload/resource paths、observed platform/architecture and ELF facts、resource paths、`files[]` 与逐文件 SHA；observed target facts must match the selected Gradle variant. |
| Canonical runtime schema | 只验证从本 target staging 派生的 final manifest；不重新拥有、补写或合并上游字段。 |

`.glplugin.zip` 是按 target 构建的安装事务包。Gradle package task 通过 `Provider`/task dependency 连接 Kotlin/JAR、selected production KSP、CMake/NDK、resource/data 与 prebuilt provider producers；clean tree 上应自动运行这些 producer。每 target 使用隔离 staging、临时 final manifest 和 outgoing artifact。Final manifest 与 hashes 只读本轮本 target outputs；`.so` 是构建输出，不放入源码。Prebuilt/data-only 输入也必须进入同一 staging，不提供 `packageDirectory` 旁路。ZIP 先写不可消费的临时文件，schema/ELF/hash/archive 校验全部成功后才原子发布 final artifact。`glPluginElements` 与 target variants 通过 `builtBy(packageTask)` 连接；任一 producer、merge、ELF、schema、hash 或 ZIP 阶段失败，Gradle 下游不得消费旧 archive，不能读取旧 staging，final path 不留半成品。

Host 校验路径、descriptor、目标、依赖及每个 `files[].sha256`，展开到不可原地覆盖的 installed directory。`files[].sha256` 只证明单文件完整性和 workspace materialization，不参与 Plugin/Module/Extension/Run identity。

删除 `semanticContentRoot` 及其在 selection、排序、state、retention marker、RPC、physical carrier 与 ref 中的传播。运行期由固定 PluginSet 和进程内 retained installed-directory handle 保持已装版本；该 handle 不是新的内容 identity，也不持久化为跨层合同。

Builtin 与 external 使用同一 installer/runtime path；差别仅是 seed、默认启用、可卸载和更新来源。可信安装不增加 execution grant。

## 4. Operation 与完整单一 Q

root Operation 仍是普通 `method(Q): OperationOutcome<R>`。Q 一次包含：

- plugin parameters；
- Configuration/Artifact refs；
- `PayloadDefinition`；
- `FinishDefinition`。

Host 在 Run 前完成 Source、repository 和 Artifact 发布。`AttackRequestFactory` 只执行一次：

```text
completed slot refs + typed parameters + Payload + Finish -> Q
```

随后同一 generated binding 对 Q 一次 validate/encode/ref collect/freeze；worker 用同一 binding decode/hydrate 后调用同一 root。禁止 Q 外 `ProductInvocationEnvelope`、Payload/Finish 副本、第二 configurations/artifacts list、手写 slot list或 worker 回读 live catalog。

Payload/Finish 与领域 cleanup 均在 Operation 内执行并反映到插件自行选择的 `Completed/Failed/Cancelled/Unknown` 及结果 `R`。Host 不增加固定 `AttackResult`，也不提供插件 projector。Host 已收到的 `OperationOutcome<R>` 是不可被 Host runtime cleanup 改写的业务观察；只有结果从未到达时，Host 才能记录保守 UNKNOWN。

## 5. AttackDefinition、Host UI 与运行控制

`AttackDefinition` 是普通 contribution，最小关联：exact loaded contribution、一个 root `OperationRef<Q,R>`、typed parameters/request factory、参数/领域 UI 和运行弹窗内容。最终 manifest 字段/包名由 ABI 批选择，但不得改变这些职责。

Host 拥有统一 task shell、source picker、existing/import、Run 按钮、AttackRun、外层 retry、Session 状态和产品 terminal。Plugin UI 不取得 Session controller、Registry 或任意 worker RPC。

stop、decision、progress 只保留高层入口：

- stop token 在插件安全点被观察；
- decision 首版只有 Continue/Stop，dismiss、UI 不可用、deadline、普通 direct call 或 Host 失联均保守 Stop；
- progress 只供 Host 展示，不生成业务结果或产品事实。

底层 request/response/cancel/correlation/transport 完全 internal。关闭 Compose 不拥有或结束已接受的 AttackRun。

## 6. Configuration 与 Artifact

### 6.1 Configuration owner

需要耐久 structured configuration 的 type owner 注入唯一语义实现，拥有：

- bytes↔Document、validation；
- create/read/update/delete；
- import/export；
- edit/fork；
- selection/preference 与 metadata projection。

Host 拥有统一配置库及物理目录、package-root retention、picker、staging、digest、revision CAS、atomic publish、catalog transaction 和 corruption isolation。Public repository 不接触 raw `ConfigurationStorage`、stage、catalog transaction、Host path、`FrozenConfigurationSnapshot` 或 run decoder。Host 可提供显式 opt-in 默认 helper；type owner 仍是格式和语义 authority。

配置 bytes 是内容 authority，Document 是按需 typed snapshot。package-backed 与 Host-owned records 可同一查询，但物理 owner 保持不同；编辑 package record 先 fork。Provider origin 由 Host 根据当前 exact loaded contribution 归因，Provider 不能自报。

### 6.2 Artifact

Provider 返回只读流式 `ArtifactOutput`；Host internal Artifact storage 负责 ingest、kind/digest、atomic publish 后才产生 `ArtifactRef`。Provider 不取得 `ArtifactManager`。

Run admission 冻结 Q 内 refs。Generated hydration 将 Artifact 变为只读 run handle、stream 或受控路径派生字段；插件不得通过通用服务打开 Q 外 Artifact。43284 当前 build-time `.incbin` KO 保持现状，未来 external KO 需另批批准。

## 7. Logging 与 native

`PluginContext.logger(name)` 继续返回原生 `org.apache.logging.log4j.Logger`。Host 绑定可信 plugin/module/run context；Logger name 或 callback ThreadContext 不能覆盖身份。`NativeLoggerBridge` 只把 caller-owned callback/FD 输入送入该 Logger。

SDK Maven artifact 以 Java library `api` 或 Maven compile-transitive dependency 发布固定 JNA 版本 `5.19.1`；插件只依赖 GhostLock SDK 即可编译 JNA binding。SDK 不新增 platform-runtime DSL、JNA capability、Advanced/JNA module 或 manifest 字段。Host/RunHost 同样依赖该 SDK/runtime；plugin module 的 parent classloader 提供 Host 侧唯一 `com.sun.jna` classes identity。Android Host target 用匹配版本配置 `jnidispatch` runtime artifact；未来 Desktop target 可适配自己的 Host packaging，当前不构成 Android 阻断。JNA 按 ordinary third-party notice 在 SDK/Host distribution 中集中记录一次，不建立 runtime inventory、SBOM 或 manifest notice system。标准 plugin package producer 只包含项目 outputs，不把 Maven dependencies fat-jar 进去；作者仍可选择打包或 relocate 自己的 JNA/native 支持，Host 不用全局 validator 拒绝。类重复、版本分歧或 loader 冲突由作出该选择的 plugin author 负责。

Host 对随包 native artifacts 负责 package validation、materialization，并通过 Host 持有的同版标准 JNA runtime 配置可用的 native search path；具体 Android artifact variant/path 是 Host build/runtime 细节，不进入 manifest 或 SDK absolute-path API。`nativeLibraries`/Gradle binding 只描述随包交付的 artifacts，不是可调用 library name allowlist。逐文件 SHA、target、ELF facts 与已声明 private `DT_NEEDED` closure 检验随包 bytes/声明完整性；它们不限制 plugin 使用平台或系统库，也不约束 plugin 内 JNA/JNI/FFI。Host 不调用 plugin 的 `Native.load`，不 bind symbol、不持有或返回 Pointer/native reference；plugin binding、Structure/Callback 和业务 DSO 由 plugin/module owner 管理。

可信 plugin 可通过 JNA、external/native method、`System.loadLibrary`/`System.load`、bootstrap/dlopen 或其它 FFI 调用库；Host 提供的是 packaged artifact 的构建/验证/物化与标准搜索路径支持，不是 sandbox。相同进程内的 Operation、Extension Point、Service、Plugin group 与 Generated SPI 可按各自合同传递 `Pointer`、`Memory`、`Structure`、`Callback`、binding 或 native references。只有跨进程/RPC 边界本身不能直接传对象引用；需要跨越时由该 transport 使用其可承载的表示，不因此推出全局 native-type 禁令。

## 8. Bounded Session 与失败边界

Host 的 bounded Session 仍可使用 `Starting -> Running -> Cleaning -> Finished` 描述物理生命周期，但该状态机是 Host internal，不是 SDK result model。当前默认一 active attempt 对应一 worker、一 Session 和一 root call；不是永久架构恒等式。

Operation 内负责 Payload、Finish、stop、decision 和领域 cleanup，并返回 `OperationOutcome<R>`。其后 Host 关闭 logging producer、decoder、service、workspace、file/PluginSet lease 等 runtime owner；关闭失败只记录日志/诊断，不生成 `RunCleanupFact`、逐 owner verdict 或新的 Operation outcome。

Host 失联时，目标 worker 自行检测、触发保守 Stop、执行可达的插件领域 cleanup 并退出。本文不设计 Host 恢复旧 Session、重连/replay、外部脚本、外部 death owner、slot fence 或强杀系统。Desktop/Windows 实现属于远期 TODO，不阻断 Android。

## 9. A/B/C 开发者流程

### 9.1 A / 43499

参数 UI、source selection 与 Host Payload/Finish 生成一个完整 Q。Generated SPI 水合 Profile Document 和 Artifact handles。Host SDK/runtime 提供统一 JNA class identity；Host 验证并物化声明的 packaged native artifacts，将它们接入标准 JNA native search path 后再加载 plugin modules。插件 Kotlin/JNA 可 `Native.load(logicalName, Binding::class.java)` 加载 package binding；trusted plugin 也可使用自己的 JNA/JNI/FFI 或平台库。Host 不检查未声明的调用名或最终 resolved bytes；实际 linker/symbol/version error 沿既有 Operation failure 处理。

### 9.2 B / Provider

Host 打开一个 source session；同一实例持有 Compose state 和 `produce()`。Provider 通过 generated typed client 调无 UI Tool，返回 Document 或 ArtifactOutput。Document 交 type owner repository；ArtifactOutput 交 Host ingest。原子发布成功前不得得到可运行 ref；late/cancelled/wrong-kind/failed 结果零发布。

### 9.3 C / Custom

Lua/JavaScript/WebUI 读取 Advanced operation catalog，把脚本值转换成 dynamic value，并通过 registry-mediated invoker 调用。owner/type/domain/frozen-ref/publication guard 在 provider/native 前执行。私有 helper、反射与直接 Dispatcher 不可达；同进程 typed operation 或 local service 可按定义携带 native references。直接 attack-root call 只返回 OperationOutcome，不创建 AttackRun。

## 10. 迁移与批次

1. 就地更新本 change、SDK exact design、Host 直接消费者 specs 与目标 UML；记录2026-12-06批准，implementation 保持 `NOT_RUN`。
2. 先删除无 production consumer 的 Consumer、aggregate content identity、cleanup facts 和 public Host SPI；不写 adapter。
3. 重建 typed Public Core + Generated SPI，先闭环一个无 UI Tool Operation。
4. 完成真实 43499 AttackDefinition：PINNED/import profile、完整 Q、native、stop/decision、Payload/Finish、领域 cleanup、运行弹窗与 Host outer retry。
5. 完成 Extractor Provider + repository/Artifact 发布闭环。
6. 最后实现 C 的 Dynamic Advanced；所有调用仍经 Registry。
7. Android prerequisites、适用门及真机证据完成后才原子 cutover Diagnose；Desktop 仍是后续，不作为 Android gate。

不恢复旧 v2 compatibility、万能 Consumer、Host typed JSON、通用 UI RPC、cleanup ledger、reconnect/recovery、worker pool 或跨 Session native state。

## 11. Fitness functions

- API dump：Public Core 不出现 `OperationValue|Dispatcher|Registry|Binder|RunResources|Fact|Cleanup|Rpc|Aidl|Krpc|StorageStage|FrozenSnapshot`。
- source/schema/UML：`semanticContentRoot` 和 aggregate exact-content identity 零引用；`files[].sha256` 只用于 integrity。
- manifest/API：`ghostlock.consumer` 与 `Consumer*` 零公共合同，Host 只装配 AttackDefinition。
- Q fixture：parameters、Configuration/Artifact refs、Payload、Finish 只存在于 Q；generated collector 与递归 refs 相等；无第二 ref list/envelope。
- cleanup injection：已收到的 `OperationOutcome<R>` 在 logger/file/decoder/service close failure 下保持不变；仅记录 Host diagnostic。
- Provider：无 raw storage/catalog/ArtifactManager；late/warning-rejected/partial-artifact/commit-failed 均零发布。
- Custom：公开 Operation 全经 Registry；reflection/private helper/direct dispatcher/unfrozen ref/wrong domain 均拒绝；direct attack call 不创建 AttackRun。
- Artifact：Q 内 ref 可 generated-hydrate 为只读 handle；Q 外 ref 不可打开；不新增通用 attack artifact service。
- UI：参数、modal、progress 与 Continue/Stop 可见；Composition 不拥有 worker suspension 或 AttackRun。
- native：SDK Maven artifact 以 `api`/compile-transitive 提供固定 JNA 版本；Android Host target 用相同版本提供 JNA classes 与 `jnidispatch`，parent classloader 向 plugin modules 提供共享 `com.sun.jna` identity。默认 package 不 fat-jar Maven dependencies，但没有禁止 plugin 自带或 relocated JNA/native types 的全局 guard。Host 验证、物化已声明 native artifacts 并配置标准 JNA search path；plugin/同进程 group 可使用和传递 JNA/JNI/FFI 类型与引用，Host 不 load/bind plugin binding、不持有 pointers。只有 RPC 跨进程边界不能直传对象引用。v1 APK/Host JNA isolation verifier 是 deprecated residue/to-remove，不列为 v2 acceptance。
- Host-loss Android gate：worker 检测失联、保守 Stop、插件 cleanup、自退出须获实际 instrumentation/真机证据；设计和主机测试不得声称通过。

## 12. 仍待实现细化的未知

- `AttackDefinition`、stop/decision/progress 和 generated SPI 的最终 Kotlin 包名/签名；职责已定，命名不重开 owner。
- Configuration 默认 helper 的具体 opt-in 形状；custom repository owner 边界已定。
- Android worker 检测 Host 失联并自行退出的实际 carrier 映射与设备证据。
- Desktop/Windows carrier、UI-worker tool 和长期 Session 仅作远期 TODO，不进入当前 Android 实施范围。
