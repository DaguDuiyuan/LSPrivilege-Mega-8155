# SDK v2 exact design：typed proxy、AttackSession、Resource 与 Container

<a id="sdk-v2-exact-design"></a>

## 0. Authority 与状态

本设计细化 [P-BACKEND-X-002/决策06](../plugin-architecture/design.md#p-backend-x-002-decision-06)，模式为 **CDA EVOLUTION**。它是公开 SDK class/interface、生成合同、manifest 和插件开发体验的唯一 current authority；Host 物理实现只在 host-v2-integration-exact-design 细化。

2026-12-13 用户确认本文方向。当前源码/API dump 仍含 OperationClient、public state/service、ProviderSlot 前身和旧 runtime machinery；这些只表示未完成实现，不反向约束目标。除已删除 v1 Diagnose 模块外，本文全部实现与运行证据均 NOT_RUN。

## 1. 最小公开类型

### 1.1 plugin-devel:api

| 类型 | 唯一职责 |
|---|---|
| @Operation | 标记单函数或整类 Operation 合同/实现。 |
| @ExtensionPoint | 标记普通接口为 SINGLE/MULTIPLE EP。 |
| @Contribution | 标记普通实现或显式实例工厂。 |
| PluginContext | 提供普通插件能力；不含 Container。 |
| Operations | 按 caller/domain binding 返回 typed proxy。 |
| Extensions | 解析 single/all ordinary contributions。 |
| OperationRef<Q,R> | 生成的稳定 Operation 引用。 |
| OperationOutcome<R> | Operation 的业务终态；Host cleanup 不改写。 |
| RunInfrastructureFailure | Container 未能交付业务终态时报告给 session/UI 的基础设施事实，不是 R 或 OperationOutcome。 |
| PluginInstallationRef | 精确引用一个已安装插件版本。 |
| ContributionRef | 精确引用一个 contribution。 |
| PluginProxy | Custom/高级调用者面向精确安装版本的代理组。 |
| AttackDefinition<Q,R> | Host 全局 Attack EP contribution。 |
| AttackSession<Q,R> | core preparation、Q、Container 编排和最终 R callback。 |
| AttackInputException | 可修正的 preparation 输入错误。 |
| Container | Host 绑定的 RunHost 执行工具。 |
| ResourceRef<T> / ResourceType<T> | typed indexed resource 身份与类型。 |
| ResourceCodec<T> | 非默认格式的可选 codec contribution。 |
| ResourceLibrary | typed resource query/CRUD/import/copy。 |
| ArtifactRef / ArtifactStore | 大文件 ingest/open/materialize。 |
| PluginStorage | scoped FileSystem 与 install/data/cache。 |
| PluginFiles | 读取 manifest 声明的包内文件。 |
| NativeLoggerBridge | native callback/fd 到插件 Log4j2 Logger。 |

目标 PluginContext：

~~~kotlin
interface PluginContext {
    val operations: Operations
    val extensions: Extensions
    val resourceLibrary: ResourceLibrary
    val artifacts: ArtifactStore
    val storage: PluginStorage
    val files: PluginFiles
    val settings: DataStore<Preferences>
    val logger: Logger
}
~~~

settings 是 Host scoped 的便捷入口，不是唯一持久化方式。插件可以用 storage 自行建立 JSON、Room、DataStore 或其他数据库。

### 1.2 plugin-devel:ui-api

| 类型 | 唯一职责 |
|---|---|
| LocalPluginContext | Host 在插件 Compose 树注入同一 Context。 |
| AttackUiProfile<Q,R> | 一套可切换的 preparation UI 与 runtime overlay。 |
| AttackUiScope<Q,R> | 暴露 core state、运行请求、业务 outcome 与基础设施失败观察，不暴露 worker/native 直跑入口。 |
| ResourceProvider<T> | 按需 UI 完成后输出普通 T。 |
| ResourceProviderScope<T> | publish(T)；不保存、不索引、不选择。 |
| ResourceSelector<T> | 组合 existing/import/providers，保存 T 并返回 ResourceRef。 |

不存在全局 PluginUi、ProviderContribution、Provider registry 或 nested ExtensionArea。Tool 默认无 UI；需要界面时以独立具名 EP contribution 获得入口。

### 1.3 Generated SPI

KSP/Gradle 生成 GeneratedPluginModule、contract/shape descriptor、typed proxy、dispatcher、instance/factory binding、Resource descriptor、Compose/Fluent accessor 与 contracts.jar。作者不手写这些类型。Generated SPI 是 Host/loader 消费面，不是普通插件开发 API。

## 2. Operation 声明、实例与代理

### 2.1 支持形态

@Operation 可以作用于顶层函数、普通类实例成员、Kotlin object/companion、@JvmStatic/Java static，也可以把整个 class/interface 作为合同。普通与 suspend 函数保持原形；生成层不得统一包装成 Call 或强迫 caller 染色。

普通类实例必须有明确来源：

~~~kotlin
@Contribution
class Backend43499Operations(
    private val context: PluginContext,
)
~~~

或者由 @Contribution factory 绑定插件已有实例。Host 自动构造只使用该 contribution 声明允许的 SDK 参数；仅给某个成员加 @Operation 不得触发隐式无参反射构造。static/object/companion 无实例装配。

### 2.2 调用

~~~kotlin
val extractor = context.operations.resolve<ExtractorOperations>()
val document = extractor.extract(request)
~~~

普通 caller 不知道插件版本。Host 在准备期先建立 isolation domain，根为用户选定的精确 Attack contribution/installation 与 Host domain ID；然后解析并激活该 caller 的 Operation/Extension bindings，之后才创建 AttackSession 与 Provider UI。没有 binding 或有歧义时，activation 失败并由 Host 报告；不把搜索/选择/错误处理交给每个插件。运行开始时只冻结已激活 binding 集合，不再临时搜索或按加载顺序解析。

Custom 可以列出已启用安装版本，以 PluginInstallationRef 获取精确 PluginProxy，再调用其公开 Operation。它不通过反射后门访问未发布实现。

### 2.3 合同与兼容

contract class/interface 是唯一权威；descriptor 与 contracts.jar 从它生成，不手写第二份合同。contract identity 来自声明处显式的稳定 contract ID（未显式声明时由生成器基于声明的 module/package/owner/name 形成稳定默认 ID）；插件版本号不参与兼容推断。

Canonical shape 是方法签名集合的规范化表示：对可见方法按稳定 dispatch key 排序；每项包含 Kotlin 可见名、JVM 名、普通或 suspend、参数和返回类型的 canonical type name、以及 static/object/companion/instance 形态。单函数 contract 只含该函数；whole-class contract 含其公开合同方法集合。dispatch key 由 contract ID、Kotlin 可见名、JVM 名及擦除后的 JVM descriptor 生成，重载因此可区分。形状相同则合并；相同 ID 不同形状冲突。OperationRef 指向生成的 contract ID + dispatch key；代理直接按该身份分派，不按反射顺序或插件加载顺序选择实现。

生成代理保留原方法签名（包括普通/suspend）；代理的入口只查当前 caller/domain 已激活的 binding，再将调用交给对应 dispatcher。方法集合增加或签名变化会改变 whole-class shape；需要增加功能时使用新的单函数 contract。作者可在不改签名时显式更换 contract ID 以表示不兼容语义。

合同工件可来自本地 JAR、任意 Maven repository、源码 included build 或 .glplugin.zip 提取，不要求 Maven Central，也不要求复制依赖插件全部源码。

## 3. Extension Point 与 contribution

EP 是带 @ExtensionPoint(cardinality) 的普通接口，contribution 是带统一 @Contribution 的普通实现/工厂。ExtensionArea 保持平坦；“Attack 拥有 Provider EP”表示 contract/identity 所有权，不产生 child registry。

SINGLE 的多个有效实现是 Host activation conflict；MULTIPLE 返回当前 caller/domain 所有有效 contributions。不同 caller 可在同一 isolation domain 将相同 contract 绑定到不同实现。extension object 使用普通对象/Compose 生命周期；SDK 不添加统一 close/fact/verdict。

## 4. AttackDefinition、AttackSession 与 UI

目标合同：

~~~kotlin
@ExtensionPoint(cardinality = MULTIPLE)
interface AttackDefinition<Q : Any, R : Any> {
    val operation: OperationRef<Q, R>
    fun open(context: PluginContext): AttackSession<Q, R>
}

interface AttackSession<Q : Any, R : Any> {
    fun getQ(): Q
    suspend fun execute(container: Container): OperationOutcome<R>
    fun onResult(outcome: OperationOutcome<R>)
}
~~~

`execute` returns `OperationOutcome<R>` only when business execution returns one; an infrastructure interruption escapes as `RunInfrastructureFailure` and is observed separately by the Host-owned run/UI observation surface. The Host never manufactures a business outcome to fill that gap.

AttackDefinition 提供稳定 attack identity、root Operation 和 session factory。AttackSession 是 core preparation owner；UI profile 只读取/修改 core 声明的状态，不另建 Q authority。Host 只列 Attack contributions、完成 domain activation、创建 session、呈现插件提供或明确选用的 UI profile/最简 Host 模板、提供统一运行按钮并在运行前绑定 Container。

getQ() 返回一个完整 Q；可修正错误抛 AttackInputException，Host 保持 preparation page。Payload/Finish 属于 Q 并传入 Operation。execute(container) 默认模板可调用 root Operation，但 core 可编排多个 Operation、内部重试或用户确认。onResult 只接收最终 outcome；进度/交互由插件 UI/日志或将来按需 transport 能力表达，不把 R 重新解释成过程状态。

UI profile 可多实现并由用户选择；切换 UI 关闭 UI-local state，但不重建 AttackSession/core preparation。没有 profile 时 Host 可以使用插件显式选择的最简模板（例如日志终端），不得隐式创建一套有控制流含义的默认 UI。

## 5. Container 与执行边界

Container 不在 PluginContext。Host 在用户点击统一运行按钮后，按应用全局执行域设置绑定 App UID 或 Shizuku shell Container，再调用 AttackSession.execute(container)。插件不能从普通 UI context 提前取得物理执行入口。

首版 Container 最小合同：

~~~kotlin
suspend fun <Q : Any, R : Any> execute(
    operation: OperationRef<Q, R>,
    request: Q,
): OperationOutcome<R>
~~~

Container 复用现有 RunHost 的 PFD/private workspace/bind/prepare/start/stop/close/destroy/death physical lifecycle，但不公开 AIDL、PFD、workspace 或 carrier DTO。收到 OperationOutcome<R> 才是业务完成；worker panic/death、transport interruption 等无法交付结果时，Container 以独立 RunInfrastructureFailure 结束基础设施调用，Host 释放 run 占用并将该观察事实提供给 AttackSession/UI。它不转换成 R 或 OperationOutcome。协程取消发送 cooperative stop；Operation 自行清理并退出。Host 不默认强杀，不定义 OperationControl，也不要求每个攻击实现 KRPC 双向控制。Desktop 与高级 decision transport 均远期。

## 6. Provider、Resource 与 Artifact

Attack core 可定义具体 Provider EP：

~~~kotlin
@ExtensionPoint(cardinality = MULTIPLE)
interface Backend43499ProfileProvider : ResourceProvider<ProfileDocument>
~~~

Extractor 只实现该接口并在按需 UI 完成后 publish(document)。ResourceSelector<ProfileDocument> 按需列出 Host built-in existing/import 与当前 caller/domain 已绑定的 Provider contributions；它调用 Provider，收到 T 后执行 ResourceLibrary.create(T)，只有持久化成功才把 ResourceRef<T> 交给 AttackSession。失败、取消、UI 切换后的迟到结果均不更新当前选择。

Provider 不依赖保存插件、不知道目录/数据库/codec/CRUD。每个 ResourceType 有 SDK/KSP 默认 codec；ResourceCodec<T> contribution 可按当前 caller/domain 为该 type 覆盖默认 codec。Host 以 `(ResourceType, domain, caller)` 解析并冻结唯一有效 codec：没有显式覆盖时用默认 codec；有一个已绑定覆盖时用它；多个未消歧覆盖是 activation conflict，不按插件加载顺序择一。Host 物理实现控制目录、事务和索引，type owner 控制类型/validation/editor 语义。

包内 data-only、用户导入与现场提取进入同一 Library 查询视图；包内资源只读，编辑时复制到用户库。用户资源按 plugin group 保留，插件升级/并存不覆盖它们。自动选择由 attack/core 直接调用 Library query 实现，不新增 selector extension。

KO、boot.img 等走 ArtifactStore.ingest/ArtifactRef；不强迫转换为 ByteArray 或 Document。Editor 可经 PluginStorage 编辑普通文件，也可调用 Library 更新 indexed resource；SDK 不造 VFS。Exporter 远期。

## 7. Compose、i18n、logging 与 native

ui-api 提供标准 Compose Multiplatform UI/Foundation/Resources；Host 在 UI 根提供 LocalPluginContext、标准 Lifecycle/ViewModel/SavedState owners、theme/window/locale 与 resource reader。共享 classloader 只固定 Host 实际提供的包，不以整个 androidx.* 禁止插件私有库。

Fluent/fluent-kt 是推荐且可传递提供的 i18n 方案；generated Messages 像 R 一样直接调用，Host 负责 locale 与 FTL 定位。插件可不用 Fluent。worker Operation 默认返回 typed R/exception 并写日志，不需要 UI 文案。

插件直接使用 Log4j2 Logger；worker RPC appender 将事件重投到 App Log4j2，native callback/fd 经 NativeLoggerBridge 进入插件 native logger。flush barrier 是日志基础设施，不进入 Operation result。writer/post-processing 远期。

Host/SDK 可提供统一 JNA runtime 与 jnidispatch 并配置当前 target 的 native search directories；插件仍可自带/relocate JNA、使用 JNI/System.load/其他 FFI。同进程合同可传 native 引用；RPC 只受物理不可序列化限制。Host 不绑定插件 symbols。

## 8. Manifest、包与安装

.glplugin.zip 是普通可编辑 ZIP：

~~~text
group/
└── plugins/
    ├── core/plugin.conf
    ├── extractor/plugin.conf
    └── data/plugin.conf
~~~

group 只负责一次分发/组合；每个 plugin 有独立 plugin.conf、payload、安装版本和启用状态，可单独安装/升级并多版本并存。HOCON 是作者 manifest 格式；Gradle DSL 生成可推导字段，parsed object 按随 API 发布的 schema 验证。manifest 引用是该 plugin payload 唯一权威，目录约定只提供默认值。

files[] 每项包含 path、usage 和可选 `kind`（file/directory，缺省 file），可带 target 条件与可选 sha256；sha 缺省/空值不检查。target 条件限定该条目在什么 platform/architecture 可被 Host 当作相应用途使用；安装仍保留包内全部 ABI。标准 usage 至少为 `code`、`contract`、`module-registration`、`native-search`、`resource`、`i18n`、`data`；其最低语义由 SDK manifest spec 定义。unknown usage 原样保留并交由插件读取，Host 不因不认识而拒绝。JAR/DEX/multidex 都可；AAR 只在构建期展开；native-search 条目将目录加入插件自己的搜索路径；错误架构执行时按普通库加载异常失败。

dependencies 使用完整 `(groupId, pluginId)` 坐标，依赖版本由 Host 对具体 caller/domain 建立的 binding 选择；manifest 不承载复杂版本范围。声明依赖只表达所需插件坐标，不复制另一插件源码或将插件版本号解释为 contract 兼容版本。

安装目录按 group/plugin/version 隔离，是事实 authority；每个插件目录内使用 `plugin.conf`，组内示例路径为 `plugins/<plugin>/plugin.conf`，安装后示例路径为 `groups/<groupId>/plugins/<pluginId>/<versionCode>/plugin.conf`，而组目录不提供共同 manifest。Registry 是持久化、可重建缓存。全局启用与 domain 启用分开保存，两者都为真才参与解析。builtin 与外部导入只在初始来源不同，均走同一 installer/runtime。PluginStorage 只提供插件 scoped 的安装文件读取及插件自身 data/cache；ResourceLibrary 的用户资源按 group 归属，两者不是同一个存储范围。

## 9. 开发者纵向流程

### 9.1 43499 core

开发者定义 Q/R、root Operation、AttackDefinition/Session、Provider EP 和至少一个 UI profile，或显式选择 Host 最简模板；native 源码随插件工程构建，产出的 SO 由 package plugin 收入 files/native-search 目录。运行时 getQ() 组合 CPU、尝试次数、ResourceRef、Payload 和 Finish，Host 绑定 Container 后由 session 调用 Operation。

### 9.2 Extractor Provider

开发者依赖 43499 的 contract artifact，实现 ProfileProvider 与 Compose 输入页；用 typed Extractor proxy 处理 boot.img，最后 publish ProfileDocument。无需实现保存、CRUD、选择器、OperationClient、Service 或 Host SPI。

### 9.3 Custom

普通脚本使用 contract 自动解析的 typed/dynamic Operation 入口；需要精确版本时显式选择 PluginInstallationRef/PluginProxy。只可到达已发布 Operation，但可以一步深入调用后端公开的 native/JNA 方法。

## 10. 迁移与删除

首批整体替换：

- OperationClient/OperationExecutor/OperationCatalog → typed proxy/Operations；
- public ServiceKey/Scope/Container 与 service manifest → ordinary contribution/factory + generated instance binding；
- PluginStateComponent/PersistentStateStore → scoped DataStore + PluginStorage；
- ProviderSlot/configuration session/repository 复杂链 → ResourceProvider/ResourceSelector/ResourceLibrary；
- Consumer/global Source/BackendSpec/Flow → AttackDefinition/Session/root Operation；
- SDK-wide interaction lane → 首版无强制控制协议，真实需求到来再基于 transport 设计；
- RunCleanupFact/cleanup verdict → internal log only；
- semanticContentRoot/aggregate ZIP identity → optional per-file integrity；
- Diagnose special loader/projection → ordinary future v2 contribution。

不迁移白盒/黑盒旧测试；按新合同重写。旧实现只有在仍被当前工作树构建引用时可暂留为迁移事实，但不得进入 target schema/API 或兼容层。

## 11. 作者自检调用链

具体输入：A301SO 用户选择 43499，CPU=4、尝试次数=20，进入“加载配置”，选择 Boot Image Extractor，选一个 boot.img 并启用完整分析。

1. Host 以用户选定的精确 43499 Attack contribution/installation 与 Host domain ID 建立 isolation domain，先解析并激活该 caller 的 Operation/EP/ResourceCodec bindings，再创建唯一 AttackSession；graphical UI 只修改该 session core state。
2. ResourceSelector 解析 43499 Provider EP，创建 Extractor contribution；Provider 经 typed proxy 运行提取并 publish ProfileDocument。
3. Selector 调用 Library；只有 commit 成功才得到 ResourceRef<ProfileDocument> 并写回 session。若用户在提取中切换 Provider，旧 generation 结果即使完成也不更新 ref。
4. 用户点击 Host 运行；Host 先调用 getQ，得到含 CPU=4、tries=20、profileRef、Payload/Finish 的完整 Q。
5. Host 按全局设置绑定 Shizuku Container 并调用 session.execute；core 经 Container 执行 root Operation。UI 没有 Container，不能在 Compose 线程直跑 native。
6. worker 解析 Q 所需 ref/artifact，Operation 使用插件 JNA/native 并返回一个 outcome；Host cleanup 失败只记录日志。
7. outcome 分支：Container 把收到的 OperationOutcome<R> 交给 AttackSession.onResult，UI 展示插件给出的结果。无 outcome 分支：worker panic/退出或 transport 中断时，Container 报告 RunInfrastructureFailure，Host 释放本次 run 占用并把基础设施事实通知 AttackSession/UI 观察面；不得合成 R、OperationOutcome 或插件业务失败。已提交 profile 仍留在 Library。

该推演关闭了 Provider 保存 owner、Q authority 与执行入口三处易错交接；不证明实现、Android carrier 或设备行为。

## 12. Verification contracts

- API/schema forbidden scan 覆盖被删除 public 概念及 Container-in-PluginContext。
- KSP fixtures 覆盖函数/class、normal/suspend、static/object/companion、显式实例/factory 及 shape 冲突。
- binding fixtures 覆盖多版本、global+domain enable、per-caller 实现选择与 SINGLE 冲突。
- Resource fixtures 覆盖 commit-before-ref、取消/迟到、package copy-on-edit、artifact streaming 和无感 codec。
- failure/domain fixtures 覆盖 panic/no-outcome 不造业务结果、精确 Attack root activation、同一 ResourceType 多版本 codec 由 binding 选择，以及标准 usage 驱动 loader。
- Compose fixtures 使用标准 Compose UI test 验证 owners/resources/i18n、UI 切换保持 core state 和 Provider 嵌入。
- package fixtures 覆盖 HOCON/Gradle DSL、group 部分安装、独立升级、多版本、JAR/DEX/multidex、AAR 展开、native target/search 和 optional SHA。
- Android/设备验证按上层设计：App/Shizuku Container、cooperative stop、唯一 outcome、日志 RPC/barrier 及真实 43499 真机门。

## 13. Deferred

Desktop Container、高级 UI↔worker KRPC decision API、完整 Custom Lua/JS/WebUI、Exporter、在线插件仓库/签名与安全附加、发布后数据迁移、D8 单 JAR 工具、日志 writer/post-processing、最终 Host 插件管理/binding UI。除非进入对应批次，不在当前 API 预留强制抽象。
