# SDK-v2 replacement design：IntelliJ式底座与GhostLock业务合同修订

## 0. Authority

本设计展开[决策06](../plugin-architecture/design.md#p-backend-x-002-decision-06)。决策06原版和H1–H5已经过的批准只证明历史基线；2026-11-28跨批修订已完成作者自检、非作者critic并获用户明确认可。SDK-R1实施中发现source UI/产出桥接、package source身份及Host存储发布三个精确合同缺口。本次§9–§11修订待独立审查与用户认可；原批准不覆盖这些差异，在此之前不按修订合同继续受影响的SDK-R1实施，也不开放replacement production source。

2026-12-04 外部 API 评审及用户裁定存档见 [`docs/analysis/20261204-external-plugin-sdk-review.md`](../../../../../docs/analysis/20261204-external-plugin-sdk-review.md)。附件使用旧章节与 `Backend` 术语；存档记录可接受的开发者体验观察、旧状态意见及“非阻断继续 production，但首个真实 v2 插件与 ABI 冻结前须验收开发者体验”的裁定。该引用仅作沿革，不改变本设计合同、批准状态或任务范围。

2026-12-05纠正记录：48fdee75所引入的OperationControl、第二Operation参数、OperationOutcome<AttackExecutionFacts>、AttackExecutionFacts SDK模型及generic/product invocation重构未获批准，现由host-v2-integration-exact-design纠正取代。只恢复批准的每Session双向execute调用，继续使用既有单参数method(Q)、OperationRegistry/KSP、OperationOutcome与产品事实/terminal合同；该改动不批准生产实现。

旧版§4–§14曾精确定义`Backend`、`PreparationTool`、Host-owned typed JSON、Backend primary Operation和无`RunTransport`运行模型。用户纠正已实质取代这些合同，旧正文从现行authority移除，由Git历史和[取代矩阵](../plugin-architecture/design.md#cross-plan-supersession-audit)保留沿革。当前源码/API dump仍是实现事实，不代表长期兼容承诺。

**2026-12-05 上层authority与后继exact mapping**：本文件既有Source/Repository/Operation/KSP与H3–H5实现事实继续保留；不再作为现行目标的是`Consumer` bean、完整Consumer运行页、durable `RunAttempt STARTED`、worker terminal snapshot及重启reconcile。按后续纠正恢复的现行语义是每Session双向`execute(request, hostCommands): Flow<WorkerEvent>`调用。普通Plugin贡献`AttackDefinition`普通扩展，关联一个普通root Operation及其输入/UI贡献。该root的一次execution只有一个完整业务输入`Q`：插件参数、Configuration/Artifact refs、Payload与Finish都在Q内，由同一generated binder编码、收集引用、冻结与还原；Q外没有ProductInvocationEnvelope或隐藏RUN_SESSION执行capability。Custom直调同一Operation也提供完整Q并只获得`OperationOutcome`；只有Host接受AttackDefinition后创建的`AttackRun`才拥有overall rerun/stop、bounded RunHost Session、attempt history、cleanup安全收束与产品terminal。2026-12-05顶层authority已获Daybreak Blue独立critic PASS及用户批准；本次SDK/H6 exact mapping的非作者critic已完成，H6-EXACT-CRITIC-01/02均CLOSED、新增阻断0；用户于2026-12-05明确回复“认可 P-BACKEND-X-002/H6 exact mapping”，批准当前H6 exact mapping，包括既有Transport、协作Cancel/plugin cleanup、四态Session及cleanup disposition/cutoff。DecisionRequest插件侧入口与Cancel bridge仍是实施前置阻断/NOT_RUN；未授权或证明production source、Android/Shizuku/Desktop carrier、AVD、真机或设备cleanup行为。

## 1. 已实现且继续保留的底座

- Plugin是安装、启停、更新单位；main与Content Module是同一逻辑插件内部的descriptor fragment。
- required/optional dependency、target variant、dependency-first loader order和固定PluginSet继续有效。
- Extension Point/Extension、scoped Service、Persistent State、PluginContext、PluginPaths、MessageRegistry继续有效。
- 每个module拥有自己的code roots、native声明、resources、i18n和ClassLoader；插件Kotlin/JNA独占native mapping/load/call/close。
- `ghostlock.operationSurface`的显式annotated interface、KSP descriptor/dispatcher、RUN_SESSION同实现、domain与frozen-resource检查继续有效。
- 安装插件视为用户主动信任；首版保留完整性、兼容性、依赖和safe mode，不新增细粒度permission/grant框架。
- builtin与外部插件走同一安装后runtime路径；差异仅是seed、默认启用、可移除和更新来源策略。

这些机制可由H1/H2/H2.5/H5现有源码迁移复用，但旧业务bean和旧caller不能因此继续扩张。

## 2. 普通贡献、Host页面与Operation输入

Tool、Source/Middleware与AttackDefinition都是普通Plugin贡献，不是互斥Plugin种类。Host拥有统一任务shell、source picker、existing/import入口、AttackRun提交、Session状态与停止控制。AttackDefinition只关联领域输入/参数/展示贡献、普通root Operation及其generated request/source slots；它不拥有产品terminal、不独占完整页面/modal/decision dialog，也不取得任意worker RPC。Tool无UI。用户可选择的package Source必须贡献自己的Compose界面（如Extractor、未来在线源）；existing/import与确由Host/KSP生成的入口由Host直接提供。Source交付typed Document或受管Artifact，负责输出内容正确性；Host不从AttackDefinition取得特殊source coordinator，也不让core枚举或调用Provider实现。

每个逻辑Plugin仍是安装与生命周期单位，Content Module不是独立插件；`.glplugin.zip`仅为安装事务包。Host通过source point和声明的type/domain发现、准入Provider；Provider、通用Tool及data-only内容可独立分发。AttackDefinition与Provider仅共享type contract，不形成AttackDefinition→Provider实现依赖。

**Operation唯一输入**是root Operation的单一typed request `Q`。Q必须同时携带插件参数、Configuration/Artifact refs、`PayloadDefinition`与`FinishDefinition`；现有KSP编码/ref collector对整个Q递归编码并收集全部受管refs。Host在攻击admission前完成Source产出、repository/Artifact提交、Payload/Finish文件ingest与校验，再由AttackDefinition的typed assembler用当前插件UI/source选择及Host Payload/Finish状态一次组装Q。Host只冻结该Q、collector指向的exact bytes/digests、closure、locale与domain；不得另存Payload/Finish副本或`ConsumerLaunch`/`OperationInvocation`平行ref列表。worker用同一generated binder从冻结值还原Q并调用同一普通Operation。运行identity、attempt及decision关联是基础设施metadata，不进入Q、不复制业务字段。普通调用者也提供完整Q；合同允许时可显式使用empty Payload/Finish，并只取得OperationOutcome。

现有`PayloadDefinition`、`FinishDefinition`及其item/enum位于Android Host domain，不能由外部Plugin的Q引用；其中script/LKM字段仍是URI字符串，也不能由generated collector冻结。最小迁移是把这些不可变业务值移到`plugin-devel/api`的共享Operation DTO合同，继续使用简洁名称`PayloadDefinition`与`FinishDefinition`，删除Host domain中的平行定义；`newPayloadSlot`等编辑器helper留在Host UI。文件型Payload/Finish字段从URI字符串迁移为现有`ArtifactRef`，picker URI只在导入中的Host临时状态存在，必须先由`ArtifactManager`原子ingest后才可组装可运行Q。这样Q的collector是配置、脚本、LKM及其它Artifact的唯一run ref authority；不新增PayloadExecutor、FinishExecutor或第二套文件清单。

## 3. Configuration repository合同边界

需要持久结构化configuration的type owner必须贡献唯一repository，负责：

- create/read/update/delete；
- authoritative file bytes与Document的双向转换；
- validation、import/export、structured edit和fork；
- metadata projection、package resource projection和selection兼容信息。

Host只提供controlled directory、package-root retention、metadata database/catalog transaction、picker、staging、digest、fsync/atomic commit及corruption isolation，不解释字段或格式。配置文件bytes是内容authority，Document是按需解码快照。

package-backed、用户导入、Middleware输出和编辑fork进入同一typed query view，但保持不同物理owner。编辑package record先fork；卸载只令package record unavailable，不删除Host-owned records。

最低选择语义已经确定：

- `PINNED`只解析固定精确ref；缺失即阻断，不静默替换。
- 43499的Host source flow使用`AUTO`时先选同一精确target fingerprint下verified/preferred记录；无匹配时展示兼容source。其它攻击定义不被强制采用AUTO。
- 完整有效结果保存、选择并继续；完整但有warning先确认；recoverable partial只保存为不可攻击draft；完全失败不创建正常记录。
- last-known-success/preferred只可由同一精确target、同一AttackRun的Host合法terminal和明确配置归因更新；panic、失联或缺失事实不反推configuration有效性，也不依赖重启恢复旧Session。

候选排序/平局规则、repository精确接口和迁移数据形状仍待下一轮exact design。

## 4. UI、state与i18n

Host提供KMP Compose统一任务shell、source picker、configuration catalog、AttackRun动作、Session状态/停止控制、navigation、MessageRegistry和平台adapter。AttackDefinition关联的UI贡献只提供领域输入、参数与展示；Provider UI在Host source flow有独立session。Host协调选择与提交，插件仍拥有自身字段、校验及输出语义。Tool无UI；`PluginStateComponent<T>`保留插件setting的type/default/validation，Host只持久化。43499 CPU/尝试次数可进入`Q`，但不写入configuration文件，除非格式明确要求。

已接受AttackRun的Session lease独立于UI/provider Composition；关闭或更新页面不会替Session清理或释放generation。application-scoped `AttackRunCoordinator`拥有内层pending decision与外层overall rerun状态，RunPage只投影。目标内层decision通过同一Session的双向execute Flow往返：WorkerEvent.DecisionRequest对应HostCommand.DecisionResponse；不增加Operation参数或SDK control API。当前H5 `method(Q)`/插件侧没有可触达的DecisionRequest发起入口，该映射是独立exact blocker/NOT_RUN。它发生在同一Operation invocation和Session Running期间，不是任意UI RPC。外层overall rerun只在前一Session Finished后创建successor attempt；两者不得共享counter、state、token、deadline或terminal。

## 5. Operation、Extractor与Custom

需要跨插件或被Custom调用的能力必须进入正式Operation surface；私有helper不通过反射自动公开。公开的核心攻击入口、NativeBinding、JNA-backed address read/write等均由提供者插件拥有实现和native生命周期。

Extractor Tool额外发布`ExtractionCatalog`，列出stable content id、输入/输出type、algorithm id及完整OperationRef。Provider和Custom调用同一operation implementation；目录不复制算法。

Custom是消费Lua、JavaScript或WebUI输入的普通Operation调用者，只使用当前允许的OperationRegistry。`AllCompatible`冻结当前PluginSet在所选domain的兼容surfaces，`Explicit`只缩小closure，不是权限后门。Host不为可信Plugin增加per-call权限系统，也不发布任意JVM reflection或脚本专用实现。Custom直接调用攻击root时组装该Operation要求的完整Q；可否使用empty Payload/Finish由Q合同决定。调用仍只返回`OperationOutcome`，不创建AttackRun或产品terminal。

## 6. AttackDefinition、AttackRun与RunHost Session边界

`AttackDefinition`是最终采用的简洁名称。其最小贡献包含exact contribution identity、普通root `OperationRef`、typed `AttackRequestAssembler<Q>`与可组合领域UI factory；source slots仍只来自root Q的generated descriptor，不复制到contribution。assembler接收Host已经完成的slot refs、插件options、当前`PayloadDefinition`和`FinishDefinition`，只产生root声明的Q；Q必须实现共享`AttackRequest`合同并直接暴露这两个不可变值。Admission验证root request type、assembler Q和generated binder完全一致，root继续使用现有Operation result合同。最终Kotlin包名和manifest字段布局留给ABI实现批，但这些职责与类型关系已冻结。

root Operation可被Custom直接调用，但不单独等于GhostLock产品成功。它继续使用已有的单参数`method(Q)`、OperationRegistry/KSP与`OperationOutcome<Result>`/产品事实合同，不新增通用结果包装或强制SDK事实模型。不得从日志补造业务事实。Host AttackRun再为同attempt补入carrier cutoff、resource cleanup和logging disposition，只有product projector可产生GhostLock terminal。

目标内层decision通过每Session的双向execute Flow完成：WorkerEvent.DecisionRequest与HostCommand.DecisionResponse对应，不扩展Operation/KSP method参数或SDK ABI。当前H5 `method(Q)`/插件侧没有可触达的DecisionRequest发起入口，该映射为独立exact blocker/NOT_RUN。Host decision owner缺失、Host失联或取消时按保守Stop收束。kRPC负责call correlation/cancellation，不增加通用消息框架。

RunHost承载`Starting → Running → Cleaning → Finished`的bounded Session；正常返回、失败、取消、超时、worker崩溃或失联都进入Cleaning。Operation内部先在停止门下至多一次尝试领域cleanup；Session owner再停止producer、完成适用logging barrier、确认/强制worker access cutoff并释放Host资源。当前每个active attempt一worker/一Session、一root invocation与一Session terminal，同一AttackRun同时至多一个active Session。内层step/race retry不创建attempt；外层overall rerun只能在前一Session Finished后创建successor，并复用该AttackRun冻结的完整Q。旧AttackRun已terminal、Q任一字段变化、新boot auto attack或新外部调度都创建新AttackRun并重新组装/冻结Q；boot auto AttackRun内部仍可有successor。这不是SDK永久1:1约束。Compose对象不跨进程。

当前H5运行期入口是`PluginRunSession`调用`OperationRegistry.invoke(OperationCall)`，生成dispatcher再以单参数`method(Q)`进入插件；源码未发现插件侧DecisionRequest发起入口，DecisionRequest/Response仅是既有Transport目标语义，其发起映射为独立exact blocker/NOT_RUN。插件已有`RunSessionStopHandler.requestStop()`作为RUN_SESSION停止入口，但Host HostCommand.Cancel到该Session及该入口的Transport桥接尚未实现；现有KRPC `KrpcTransport`只接入logging RPC。正常Cancel需保持Transport调用开启，插件在安全点停止危险步骤、完成native/domain cleanup并返回现有Operation结果；崩溃/死亡观察可证明cutoff但cleanup记UNKNOWN/FAILED；强杀若单独触发属非正常、可能不安全、非成功处置，不证明cleanup安全或carrier受支持。cutoff前禁止successor。桥接和等待cleanup-result的时序为exact mapping blocker，不新增插件API。

日志使用`logging-runtime/design.md#logging-library-migration-draft`定义的Host内部`RunHostLoggingRpc`并由Session owner协调关闭，但不拥有AttackRun或产品结果；run control不因此固定为同一RPC调用形状。设备/应用重启不恢复旧Session；未知结果不自动重连、重放或重试。最终carrier消息、关联字段与历史记录位置由Host exact mapping确定。

## 7. 被取代接口

| 旧SDK目标 | 处置 |
| --- | --- |
| `Backend`、`PreparationTool`、`Extractor`、`Custom`互斥core bean种类 | 由普通Plugin的Tool、Source/Repository、AttackDefinition及Operation贡献取代 |
| Host顶层Backend/Custom UI与Tool页面 | 由Host任务shell、Provider source UI、AttackDefinition关联的可组合UI、Tool无UI取代；不设Consumer-owned full run page |
| Host `ConfigurationManager`统一typed JSON、generated serializer与通用CRUD | 由plugin-injected repository和file authority取代 |
| Preparation直接把Document交给Host持久化 | Provider产出typed Document或Artifact；Host交给type repository或ArtifactManager持久化并取得ref |
| primary Operation outcome等于产品终态 | 由AttackRun按每Session事实历史、Payload/Finish、cleanup及carrier cutoff，在无successor后恰好一次投影产品terminal取代 |
| StartedAck、worker terminal snapshot与重启reconcile | 由Host-owned AttackRun和bounded RunHost Session取代；每Session双向execute语义继续有效，Session Finished仅封存本attempt，Host重启旧attempt归UNKNOWN；具体carrier由Host exact mapping证明owner/cutoff能力 |
| 插件UI直接持有worker transport或自建IPC | 未来由Host托管SDK通信工具提供；精细程度OPEN，本设计不造占位API |
| Custom专用runtime/binding或反射后门 | 由普通Operation调用者 + formal OperationRegistry取代 |

<a id="replacement-exact-contracts"></a>

## 8. Replacement exact contracts：设计边界

本批在已批准上层owner之下定义AttackDefinition职责、完整Q、两层retry与Host/Session映射；本纠正取代48fdee75未获批准的AttackExecutionFacts/OperationControl框架，继续使用既有OperationOutcome合同。最终Kotlin包名、manifest字段布局、Host carrier wire、timeout/retry数值及Desktop实现仍不冻结；这些实现选择不得新增第二业务输入authority、通用UI transport或第二套运行器。

本次按CDA **EVOLUTION**处理。已核实当前App production没有v2 caller，只有Android ClassLoader instrumentation test；production仍走`diagnostic-v1`。因此最小安全迁移是一次破坏式替换未发布v2业务API，同时保留已工作的Plugin/Module/Extension/Service/Operation底座；双API、临时adapter或重写整个插件loader都没有真实消费者依据。kotlinx-rpc属于Host内部实现；未来SDK UI↔worker通信工具的精确自定义程度继续OPEN，不在本SDK批次预留占位签名。

角色采用IntelliJ式“descriptor + extension point + contribution”，不再给每个业务名词建立Host分派器：

- **Tool没有core bean**。公开算法就是`ghostlock.operationSurface`；需要可发现目录时另贡献`ghostlock.extractionCatalog`。没有目录的编译器/工具链只发布Operation。
- **Middleware没有全局core bean**。SDK/Host声明并拥有`ghostlock.configurationSource` point；configuration type contract声明输出类型，供Provider依赖并用于source匹配。可选择的外部Provider贡献source factory及自己的UI，只有自动生成、core-hosted或Host builtin source可无UI。Host列出并打开兼容source，不由Consumer列举实现。
- **攻击定义是普通贡献**。当前源码中的`ghostlock.consumer` bean只作尚未接入production的实现事实；production迁移以AttackDefinition单一普通贡献替换其万能运行器与完整运行页职责。ABI实现批只选择包名和manifest字段布局，不重开本设计已冻结的职责。
- **configuration type与repository合并为`ghostlock.configurationRepository` core bean**。需要耐久结构化配置的type只有一个owner和一个repository；不再并存Host `ConfigurationType` serializer与plugin repository两份权威。

因此Tool、Source/Repository、AttackDefinition与Operation都是普通贡献关系，不是安装时互斥枚举。一个逻辑Plugin或Content Module可以同时贡献多个贡献；ZIP边界不改变registry调用规则。

IntelliJ类比只用于检查descriptor、扩展点、服务与插件UI的职责边界：Action是功能入口，Tool Window是页面容器，Extension Point承载贡献，Service按scope管理。它不决定GhostLock的攻击业务owner。GhostLock由Host拥有统一任务shell与AttackRun；普通Plugin贡献AttackDefinition关联的输入/展示和普通Operation，不推导为万能Consumer、独占完整运行页或产品terminal。Android `IRunHost` prepare/start仍是跨进程资源生命周期，不等同业务prepare，也不从类比导出额外框架。

## 9. 现有SDK-R1 manifest/API实现事实（AttackDefinition exact mapping待替换）

§9–§16记录SDK-R1已实现/已审的Source、Repository、KSP、Host storage与旧consumer-bean API事实，作为查找现有caller和迁移边界的历史底稿。ConsumerOptions、ConsumerInputAssembler、consumer bean和完整运行页字段均不再是目标合同或攻击定义schema；其中`method(request)`与Payload/Finish在Q外冻结等文字只描述历史实现，不覆盖§2–§8及Host H6 exact mapping。当前有效目标保留Repository、Source、Operation/KSP、PluginSet、file/lease与logging职责，并以AttackDefinition、完整Q、每Session双向execute及AttackRun/Session边界替换旧consumer运行合同。

### 9.1 Host core points

| point | contribution | 精确职责 |
| --- | --- | --- |
| `ghostlock.consumer`（现有placeholder） | 当前root `OperationRef`、assembler、request-slot binder与UI工厂 | 尚未接入production；迁移到AttackDefinition普通贡献，保留完整单一Q并删除万能Consumer/完整页面owner语义 |
| `ghostlock.configurationRepository` | type owner factory、可选editor、明确选择的持久化实现 | 唯一type语义owner；仅耐久结构化配置需要 |
| `ghostlock.configurationSource` | Host-owned source contribution point；type/domain/output kind、单个交互source factory/session；package来源均提供Compose内容 | Host source picker准入；Provider依赖共享type contract，不依赖或注册Consumer-owned point；Provider负责Document或Artifact正确性 |
| `ghostlock.extractionCatalog` | 可选Tool目录 | 目录映射正式Operation |
| `ghostlock.configurationResource` / `ghostlock.artifactResource` | package resource | Host builtin与data-only只读投影 |
| `ghostlock.operationSurface` | KSP生成descriptor/dispatcher/client/binder | 单一typed `Q`与运行ref collector |

删除旧Backend/Preparation/Extractor/Custom及Host typed JSON双authority。`ghostlock.configurationSource`是SDK/Host-owned point，Provider在自己的module contribution中注册source；攻击定义不含source ids、Provider class或Provider调度方法，也不拥有source point。Provider依赖共享type contract，Host source point按精确输出type/artifact kind与domain过滤，并在exact PluginSet generation中构造source session；缺少type owner依赖、输出不匹配或domain不兼容的source拒绝准入。UI插件代码运行于主进程；攻击Operation及native在隔离worker装载，Desktop攻击Operation默认位于child worker。Host跨边界只传冻结编码值、ref和文件，不把Compose对象或主进程插件实例传入worker。SDK将来需要Host托管的插件UI↔worker通信工具；消息自定义程度OPEN，本设计不定义占位API、泛型message bus或插件自建IPC。日志作为Host内部kotlinx-rpc的首个真实消费者，不构成插件UI通信API，也不把kotlinx-rpc引入SDK/插件ABI。受信插件可能误用进程内能力，此合同以准入、scope和运行隔离防止误接线，不宣称细粒度恶意代码沙箱。

### 9.2 运行与source精确形状

```kotlin
interface ConfigurationDocument
interface ConsumerOptions

sealed interface SelectedSourceInput {
    data class Configuration(val ref: ConfigurationRef<*>) : SelectedSourceInput
    data class Artifact(val ref: ArtifactRef) : SelectedSourceInput
}

data class SourceOpenInput(
    val slot: RequestSlotDescriptor,
    val target: TargetFingerprint?, // Host已选定；无target的slot为null
)

interface SourceContext {
    val identity: ExactExtensionRef
    val plugin: PluginContext
    val executor: OperationExecutor
}

interface ConfigurationSourceFactory<T : Any> {
    val outputClass: KClass<T>
    fun open(input: SourceOpenInput, context: SourceContext): ConfigurationSource<T>
}

interface InteractiveConfigurationSourceFactory<T : Any> : ConfigurationSourceFactory<T> {
    override fun open(input: SourceOpenInput, context: SourceContext): InteractiveConfigurationSource<T>
}

interface ConfigurationSource<T : Any> : AutoCloseable {
    suspend fun produce(): SourceResult<T>
}

interface InteractiveConfigurationSource<T : Any> : ConfigurationSource<T> {
    @Composable fun Content()
}

data class SourceArtifact(
    val kind: String,
    val mediaType: String,
    val displayName: String,
    val payload: ReadablePayload,
)

sealed interface SourceResult<out T : Any> {
    data class Complete<T : Any>(val value: T, val issues: List<ConfigurationIssue>) : SourceResult<T>
    data class Partial<T : Any>(val value: T?, val issues: List<ConfigurationIssue>) : SourceResult<T>
    data class Failed(val code: String, val message: String) : SourceResult<Nothing>
    data object Cancelled : SourceResult<Nothing>
}

interface ConsumerOptionsSession : AutoCloseable {
    @Composable fun Content()
    fun options(): ConsumerOptions
}

@JvmInline value class RequestSlotId(val value: String) // generated from the root request schema

interface ConsumerInputAssembler<Q : Any> {
    fun build(sources: Map<RequestSlotId, SelectedSourceInput>, options: ConsumerOptions): Q
}

interface RootRequestBinder<Q : Any> {
    fun encode(request: Q): EncodedOperationRequest
    fun hydrate(request: Q, resources: RunResources): Q
}
```

`implementationClass`就是本source贡献的唯一factory；不另设`uiFactoryClass`、第二个UI实例或状态同步接口。每个package source的factory必须实现`InteractiveConfigurationSourceFactory<T>`，其`open`返回的同一`InteractiveConfigurationSource<T>`实例同时持有输入状态、渲染`Content()`和执行`produce()`；schema拒绝旧`uiFactoryClass`字段，PluginSet admission在显示picker前检查factory接口、所属module/loader及`outputClass`（CONFIGURATION等于type owner repository的`documentClass`，ARTIFACT等于`SourceArtifact::class`），打开后还检查返回session接口。package manifest不含`sourceKind`，也没有可自报的无UI例外。Host existing/import直接走repository/ArtifactManager；日后若KSP或Host确实生成免UI入口，其身份来自该生成路径本身，不经package contribution或普通插件的自称。这里的泛型T只允许所声明type owner的`ConfigurationDocument`具体类或SDK的`SourceArtifact`，不能是attack Q、现成ref或任意值；Host按manifest output kind/type或artifact kind校验运行结果，错型拒绝且不发布。

`SourceOpenInput`由Host从正在编辑的generated slot构造，包含该slot的精确id、输出type/kind、domain及Host已经确定的可选target fingerprint；不是Consumer传来的Provider context。`SourceContext`只提供exact贡献身份、UI_SESSION `PluginContext`（含message访问）及当前generation绑定、由Host持有的有限`OperationExecutor`；它只接受generated typed Tool client/request/domain，经Host冻结显式输入、打开普通child `RUN_SESSION`、等待一个结果并关闭；child的RUN_SESSION与dispatcher由Host run runtime持有，UI_SESSION不构造它们，也不取得`OperationRegistry`或RUN_SESSION scope。此处不定义H6跨进程carrier。它不含configuration repository、ArtifactManager、Host storage或run worker。Provider在`Content()`中编辑自己的表单状态（43499 Extractor例如输入设备/提取参数，在线Provider例如账号或查询条件）；UI动作不得自行发布结果或启动产品Run。Host的“完成来源”动作对当前session调用一次`suspend produce()`；它读取同一实例最新输入快照，内部可通过`SourceContext.executor`调用已准入Tool Operation或自行访问其被允许的在线服务，返回唯一`SourceResult<T>`。Host不解释Provider字段，也不把Extractor特别嵌入core。

Host打开source时持有当前PluginSet generation lease，先创建source child executor owner，再调用factory.open，最后挂载Composition；重组只重调`Content()`，不重建source或隐式调用`produce()`。同一session的`produce()`串行且至多一个在途；用户重试可在上一次完成或取消并终结后对仍打开的同一session再次调用，输入保持由Provider负责。Host只消费当前session与当前slot的返回结果，切换slot、关闭页面或更新generation后到达的旧结果丢弃；取消在途生产时协作取消其child Operation/网络工作，等待child工作终结并清理；若native不响应取消，保留其generation lease直至实际终结或worker处置，不假定已回滚。Host先detach Composition，再停止接收child调用并取消/终结child RUN_SESSION、关闭source session及UI_SESSION services，最后释放generation lease；关闭异常聚合，不跳过后续资源。已接受Run持有独立lease，不由source关闭。

`Complete(ConfigurationDocument, issues)`的issues只表达Provider可确认warning；Host先请用户确认这些warning，再交匹配type owner repository独立验证和原子commit。repository的`Rejected(issues)`表达不可发布的语义/格式失败，不能由Host的warning确认绕过；`Partial`的issues说明未完成原因，仅在type合同允许recoverable partial且有可保存Document时可提交DRAFT，从不作为可运行选择。`Complete(SourceArtifact, issues)`的payload是只读流，内容和元数据由Provider负责；Host在session仍活跃时读取并经ArtifactManager受控staging、kind/digest核验、原子发布后才取得`ArtifactRef`，随后释放payload/session；Artifact不得以partial发布为可运行ref。`Failed`、`Cancelled`、异常、warning拒绝或结果不匹配均不设置slot ref，不发布正常记录，Host显示可重试错误并保留已存在的独立slot选择。成功发布后Host只按原generated slot id保存完成ref，后续Run的唯一引用authority仍是Q的generated collector；source session自身不进入Run。Host builtin existing/import入口分别直接使用repository/ArtifactManager，不伪造Provider factory或source UI。

`ConsumerInputAssembler<Q>`由Consumer实现并在bean中声明，且其`build`必须返回该root Operation声明的`Q`；`SelectedSourceInput`是Host按generated `RequestSlotId`选中的exact `ConfigurationRef`或`ArtifactRef`，不是任意Document。`@RequestSlot(id: String, required: Boolean = true, artifactKind: String = "")`标记在Q的配置/Artifact ref字段上；KSP仅从单个现有`@GhostLockOperation` request DTO及这些字段生成descriptor `requestSlots[]`。`ConfigurationRef<T>`字段的类型参数给出CONFIGURATION的精确type id；非泛型`ArtifactRef`字段须由非空`artifactKind`给出ARTIFACT的精确kind；标记给出slot id与required/optional，root Operation给出可执行domain。descriptor不由Consumer手写，也不新增第二个request形状、反射或通用生成pipeline。Admission验证slot id唯一、注解字段与生成descriptor一一对应、owner/type/kind/domain可解析；source仅在输出type/kind和domain匹配且factory/session满足交互合同才可选择。Load Configuration以生成slot id作key，只允许将匹配slot的已完成ref交给assembler。例如`Q(@RequestSlot(id="profile", required=true) val profile: ConfigurationRef<ProfileType>, @RequestSlot(id="symbols", required=false, artifactKind="symbols") val symbols: ArtifactRef?, val options: Options)`生成两个互不混淆的slot descriptor：`profile`为必需CONFIGURATION/ProfileType，`symbols`为可选ARTIFACT kind `symbols`，二者各自使用root Operation的可执行domain。Host先把ProfileType source/import提交结果存成profile ref，再把kind为`symbols`的既有或source生成managed Artifact存成symbols ref；两份完成选择以各自slot key交assembler，assembler组出同一个Q。KSP binder从Q编码并收集这两份ref，Host核对collector与Q、冻结对应bytes，RUN_SESSION按ref字段核验并预解码/绑定Document，最后仍由唯一dispatcher调用`method(request)`。缺必需profile时Run拒绝；缺可选symbols时Q按其可空字段规则构造；任何第二份run ref list均不存在。Provider产出和提交属于Load Configuration，Run只能消费已完成引用与选项，不得启动Provider、提取或下载。`RootRequestBinder`由KSP根据单个`@GhostLockOperation` request DTO生成；缺失/多余/owner不匹配在编码准入失败，不提供万能反射或UI state扫描。`encode`沿用现有`EncodedOperationRequest`唯一ref collector，Host对编码值与collector交叉校验，拒绝未收集或额外引用；没有`ConsumerLaunch.configurations/artifacts`或`OperationInvocation`第二列表。`hydrate`只在destination RUN_SESSION执行：先对冻结ref做type/revision/digest检查并由type owner的run decoder预解码，再填充`Q`中显式标注`@RunDocument(fromRef = "profile")`的派生字段；该字段不进入编码值和ref collector，编码端必须为空，且只能从指定ref导出；不改变方法的单参数签名。若DTO只有ref字段，则仍按ref传递且Operation显式从`RunResources`读取；binder不凭字段名猜测注入。`@RunDocument`字段要求同一个Q类有匹配的ConfigurationRef字段及可空Document字段，KSP验证owner/type并在目标端生成copy/constructor填充。KSP当前已强制单request参数，dispatcher生成的调用为`method(request)`；因此新增binder必须在该调用之前完成，而不能凭空要求第二个参数。类型/owner/编码/解码失败须在service/native构造前拒绝。

Host `Load Configuration`流程按KSP生成的`requestSlots[]`分别取得已完成输入：选择existing/import，或运行用户选择的Provider source，完成type repository提交（Document）或ArtifactManager保存（Artifact）。每个package source贡献都必须提供带Compose session的单个交互factory；manifest不承载`sourceKind`或免UI身份。Host existing/import是直接入口。warning确认、partial DRAFT、失败零发布依照type合同处理。点击`Run`后，Host先把Payload/Finish文件ingest为ArtifactRef，再由AttackRequestAssembler以slot refs、options、PayloadDefinition和FinishDefinition构造完整Q；generated collector一次冻结其全部refs/resources/bytes、exact closure、locale/domain。Run不得启动Provider生产、提取或下载，也不得在Q外冻结Payload/Finish。Host物理`IRunHost.prepare`只保留跨进程资源准备意义。

## 11. Configuration repository与Host storage primitives

### 11.1 单一语义owner

```kotlin
interface ConfigurationRepositoryFactory<T : ConfigurationDocument> {
    val typeId: ConfigurationTypeId
    val documentClass: KClass<T>
    fun createRepository(context: ConfigurationRepositoryContext): ConfigurationRepository<T>
    fun createRunDecoder(context: ConfigurationRunDecodeContext): ConfigurationRunDecoder<T>
}

interface ConfigurationRepository<T : ConfigurationDocument> : AutoCloseable {
    val typeId: ConfigurationTypeId
    val documentClass: KClass<T>
    fun observe(query: ConfigurationQuery = ConfigurationQuery.All): Flow<List<ConfigurationRecord>>
    suspend fun read(ref: ConfigurationRef<T>): T
    suspend fun create(request: ConfigurationCreate<T>, attribution: HostConfigurationAttribution): ConfigurationCommitResult<T>
    suspend fun update(request: ConfigurationUpdate<T>, attribution: HostConfigurationAttribution): ConfigurationCommitResult<T>
    suspend fun fork(ref: ConfigurationRef<T>, attribution: HostConfigurationAttribution): ConfigurationCommitResult<T>
    suspend fun delete(ref: ConfigurationRef<T>): ConfigurationDeleteResult
    suspend fun import(source: ConfigurationImportSource, attribution: HostConfigurationAttribution): ConfigurationImportResult<T>
    suspend fun export(ref: ConfigurationRef<T>, sink: ConfigurationExportSink): ConfigurationExportResult
    suspend fun resolve(request: ConfigurationSelectionRequest): ConfigurationSelectionResult<T>
    suspend fun setPreferred(request: ConfigurationPreferenceUpdate<T>): ConfigurationPreferenceResult<T>
    fun decode(snapshot: FrozenConfigurationSnapshot): T
    fun encode(document: T, sink: ConfigurationBytesSink): ConfigurationEncodingResult
}

/** Host-derived per-call values; Provider results carry no attribution fields. */
data class HostConfigurationAttribution(
    val origin: ConfigurationOrigin,
)

interface ConfigurationRunDecoder<T : ConfigurationDocument> : AutoCloseable {
    val typeId: ConfigurationTypeId
    val documentClass: KClass<T>
    fun decode(snapshot: FrozenConfigurationSnapshot): T
}
```

`ConfigurationDocument`仅是运行期类型标记；也允许后续用等价注解替换标记，但Host不得要求Java原生序列化、反射字段扫描、generated serializer或`StorageCodec<T>`。Repository内部可以自由使用kotlinx.serialization、自写parser或native库。Host从不持久化Document对象引用，也不理解字段。

`decode/encode`是同一repository贡献的能力而非独立codec插件。普通`read/create/update`复用repository的转换逻辑；run destination则由**同一个factory class**创建窄`ConfigurationRunDecoder`投影。实现必须用同一转换语义，round-trip测试是fitness function；Host可以调用它们以提供无感对象API，但执行代码始终属于repository插件。

`ConfigurationRunDecodeContext`只含exact repository identity、run-scoped `PluginContext`、统一日志和冻结输入描述；不含live storage/catalog、picker、CRUD、ArtifactManager或任意Host path。destination从冻结manifest/closure重新admit factory，在它自己的loader中构造RUN_SESSION decoder。所有ref/type/revision/digest、factory owner和document `Class`匹配必须在Operation service构造前完成，否则拒绝整个run。

`RunResources`保留ref/digest/type guard，但把当前`configuration(ref, ConfigurationType)`改为`configuration(ref, runDecoder)`。RUN_SESSION admission先根据generated request guard列出的每个ConfigurationRef及expected Document type构造exact decoder、校验冻结bytes并**预解码**到run-owned cache；全部成功后才构造Operation service/dispatcher。之后`RunResources.configuration()`只从该cache返回typed Document，不查询live catalog。mismatch或decode异常因此在service/native构造前成为typed run failure；decoder用native时仍只能从run `PluginPaths`取得声明路径。RUN_SESSION关闭时先关闭Operation service/dispatcher，再关闭decoder；decoder close failure进入cleanup UNKNOWN但不跳过其他owner。

`ConfigurationRepositoryContext`提供：

- exact plugin/module/repository identity和`PluginContext`；
- `ConfigurationStorage`：受控read handle、staging writer、metadata transaction、atomic publish、package-resource reader、digest和corruption isolation；
- picker/export sink、ArtifactManager、时钟和统一日志；
- 仅本type namespace的catalog view。

Host primitive不提供业务CRUD方法。Repository决定何时create/update/delete/import/export、如何验证、如何生成bytes、如何迁移metadata；Host只保证路径不越界、staging未提交不可见、一次transaction同时发布bytes+common envelope、CAS revision、fsync/atomic rename和失败回收。

`ConfigurationStorage`以一次stage为一次发布尝试，不接受尚未发布的`FrozenConfigurationSnapshot`作提交输入。最小物理接口如下；它取代当前源码中`stage(typeId, displayName): ConfigurationBytesSink`加`commit(typeId, expectedRevision, snapshot)`的断裂组合，后者没有地方传入record的target、状态和origin，也不能从一个已存在的snapshot取得本次stage字节。

```kotlin
interface ConfigurationStorage {
    suspend fun read(ref: ConfigurationRef<*>): FrozenConfigurationSnapshot?
    fun stage(typeId: ConfigurationTypeId): ConfigurationStage
    suspend fun remove(ref: ConfigurationRef<*>): Boolean
}
interface ConfigurationStage : ConfigurationBytesSink, AutoCloseable {
    suspend fun commit(request: ConfigurationPublication): ConfigurationStorageResult
    // close: 未成功发布时丢弃stage；成功后只释放handle
}
data class ConfigurationPublication(
    val previous: ConfigurationRef<*>?, // null=create；update必须为当前record的exact ref
    val displayName: String,
    val target: TargetFingerprint?,
    val state: ConfigurationRecordState,
    val origin: ConfigurationOrigin,
    val available: Boolean,
    val verification: ConfigurationVerification,
    val repositoryMetadata: ByteArray?, // type owner的opaque namespaced projection
)
sealed interface ConfigurationStorageResult {
    data class Published(val ref: ConfigurationRef<*>) : ConfigurationStorageResult
    data class Conflict(val current: ConfigurationRef<*>?) : ConfigurationStorageResult
    data class Failed(val code: String) : ConfigurationStorageResult
}
sealed interface ArtifactIngestResult {
    data class Committed(val ref: ArtifactRef) : ArtifactIngestResult
    data class Failed(val code: String) : ArtifactIngestResult
}
```

Host在每次repository写操作时随请求传入`HostConfigurationAttribution(origin)`；这不是Provider结果字段，且Provider的`SourceContext`没有repository/storage调用路径。Provider结果的origin由source coordinator从当前被选中的exact contribution identity生成；exact target与READY/DRAFT仍由同一Host调用中的既有`ConfigurationCreate/Update.target/state`传入。Repository按自身既有验证语义处理Document与这些Host值，并将来源及验证结果带入唯一`ConfigurationPublication`；storage只校验其与type namespace、previous ref、target及state的约束，不另造来源或验证结论。 `ConfigurationVerification.VERIFIED`仅表示type owner的既有验证逻辑明确证明该不可变内容对publication中的exact target有效，不表示攻击成功、Provider自报Complete或用户确认warning。若既有验证不能证明exact target/内容，Repository必须发布`UNVERIFIED`，不能由Host提升。用户导入在未编辑时直接写exact input bytes，其他创建/编辑由repository `encode`写入。`ConfigurationOrigin`须表达package、用户导入、Provider的exact source identity、fork和用户创建；旧`Preparation`命名在replacement API中转成Provider来源，不额外建source追踪表。Host从stage计算digest、分配create的record id或update的下一revision并加created/updated时间；只在同一type namespace受理previous、origin、target和opaque metadata。`previous`的revision与digest构成update CAS，若另一个更新已发布则返回当前ref且此次stage零发布。preferred由现有`setPreferred(target, expectedRevision, ref)`的独立selection CAS维护，只有已发布且同type/exact-target的READY ref能成为preferred；record的`preferred`是同一catalog快照的投影，不能作为另一个可写权威。Host的record事务一并发布不可变bytes、common envelope及repository metadata；读者只见旧整体或新整体。`close()`、校验拒绝、CAS冲突、异常和任意写入中断均回收未发布stage，孤儿bytes由Host回收，不返回可选择ref。Package-backed bytes仍只读，编辑走fork。

`ArtifactManager`增设`ingest(kind, displayName, mediaType, payload: ReadablePayload): ArtifactIngestResult`，只给Load Configuration的Host source coordinator和需要受管Artifact的type repository调用；Provider不取得manager。`Committed(ref)`仅在受控stage流复制、kind校验、digest计算、不可变bytes与catalog一同发布后返回；`Failed(code)`表示零可见发布，stage/孤儿bytes由manager清理。调用方拥有`ReadablePayload`，manager只关闭其打开的reader，Host保持source session和generation lease直到reader关闭、ingest结束，再关闭session。用户取消、warning拒绝、结果kind不匹配或`Partial(SourceArtifact)`均不调用ingest；复制/提交中断则不设置slot ref并保留旧选择。此API不做Provider内容语义验证，也不要求预先把KO或其它大文件变成`ByteArray`。

### 11.2 bytes、Document与revision

- 每个record revision的内容authority是一份不可变bytes对象；`ConfigurationRef`至少包含type、record id、revision和digest。
- `read()`每次从指定revision bytes解码成新的typed Document；Document只在同一PluginSet/loader内传递，不能作为数据库值或跨进程参数。
- 用户导入成功时，未编辑的revision保留exact input bytes。结构化编辑、Middleware产出或fork由Repository重新序列化为新revision；旧revision仍可导出/比较，直到其retention允许回收。
- package record的bytes留在sealed plugin root，catalog只存projection；它只读且随插件版本exact identity可用。编辑package record必须fork为Host-owned record。
- data-only插件、用户导入、Middleware产出和编辑fork经同一Repository查询，不另建“配置管理插件”。卸载data-only插件只使其projection unavailable；Host-owned records不随代码插件卸载删除。

`TargetFingerprint`是`(scheme, value)`两个稳定字符串的不可解释值；exact equality必须同时相等。生成规则由type/Consumer contract拥有，Host只比较和索引，不从设备字段猜测兼容。

Common envelope只保存跨插件必须一致的字段：type/ref、revision/digest、origin、display name、availability、verification、`READY|DRAFT`、exact target fingerprint、created/updated时间；preferred由同一catalog的per-type/exact-target selection指针派生，不另存可分叉的record标记。插件特有metadata由repository作为opaque namespaced projection随本次事务写入；Host不据此解释配置。

### 11.3 commit和失败

`ConfigurationCommitResult`只有：

- `Committed(ref, issues)`：bytes、envelope与metadata均已原子可见；preferred更新由独立的`setPreferred` CAS报告；
- `RevisionConflict(current)`：零发布；
- `Rejected(issues)`：零发布；
- `Failed(code, message)`：staging回收、零发布。

43499 Provider只把typed Document及Complete issues交给Host source coordinator；Host不解释Document字段，而依据当前source session的exact Provider contribution identity与Host已选定的exact target构造per-call attribution，再调用其type owner repository完成校验、warning确认后的commit并取得ref。warning先由Host请求用户确认；确认只允许继续，并不提供verification证据。Repository的既有验证若明确证明内容适用于该exact target，可把READY publication标为VERIFIED；不能证明时仍可按type语义发布READY/UNVERIFIED。recoverable partial只能以DRAFT/UNVERIFIED提交；total failure不调用repository。用户拒绝warning即零发布。Repository抛出异常等同`Failed`，不得留下正常record。

来源和verification转换固定如下：用户新建与用户导入默认为`UNVERIFIED`，分别记`UserCreated`与`UserImport`；导入即使通过解析也不隐式变成目标已验证。Provider Complete在warning获确认后仍由type owner既有验证逻辑决定verification：只在其明确证明immutable content适用于request exact target时记Provider exact identity与`VERIFIED`，否则是Provider exact identity与`UNVERIFIED`；Partial恒为DRAFT/UNVERIFIED。对已有record的普通update保留原origin，并由Host显式传回原target/state；DRAFT不得因request默认值自动提升READY，只有type owner既有验证确认可运行且Host明确请求时才可升级。内容bytes或exact target有变化时verification重置为`UNVERIFIED`，只有display name变化时保留verification。Fork创建新origin `UserFork(previous record id)`；由于fork初始bytes和target与源revision完全相同，继承其verification，后续内容/target更新再重置。RunAttempt结果不修改configuration verification。Host不得让Provider请求伪造、覆盖已有record来源，或把update/fork当作新Provider产出。revision CAS冲突及validation/commit失败均零发布，原record的origin、verification与preferred不变。

43499调用链：Host source flow按`AUTO`查询exact target的repository；无READY候选时打开Extractor Provider UI并通过普通Tool Operation取得ProfileDocument，完成warning/DRAFT/READY与origin/verification提交。Run前Host将profile ref、CPU/attempt options、PayloadDefinition和FinishDefinition交AttackRequestAssembler生成一个Q，generated collector一次冻结Q内全部refs与exact closure。worker hydrate同一Q并调用同一43499 Operation；Operation在同一invocation/native上下文内处理step retry、由Session双向execute流传递的Continue/Stop、root window、Payload、Finish和domain cleanup，并返回现有OperationOutcome/product facts。UI关闭不释放run lease；危险entry后失联只产生保守UNKNOWN，不恢复Session或从日志补事实。

43284路径：当前build-time `.incbin` KO仍嵌在native，不由Host冻结为外部`ArtifactRef`。仅另行批准未来外部KO迁移时，才在Load Configuration由Provider产出受管Artifact、Host校验type/digest并提交ArtifactRef供Q使用；不要求KO变成`ByteArray`或`ConfigurationDocument`，也不让43499的AUTO、warning或Provider流程强加到43284。实际43284 Payload/Finish和设备结果仍按其真实caller及后继H6/真机门验证。

## 12. Selection精确语义

```kotlin
sealed interface ConfigurationSelectionRequest {
    data class Pinned(val ref: ConfigurationRef<*>) : ConfigurationSelectionRequest
    data class Auto(val target: TargetFingerprint) : ConfigurationSelectionRequest
}

sealed interface ConfigurationSelectionResult<out T : ConfigurationDocument> {
    data class Selected<T : ConfigurationDocument>(val ref: ConfigurationRef<T>) : ConfigurationSelectionResult<T>
    data class NeedsChoice<T : ConfigurationDocument>(val candidates: List<ConfigurationRef<T>>) : ConfigurationSelectionResult<T>
    data object NoCandidate : ConfigurationSelectionResult<Nothing>
    data class Blocked(val code: String, val message: String) : ConfigurationSelectionResult<Nothing>
}
```

`PINNED`只校验exact ref的type、revision、digest和availability；任一不符返回`Blocked`，不得查询替代项。

`setPreferred`以`(type, exact target fingerprint)`为selection key并要求expected revision；一次transaction至多保留一个preferred ref，也可以显式清空。冲突返回当前selection且零修改。PINNED ref/run mode属于Host页面状态或root `Q`，不借preferred字段伪装；preferred只影响AUTO。

`AUTO`只考虑`READY`、available、同type、exact target fingerprint的record。Repository按以下公共tuple降序排列：

1. 当前唯一`preferred`；
2. 同target最后一次durable legal success时间；
3. `VERIFIED`高于`UNVERIFIED`；
4. revision更新时间；
5. record id只用于稳定显示，不用来偷偷决定语义平局。

前四项仍完全相同则返回`NeedsChoice`；没有候选返回`NoCandidate`。仅43499的Host AUTO flow在无候选时查询同type/domain的source contributions；其它backend可直接使用其必需输入。Repository不自行选择Provider；Host只按声明过滤并展示，不解释Provider内部算法。

只有同一exact target的durable legal terminal可以事务性更新last-success/preferred。`STARTED`无terminal、panic、reboot、worker/process death保持`ABRUPT_END_UNKNOWN`，不降低verification、不自动重试、不删除record。

## 13. Extractor与Custom

`ExtractionCatalog`是只读贡献：

```kotlin
interface ExtractionCatalog {
    val entries: List<ExtractionEntry>
}

data class ExtractionEntry(
    val contentId: String,
    val algorithmId: String,
    val inputTypes: List<PluginTypeId>,
    val outputConfigurationType: ConfigurationTypeId,
    val operation: OperationRef,
)
```

admission要求catalog class属于声明module，entry id在该catalog内唯一，Operation属于同一插件已admit surface，request/success类型与entry一致，输出repository在dependency closure可见。对typed Provider，KSP生成的source client及其request/result owner也必须在Host固定generation内可见；不同source/destination loader的round-trip是准入测试。Catalog仅公开目录，不复制算法；Provider经Host source `OperationExecutor`的typed client到达child RUN_SESSION的同一正式dispatcher；Custom在其已接受RunHost RUN_SESSION使用受同一descriptor约束的dynamic value路径。Source UI不得获得可直接dispatch的`OperationRegistry`，且executor拒绝任何attack root Operation（包括公开给Custom的攻击root）；攻击launch仍只经RunHost。

历史SDK-R1实现中，Custom fixture使用Consumer options及root Operation；该页/bean名称不是当前AttackDefinition或AttackRun合同。脚本解释器可在其RUN_SESSION service中把Lua/JavaScript/WebUI动作映射到当前冻结的OperationRegistry；底层NativeBinding/JNA函数只有显式标为Operation后才能调用。没有reflection扫描、脚本专用binding或Host native后门。

## 14. Loader、scope与失败隔离

- repository factory属于其声明module；它在主Host PLUGIN scope构造具有storage/catalog能力的repository，在run destination以同一贡献身份构造只有frozen decode能力的RUN_SESSION decoder。两种context不可互换，均不得泄漏Document或Class到下一generation。
- Host task shell从exact extension identity装配AttackDefinition关联UI和Provider source UI session。已打开页面在更新安装后继续使用旧PluginSet；已接受AttackRun Session另持有独立lease，直至access cutoff、cleanup与attempt disposition。
- `ServiceScope.PREPARATION_SESSION`随整套Preparation API删除；Provider UI属于Host source `UI_SESSION`，算法执行使用普通child `RUN_SESSION` Operation。
- Operation implementation和native binding仍是RUN_SESSION；同一PluginSet/session scope内的typed caller与Custom调用同一实现。PluginPaths只返回声明module的verified native path。
- required module的AttackDefinition/Repository/contract admission失败使依赖闭包不可用；optional module失败整fragment隔离。Repository不可用时，依赖该type的攻击任务不可admit，不能用空manager继续。
- Compose、Middleware或repository异常以exact plugin/module/extension/type记录到统一日志。关闭顺序中的异常聚合报告，但不得跳过剩余owner关闭。

## 15. SDK-R1 H3–H5迁移记录（历史实现基线，不是AttackDefinition目标schema）

下表记录SDK-R1当时批准并实现的consumer-bean mapping，供定位现有实现与caller。它不冻结新的AttackDefinition manifest/API。现行exact mapping已将运行目标校正为AttackDefinition普通贡献、完整Q、Host-owned AttackRun及bounded Session；Repository/Source/Operation/KSP/file storage/PluginSet合同继续保留。

| SDK-R1迁移事实 | 当时实现结果（不代表最终AttackDefinition schema） |
| --- | --- |
| `BackendExtensionBeanModel` / `CustomExecutorBeanModel` | 历史实现结果：SDK-R1 `ConsumerExtensionBeanModel`；最终映射留待Host exact mapping |
| `PreparationToolBeanModel` / `ExtractorBeanModel` | 历史Source/Operation implementation：typed source point + optional `ExtractionCatalogBeanModel` |
| `ConfigurationTypeBeanModel` + importer/exporter beans | 唯一`ConfigurationRepositoryBeanModel` |
| `BackendUi*` / `CustomUi*` /两种draft | 历史UI implementation：Host shell + composable source/options UI；不冻结AttackDefinition完整运行页 |
| `PluginUiContext.configurations/preparations` | Host source coordinator/type repository/ArtifactManager；插件UI取窄context |
| `ConfigurationManagerImpl` generated serializer/typed JSON | repository admission + Host `ConfigurationStorage` primitives |
| `PreparationRunner` / `PreparationManager` | 删除；Host source flow调用Provider/Tool并经type repository或ArtifactManager提交 |
| `FrozenRunResources.configuration()` Host反序列化 | freeze authoritative bytes；destination由同一repository factory的RUN_SESSION decoder解码，H6再冻结跨进程carrier |
| manifest schema、semantic validator、core point常量 | 同批替换并拒绝旧point |
| cached ordinary Extension instance用于UI | Host按exact source/普通插件UI贡献构造独立session并跟踪Composition |
| API dumps、KSP fixtures、testkit、sample manifests、Host tests | 同批更新到replacement；不保留旧ABI测试 |

`ArtifactManager`既有import/open/export/snapshot/delete保留，增加Provider payload的窄ingest；Operation KSP/dispatcher、ExtensionArea、ServiceContainer、PluginState、MessageRegistry、module loaders和PluginSet lease原样复用，除非实现新合同所需的最小签名变化。Android AIDL、production Diagnose及Host AttackRun product projector/carrier mapping不在SDK-R1 source批实施；其有效目标见本文件§0和Host exact design。

## 16. SDK-R1 source批历史验证条件（不代表当前H6验收或批准）

### SDK source批

- schema/admission正反例：SDK-R1 current core bean/source point、普通ExtensionArea lookup零构造拒绝、contract loader、旧point拒绝；AttackDefinition final schema留待Host exact mapping；
- ABI dump：只出现replacement接口；
- KSP/operation test：Extractor catalog和Custom均到达同一dispatcher；
- typed Operation client test：不同source/destination loader下request/result round-trip，malformed/owner/success-type mismatch在repository前拒绝；
- repository test：exact-byte import、decode新对象、create/update/fork/delete、stage闭合、完整envelope/opaque metadata原子发布、旧revision CAS冲突与写入中断零发布、selection独立CAS、package projection、uninstall retention、draft和零发布失败；主repository与destination decoder对同bytes round-trip一致，run context无法取得live storage/catalog/picker；
- UI test：package source无`sourceKind`、Host existing/import直接入口、Provider Complete warning确认/拒绝与Partial DRAFT、SDK-R1 UI contributions、exact identity、Composition detach和source session关闭顺序；
- executor test：只裁剪Host source generation、update期间不重绑、并发execute、caller cancel、UI close race、native不响应保留generation及cleanup failure；
- artifact ingest test：SourceArtifact流复制、slot kind不匹配、reader或提交失败的零发布、source lease持续到reader关闭；
- Host integration：需结构化配置却无repository时backend隔离，43499 AUTO/PINNED及source分支、统一Run拒绝/冻结、单一Q与ref collector一致、固定PluginSet更新不重绑。

### 后继H6批

Host H6 exact mapping定义AttackDefinition职责、完整Q、每Session双向execute、两层retry、Running decision、AttackRun/Session状态与Android owner/cutoff缺口。非作者critic已完成，H6-EXACT-CRITIC-01/02均CLOSED、新增阻断0；用户于2026-12-05明确回复“认可 P-BACKEND-X-002/H6 exact mapping”，批准当前H6 exact mapping。DecisionRequest插件侧入口与Cancel bridge是实施前置阻断/NOT_RUN。批准不授权或证明SDK/Host/Android/Shizuku/Desktop carrier生产实现、AVD、真机或设备cleanup行为。日志service合同由logging-runtime唯一维护；Desktop carrier仍是后继TODO。顶层authority批准与本次exact mapping批准分别记录；二者均不授权production source。

原SDK-R1设计已有用户认可；本次source factory/session、source manifest及storage/ingest合同修订须先经非作者critic及用户认可，才恢复受影响的SDK-R1 source实施。H6 source、AIDL cutover、Diagnose v2、AVD和真机继续`NOT_RUN`。
