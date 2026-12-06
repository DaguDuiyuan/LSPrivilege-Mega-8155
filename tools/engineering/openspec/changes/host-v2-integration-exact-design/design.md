# Host v2 replacement design：消费收缩后的 SDK

<a id="host-h6-exact-slice"></a>

## 0. Authority 与状态

本文直接消费 [plugin-architecture](../plugin-architecture/design.md#p-backend-x-002-decision-06) 与 `plugin-sdk-v2-exact-design`。2026-12-06 用户认可 SDK 收缩；该裁定取代本文中仍冲突的 Consumer、public Host SPI、aggregate exact-content identity、RunCleanupFact/cleanup cohort、Host recovery/slot fence、external death owner、force-kill 和 Desktop gate。

历史 H1–H5 与2026-12-04 logging RPC 是实现资产，不是新 SDK contract。production 仍为 `diagnostic-v1`；本设计、Android run wiring、Host-loss 行为及真机均 `NOT_RUN`。本批不修改生产/测试/Gradle code，也不触及当前 3B-3 implementation。

## 1. 可复用 Host 资产

- installed directories、selection/disabled state、fixed PluginSet、module/dependency/loaders；
- ExtensionArea、ServiceContainer、PersistentState；
- KMP Compose Host shell、UI session/generation ownership、MessageRegistry；
- physical configuration/artifact storage、staging、digest、atomic commit、package projection；
- Operation admission/runtime、workspace、verified native artifacts 与 Host-internal JNA search-path setup；
- Host-internal Log4j/logging RPC。

复用时必须隐藏其 internal API，不保留旧 public Registry/Dispatcher/Binder/RunResources/storage/cleanup facts。

## 2. Host task 与 AttackDefinition

Host 从 ordinary extension point 取得 `AttackDefinition<Q,R>`，组合 typed parameter/domain/modal UI。Host owns：

- task navigation/shell；
- generated source slots、existing/import/Provider flow；
- Payload/Finish editor state；
- unified Run admission；
- AttackRun、outer retry、bounded Session、product terminal；
- decision shell、progress projection。

Plugin UI 不拥有 full run page、worker、Session、transport 或 terminal。Tool 无 UI。Provider 由 generated slot type/kind/domain 匹配，不由 AttackDefinition 枚举。

## 3. One complete Q

Run 前 Host 完成 repository/Artifact publication，并将 file-bearing Payload/Finish selection ingest 成 ArtifactRef。随后调用 typed request factory 一次：

```text
completed slot refs + parameters + Payload + Finish -> Q
```

同一 Generated SPI binding 一次 validate/encode/ref collect/freeze。Host 不保留 Q-external Payload/Finish、副本 ref list、ConsumerLaunch 或 ProductInvocationEnvelope。worker 用同一 binding verify/hydrate，然后调用普通 `method(Q): OperationOutcome<R>`。

Custom/direct caller 通过 Registry 调同一 Operation，也必须提供完整 Q；Host 不为该 call 建 AttackRun。

## 4. Generated SPI 与 Host internal runtime

Generated SPI 提供 JVM-public descriptor/codec/typed client/dynamic adapter/ref collector/guard/hydration/dispatcher，但作者不实现这些接口。Host internal 提供：

- Registry 与 dispatcher wiring；
- dynamic/wire value；
- frozen Configuration/Artifact cache；
- physical workspace/PFD/files/plugin directory retention；
- stop/decision/progress transport adapter；
- worker/Session/AttackRun lifecycle；
- logging RPC/barrier；
- physical cleanup/diagnostics。

Configuration 预解码和 Artifact read-only handle hydration 在 Operation service/native 构造前完成。Host 不向 author code提供 RunResources、ArtifactManager 或 live catalog。

Materializer 输出进入 one-shot worker 内的 Host-internal native preparation。APK 与 Host runtime 不含 JNA class/dependency；插件自带 JNA。只有一次 attempt/frozen set 对应且设置属性后必退出的 worker process 才能在任何 plugin/JNA class load 前设置 `jna.library.path`；App、长寿命 Host、可复用 RunHost 不得修改该进程属性。此步骤先于 `PluginModuleRuntime` 及任何插件 class、service、operation 构造。

设置属性前，worker 只做对 packaged entries 的 preparation 检查：本 frozen closure 中 packaged logicalName/SONAME 不得歧义；materialized entry 存在且逐文件 SHA、target、ELF facts 匹配；声明的 package-private native dependency closure 完整。非平台 `DT_NEEDED` 私有依赖必须由同 target packaged closure 唯一提供并可在 preferred dirs 中解析，否则拒绝。此处检查随包 payload/声明，`nativeLibraries`/Gradle binding 不是插件可调用 native name allowlist，也不保证稍后 JNA 最终 resolved bytes 与 packaged SHA 相同。随后 adapter 调用 `System.setProperty("jna.library.path", exactMaterializedDirsJoinedByFilePathSeparator)`，目录只来自本次 actual frozen closure 中已验证 packaged native entries；标准 JNA 优先搜索这些 all-name dirs，随后仍可按正常算法搜索 platform/system、Android `System.loadLibrary` fallback 或 classpath resource。plugin call 未列入 manifest 的 platform/system/classpath name 不在 preparation 阶段拒绝。插件提供的 JNA `NativeLibrary` 在每次未缓存的首次 lookup 读取该属性；设置属性不验证最终 linker/symbol/version 成功。若 packaged main 失败但标准 JNA fallback 成功则按标准行为继续；若最终失败沿现有 Operation failure 处理。Host 不追踪/证明 resolved file，不 post-load 检查、不 load binding、不绑定 symbol、不返回/保存 pointer。worker attempt 结束后进程必须退出，不 restore/reuse property，不承诺 DSO unload。JNA 属性读取见 [NativeLibrary.java](https://github.com/java-native-access/jna/blob/5.19.1/src/com/sun/jna/NativeLibrary.java)、插件入口见 [Native.load(String, Class)](https://github.com/java-native-access/jna/blob/5.19.1/src/com/sun/jna/Native.java) 与 [Android System.loadLibrary](https://developer.android.com/reference/java/lang/System#loadLibrary(java.lang.String))。

## 5. Operation outcome 与 cleanup

Operation 内部编排 core、Continue/Stop、Payload、Finish 和 plugin domain cleanup，并自行返回 `OperationOutcome<R>`。不增加 AttackResult/projector/AttackExecutionFacts。

Host 收到合法 outcome 后，将它作为该调用的业务观察。之后关闭 logger producer、services、decoders、workspace、files 与 PluginSet owners；所有 close 都 best-effort 并写 diagnostic。删除：

- `RunCleanupFact`；
- cleanup owner id/list；
- cleanup wire/RPC/assertion；
- `PluginRunVerdict`；
- cleanup success cohort/product rewrite。

任何 Host close failure 都不得改变已收到的 outcome。若 transport/process loss 发生在结果到达前，Host 只可记录 UNKNOWN，不从日志/progress/exit code补造结果。

## 6. Stop、decision、progress

Host internal transport 将 cancel/decision/progress 映射为 SDK 高层 entry：

- StopToken：插件在安全点观察；
- DecisionPort：Continue/Stop；dismiss、deadline、UI 不可用、Host loss均 Stop；
- ProgressSink：仅 UI projection。

这些不是第二 Operation 参数。kotlinx-rpc/AIDL message、correlation/cancellation shape不进入 SDK，也不在本文冻结具体 wire。

## 7. Configuration 与 Artifact consumer boundary

Host physical configuration library owns directories、picker、stage、digest、revision CAS、catalog transaction、atomic publish 和 corruption isolation。Type owner repository owns bytes↔Document、validation、CRUD、import/export、edit/fork、selection 与 metadata semantics，并只见 high-level namespaced port。

Provider 返回 Document 或 ArtifactOutput：

- Document -> type owner repository -> Host physical commit -> ConfigurationRef；
- ArtifactOutput -> Host internal ingest -> ArtifactRef。

Provider 不见 raw storage/catalog/ArtifactManager。Run 只消费已发布 refs。Generated hydration 将 ArtifactRef变成 read-only handle/stream/controlled path；不增加 general attack artifact service。

## 8. Identity

Host 保留 plugin id/version/target、module/extension logical identity、fixed PluginSet 与 retained installed-directory owner。删除 aggregate `semanticContentRoot`、ExactPackageObject 及其 selection/order/state/retention/RPC/carrier传播。

每个 `files[].sha256` 仍用于 installer 和 workspace materialization integrity；它不是 Plugin/Run identity，也不聚合成替代 hash。

## 9. Bounded Session 与 Host loss

Host internal bounded Session 可保留 `Starting -> Running -> Cleaning -> Finished` 作为物理 owner lifecycle，但它不输出 cleanup facts/verdict，也不改写 OperationOutcome。当前实现可以一 attempt 一 worker/Session/root，未来变化须由真实 caller重开设计。

Android 目标：worker 本地检测 Host loss，resolve pending decision Stop，触发可达的 plugin safe stop/domain cleanup，然后退出。本文不设计：

- recovered Host adoption/resume/reconcile/replay；
- restart admission slot fence；
- external death observer/script；
- force-kill system；
- Desktop/Windows carrier。

Desktop 仅 TODO，不阻断 Android。真实 Host-loss 行为必须由适用 instrumentation/真机证据证明。

## 10. A/B/C Host walkthrough

### A / 43499

Host source flow得到 Profile ref；参数/Host Payload/Finish生成Q；Generated SPI预解码Document、水合Artifact handles。plugin JNA执行，Stop/Decision/Progress走高层 entry；Operation完成领域cleanup并返回Outcome。Host outer retry/terminal保留Outcome，runtime close failure只记诊断。

### B / Extractor Provider

Host打开一个source session；Provider通过typed client调用Tool；Document交repository，ArtifactOutput交Host ingest。late/cancel/wrong-type/warning reject/commit failure均不改变slot。

### C / Custom

Host只提供 Advanced catalog + registry-mediated invoker。Dynamic call执行generated guards。reflection/direct Dispatcher/private helper/Host native path不可达。Direct attack call无AttackRun。

## 11. Production cutover 与验证

先删除无 production consumer 的旧 v2 API/identity/cleanup/public SPI，再实现 Core+Generated SPI、真实43499、Provider、Custom。Android carrier与真机通过后才原子迁移 Diagnose，并同批删除 v1 production authority；在此之前 `diagnostic-v1` 保持唯一 production path。

Host consumer fitness functions：

- public API forbidden type scan；
- no `ghostlock.consumer` / `semanticContentRoot` / RunCleanupFact in target schema/API/wire；
- one-Q/no-envelope/no-second-ref-list fixture；
- close failure does not change received outcome；
- Provider cannot reach storage/ArtifactManager；
- Custom cannot bypass Registry；
- UI receives progress/Continue-Stop without worker control；
- Artifact hydration yields read-only handle rather than only unchecked path；
- Android Host-loss behavior remains `NOT_RUN` until actual device evidence。

## 12. Open implementation details

- final Kotlin/package signatures for AttackDefinition, Generated SPI and high-level entries；
- exact high-level configuration library port/default helper；
- Android Host-loss detection and self-exit mapping；
- Desktop/Windows carrier and future UI-worker tools remain deferred。
