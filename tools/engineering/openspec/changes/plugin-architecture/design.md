# P-BACKEND-X-002/决策06：IntelliJ-style Plugin / Module / Extension / Service 架构

<a id="record-plugin-sdk-v2"></a>
<a id="record-gl-sfg"></a>
<a id="p-backend-x-002-decision-06"></a>
<a id="retained-i18n-goal"></a>

## 0. 状态与取代关系

本文以**CDA EVOLUTION**重做插件架构。决策06于2026-11-26获用户明确认可（原话：`认可 P-BACKEND-X-002/决策06`），取代未获用户批准的决策05；决策05对旧四角色、设置Document双写和单Object Store的批评仍有效，但其logical contribution facets、exact catalog generation、execution grant、capability lease和严格native resolver不再采用。决策03–05、已完成旧v2 source/test/convention与Compose proof仅作沿革和迁移输入。

2026-11-28用户在H6批准前连续纠正配置、UI、日志和运行控制。以下修订保留决策06的IntelliJ式Plugin/Module/Dependency/Extension/Service基础，但取代本文原`Backend + PreparationTool + Extractor + Custom`业务分类、Host直接保存typed JSON configuration、Tool UI、primary Operation即产品终态以及“不需要RunTransport”的目标。H1–H5已经落地的源码仍是当前状态事实，不因目标修订被改写成未实现；其处置见§12的跨批影响。同日，本修订经作者自检、非作者design-critic关闭全部finding后获用户明确回复“认可”；该认可开放后继replacement exact design，不批准production source、AIDL cutover、AVD或真机。接口命名和精确签名仍待后继exact design。

**2026-12-04 后继接口与取代关系**：用户要求Host内部使用kotlinx-rpc，日志作为首个真实消费者，并已授权面向日志需求实施该Host内部RPC（不扩展未来插件UI↔worker SDK工具）。当前实现采用每run/session独立的`RunHostLoggingRpc.connect(runId, generation, hostReplies): Flow<WorkerLogItem>`双向调用，由Session owner在归属producer启动前建立，并在Cleaning中统一结束；它与run control独立且不跨Session复用。普通日志和barrier共用同一worker→App Flow，Host replies只返回barrier结果。worker run外没有App产品logging RPC接收合同；bootstrap或未归属日志由平台诊断路径处理，不承诺进入App产品链。该合同取代本节旧目标中“通用TransportEndpoint/EVENT-REQUEST-RESPONSE、route/router/correlation、RunHost日志专用wire/sequence/cursor”以及将日志接入RunTransport的说法。Android采用对称AIDL one-way `KrpcTransport`。Desktop child worker作为官方Ktor WebSocket RPC server绑定loopback随机端口；Host作为client并owns child/client，一次性token在Ktor HTTP/WebSocket upgrade认证，bootstrap端口先于插件加载/日志启动回报，首个认证成功连接后拒绝其它连接；官方Ktor route/auth hook若无法在upgrade前强制认证则停止carrier，不降级无认证。文件actual分离，仅以`HostedFileRef`进入RPC。kotlinx-rpc不进入SDK/ABI；插件仍通过原生Logger和Operation工作。日志RPC不规定run control的调用形状，也不拥有AttackRun或产品terminal。上述日志RPC范围可实施；更广H6 replacement source、Android/Desktop实际carrier和设备验证均NOT_RUN。

**2026-12-05 AttackRun authority revision（current design；Daybreak Blue独立critic PASS，用户批准）**：用户于2026-12-05回复“好，批准”，批准对象为P-BACKEND-X-002/决策06的AttackRun/bounded Session顶层authority revision；范围仅限顶层owner/lifecycle/retry/product-terminal/supersession边界。该批准不覆盖exact mapping、最终Kotlin API、manifest、wire/RPC、timeout或retry数值、production cutover、production implementation或设备证据。此修订取代旧的通用Consumer/root-runner模型及H6持久snapshot/STARTED durable marker/重启reconcile合同；历史H6的每Session双向execute控制语义按2026-12-05纠正设计恢复，但不恢复快照或重启交接。普通Plugin贡献`AttackDefinition`普通扩展；它不是特殊Plugin类型，也不另建`BackendDefinition`注册/投影层。攻击入口仍是普通公开`Operation`，Custom直接调用仅获得`OperationOutcome`。2026-12-05后继exact mapping进一步固定：Q是一次Operation execution的完整唯一业务输入，插件参数、Configuration/Artifact refs、Payload与Finish都在Q内，由同一generated binder编码/collect/freeze；Q外没有ProductInvocationEnvelope或隐藏RUN_SESSION执行capability。Host-owned`AttackRun`拥有Q冻结、overall rerun与停止策略、Session安全收束、attempt history和唯一产品终态；不得把普通Operation结果提升为产品成功。Session Finished只封存本attempt/session终结及资源事实，不自动发布AttackRun product terminal；AttackRun只在决定没有successor后恰好一次发布产品terminal。每Session分别保留root/Payload/Finish/domain cleanup/decision/carrier事实，successor success可覆盖可重试业务失败的最终投影但不抹除历史。未确认access cutoff、cleanup安全失败等阻止successor及最终success。48fdee75引入的OperationControl/第二Operation参数/AttackExecutionFacts及generic/product invocation重构未获批准，现由纠正设计取代。Normal Cancel通过既有Session Transport发终止请求，保持调用以接收worker结果；插件经既有RUN_SESSION停止入口在安全点清理后返回现有Operation结果。当前H5 OperationRegistry→generated dispatcher→method(Q)与RunSessionStopHandler入口存在，但Transport桥接未实现，仍是exact mapping blocker；不新造API。非作者critic已完成，H6-EXACT-CRITIC-01/02均CLOSED，新增阻断0；用户于2026-12-05明确回复“认可 P-BACKEND-X-002/H6 exact mapping”，批准当前H6 exact mapping（既有Transport、协作Cancel/plugin cleanup、四态Session及cleanup disposition/cutoff）。DecisionRequest插件侧入口与Cancel bridge仍是已批准设计中的实施前置阻断/NOT_RUN；批准不授权或证明production source、Android/Shizuku/Desktop carrier、AVD、真机或设备cleanup行为。

`RunHost`承载有界`Session`，生命周期为`Starting → Running → Cleaning → Finished`。Session统一拥有其worker、运行资源、root调用及本attempt终结事实；Host在worker崩溃或失联时收束Session并记录cleanup状态，插件cleanup最多一次。每个平台须证明worker/plugin stop path能安全清理后自终止，并由owner观察退出；Host失联时优先worker经插件stop handler安全清理并自终止，不恢复/reconnect旧Session。崩溃后的死亡/absence观察可证明cutoff但cleanup保持UNKNOWN/FAILED。强杀若被单独触发属非正常、可能不安全、非成功，不证明cleanup安全或carrier受支持。未确认access cutoff前Session保持Cleaning，资源/file/PluginSet lease与slot隔离保留，禁止successor，不得Finished或释放。App UID、Shizuku、Desktop各自owner/cutoff证明是后继exact mapping gate；能力不足时记exact blocker且保持NOT_RUN，不宣称当前已实现。每个active attempt一worker、一Session、一root和一Session terminal；同一AttackRun至多一个active Session，retry只能在前一Session Finished后创建后继Session。这不是永久1:1架构约束。Host重启将旧RunAttempt保守归因为UNKNOWN，不接管或恢复旧Session。不得从本设计推出daemon、worker pool、并发root、任意UI RPC、自动重连或跨Session native状态共享。

AttackDefinition最终命名/表示、Android/Desktop carrier调用形状、Session关联信息、attempt history位置、重试判据、cleanup资源映射、UI composition及其验收值留给同一后续exact mapping；它不得重开以上边界。旧H6关于通用Consumer独占运行页、StartedRequest/StartedAck与持久RunAttempt、SnapshotAvailable/terminal snapshot及跨重启恢复的段落已被取代；每Session双向execute语义按纠正设计保留，不恢复snapshot authority或重启交接。SDK-R1与Host-v2 design必须同步其直接消费条款；上层authority及H6 exact mapping均已完成作者自检、Daybreak Blue独立critic和用户批准；H6 exact mapping批准范围见本节状态记录，不授权受影响的攻击run production接线。

<a id="current-requirements-ledger"></a>

### 0.1 当前需求账本

| 状态 | 需求或结论 | 对设计的约束 |
| --- | --- | --- |
| USER-STATED | 插件是用户主动安装的可信代码 | 不引入per-call grant或恶意插件sandbox作为首版前置。 |
| USER-STATED | 内置与外部插件使用同一安装、装载和运行路径 | 差别只在seed来源、默认启用、可卸载和更新来源；首次安装由Host把APK内置ZIP走普通installer播种。 |
| USER-STATED | 分发格式明确为可手工修改的`.glplugin.zip` | ZIP内普通文件用manifest hash表或Merkle覆盖；CRC只作容器检查，不要求ZIP字节hash、可复现ZIP字节或任意64 MiB/entry数量等固定限制；允许multidex/JAR roots。 |
| USER-STATED | 支持Android与Desktop KMP，UI共享Compose和统一i18n | Host负责平台壳；Host/builtin/external plugin从同一message registry取得UTF-8 bundle，Android XML不是插件公共合同。 |
| USER-STATED | 插件源码包含Kotlin/Compose/C++，SO/KO/DEX/ZIP是构建产物 | Host/App不持有公共backend native；每个插件package有自己的Gradle构建与unit/conformance/integration tests。 |
| USER-STATED | 多ABI不能让设备安装包无谓膨胀 | code/native插件按Android ABI或Desktop OS/arch发布thin target artifact；data-only可保持Universal。 |
| USER-STATED | Tool、Source/Middleware与攻击定义均由普通Plugin贡献 | Operation、UI、native、resource、repository与AttackDefinition都是贡献，不是新的Plugin种类；历史“Consumer”只作旧角色名，不再代表万能运行器。 |
| USER-STATED | 通用Tool独立于43499等具体AttackDefinition | 编译器、工具链和Extractor可被多个Middleware/Custom复用，不因组包变成某Backend私有子插件。 |
| USER-STATED | Tool本体无UI | 通用调用UI和导出由同插件组中的Middleware或其它普通UI贡献；Tool只公开功能、内容表和算法。 |
| USER-STATED | Provider UI由Host source flow查询并显示 | Host拥有统一页面并装配类型匹配的source UI，不解释插件字段。 |
| USER-STATED | Configuration CRUD、持久化、序列化、导入导出由插件注入 | Host只提供受控storage/catalog/picker/transaction原语，不解释格式与编辑语义。 |
| USER-STATED | 配置保持文件心智且用户常手改 | 精确文件bytes是内容authority；Document是按需解码快照；原生导入保留原bytes。 |
| USER-STATED | 导入、提取、编辑与data-only资源进入一个查询面 | Host-owned文件与package-backed只读文件物理分层，统一catalog展示；编辑package record先fork。 |
| USER-STATED | 普通用户不手工拼流水线 | Host把选择、提取、编辑与Host-owned AttackRun组合成一条龙；高级配置库仍可进入，Plugin UI不取得任意worker RPC。 |
| USER-STATED | 攻击插件最终在root execution point执行Host Payload/Finish | Host将当前Payload/Finish状态组装进唯一Q；Operation内部编排，primary Operation仍不是产品成功authority。 |
| USER-STATED | native库由插件Kotlin/JNA声明、装载和调用 | Host只提供经过manifest和workspace验证的路径，不绑定symbol、不持有pointer、不代替插件执行native。 |
| USER-STATED | 插件间依赖和Custom调用都经过统一registry | typed service/extension用于普通依赖；公开Operation供动态发现，Custom无后门但可调用插件明确公开的NativeBinding/JNA/内存操作。 |
| USER-STATED（2026-12-04） | Host完全接管RPC/IPC；kotlinx-rpc仅Host内部；Android与Desktop均需实际carrier | 不将kotlinx-rpc放入插件SDK/ABI。Android Binder/Shizuku与Desktop worker carrier分别由平台`KrpcTransport` actual承接；文件托管由平台actual分开管理，RPC只传Host逻辑引用。 |
| USER-STATED（2026-12-04） | SDK将来需要Host托管的插件UI↔worker通信工具 | 具体自定义程度OPEN；本轮不定义消息模型、不造占位API。kotlinx-rpc内部实现不等于插件可见合同。 |
| USER-STATED（2026-12-04） | 无固定容量日志积压；peer death/cancel使待决barrier不完整 | 不重连旧call、不重放、不引入日志sequence/cursor/retry；日志结果不参与typed attack terminal。 |
| USER-STATED IMPLEMENTATION AUTHORIZATION（2026-12-04） | 面向日志需求的Host内部KRPC service | 仅本日志RPC范围可实施；不包括未来插件UI↔worker SDK API或整体H6 replacement切换。 |
| AUTHOR-SELECTED（2026-12-04） | 日志作为Host内部kotlinx-rpc首个真实消费者 | 每run/session一个当前实现绑定`runId + generation`的`RunHostLoggingRpc.connect`，由Session owner在归属producer前建立并在Cleaning统一结束；不跨Session复用，不规定run control调用形状。worker run外无产品logging RPC接收合同，平台bootstrap/未归属日志走平台诊断路径。Android Binder/Shizuku采用对称AIDL one-way端点传KRPC官方String/Binary消息并按IBinder建议大小限额；Desktop child作为Ktor server绑定loopback随机端口、Host拥有child/client，固定格式bootstrap先于插件加载/日志输出，一次性token在WebSocket upgrade前认证，首个认证连接后拒绝其它连接。若官方Ktor auth hook不能前置认证则停止carrier实现、不接受无认证连接。细节唯一 authority 在`logging-runtime/design.md#logging-library-migration-draft`。 |
| USER-STATED | 攻击UI可请求用户决定继续重试或清理停止 | 内层decision发生于同一invocation/attempt/Session Running并只返回Continue/Stop；外层overall rerun只在Session Finished后建successor，两者不共享状态。 |
| USER-STATED | panic可能让terminal和末尾日志全部丢失 | Host按当前Session可观察事实保守收束；不以日志或OperationOutcome补造成功，也不恢复重启前Session或自动重放。 |
| USER-STATED | 日志直接采用成熟库 | 现有LogHub保留为当前源码事实；未来目标是库评估后的adapter迁移，不继续自研通用框架。 |
| DERIVED，待整体批准 | 一个逻辑插件由main加content modules组成；真正独立更新/依赖的能力才是独立插件 | 不建立可单独启停的“子插件”生命周期；`.glplugin.zip`只负责组包和原子安装。 |
| USER-STATED，范围由2026-11-28 SDK exact design进一步限定 | 43499的AUTO先查找精确target fingerprint下已验证/偏好的记录 | 无匹配时由Host提供兼容source Provider；其它backend可直接使用其所需运行输入，不被要求实现AUTO、prepare或Provider流程。完整静态有效结果保存、选择并继续；完整但有warning的结果先确认；可恢复partial只保存为不可攻击的draft；完全失败不创建正常配置。 |
| USER-STATED | PINNED只接受固定精确ref | ref缺失或不可用时阻断，不静默替换。 |
| USER-STATED | 攻击结果不能理想化反推配置有效性 | 只有同一精确target、同一AttackRun的Host合法终态及明确配置归因才能更新last-known-success/preferred；panic、失联或缺事实不得判坏或判永久有效，且不依赖重启恢复旧Session。 |
| OPEN | AUTO同target候选排序/平局规则、交互超时值、repository精确接口；SDK UI↔worker通信工具的自定义程度 | UI↔worker是后续SDK需要，不在本轮造API。Desktop endpoint角色已选择：worker是Ktor RPC server，Host是client并拥有child/client；loopback随机端口、bootstrap先于插件加载/日志启动、一次性token及单连接约束均已定。实施必须用官方Ktor auth hook在WebSocket upgrade前强制认证；若不能满足则停止carrier，不接受无认证连接。Kotlin 2.4.20与kotlinx-rpc 0.10.4官方兼容已确认；各carrier实际实现仍须在实施中验证。Log4j2及Android AIDL/Ktor server-client topology为design choice，不等于实现通过。 |

决策06原版及H1–H5各自已经过的批准只证明其历史基线，不能代替本次认可。2026-11-28跨批修订现已完成独立critic关闭并获用户认可，成为后继exact design的需求/架构authority；它仍不授权任何replacement production source，也不代表AIDL、AVD或真机证据。

## 1. 约束与最简基线

### 1.1 默认信任模型

插件是用户主动安装的可信代码，和IDEA插件一样与Host共享应用权限；ClassLoader用于模块化，不是恶意代码沙箱。安装即允许代码/UI/native运行。首版只做ZIP路径安全、文件hash、descriptor/API/target/ABI/依赖校验、安装代码提示、崩溃隔离和safe mode。签名、来源信誉、细粒度permission/grant可后加，但不阻断核心架构。

### 1.2 最简架构

```text
PluginManager
├── PluginDescriptor / ContentModuleDescriptor
├── PluginInstaller / filesystem scanner / disabled state
├── DependencyResolver / PluginClassLoader
├── ExtensionArea
├── ServiceContainer
├── PersistentStateStore
├── PluginUiHost                    GhostLock addition
├── HostStorage / ConfigurationCatalog  GhostLock addition
├── ArtifactManager                 GhostLock addition
├── MiddlewareRunner                GhostLock addition
└── AttackRunCoordinator / RunHost Session GhostLock addition
```

不增加通用Contribution facet、全局Object Store、全局catalog transaction、每对象capability权限或热更新框架。

## 2. 候选裁决

| 候选 | 结果 | 理由 |
|---|---|---|
| 继续决策05自创运行时 | 拒绝 | 需要自行证明facet映射、generation、grant、lease、serializer/native resolver，超过真实需求。 |
| 只保留当前Diagnose v1逐步扩展 | 拒绝 | 仍无法支持正式第三方插件、Provider/UI/多target。 |
| IntelliJ-style模型 + 少量GhostLock扩展 | 选择 | 大多数语义有成熟文档/实现可参考，自创面最小。 |
| 每插件独立APK/OS沙箱 | 延后 | 当前可信插件前提不需要承担安装/Binder/Desktop差异。 |

## 3. Plugin、Content Module与依赖

### 3.1 Plugin

Plugin是安装、版本、启停、更新与资源归属单位；内置和外部插件进入同一个PluginManager。Descriptor包含id、整数versionCode/展示versionName、Host API范围、target variant、main module与content modules。Host API范围和plugin dependency versionCode范围是两种独立合同。

`.glplugin.zip`是明确可修改的ZIP安装事务包，不等于运行时Plugin identity。默认一个包携带一个逻辑Plugin；组包可以携带多个独立Plugin并一次验证、解析依赖和原子安装，安装后仍按各自id/version启停、更新和卸载。组包关系不创建父子生命周期，也不使通用Tool隶属某Backend。

### 3.2 Content Module

Content Module直接参考IntelliJ modular plugin：它是同一逻辑插件内部具有完整descriptor fragment、依赖、ClassLoader和装载条件的模块，不是可独立安装的子插件。每个fragment自己拥有code、points/extensions、services/state、native/resources/i18n；未加载module的任何声明都不会注册或解析。普通插件只写main；共享contract、AttackDefinition关联的UI贡献、平台/ABI实现或可选integration需要时才增加content module。

```text
backend43499 plugin
├── main / contract             required; configuration type + repository point
├── attack-definition           required; ordinary contribution + root attack operation
├── extractor-integration       optional; Middleware, depends on extractor plugin
└── native-android-arm64        target module; Kotlin/JNA/C++ product
```

首版只支持`required|optional`和target条件，删除尚无consumer的on-demand。main固定required；required module闭包失败则插件不可用；optional module只有在target与全部plugin/module dependencies满足时整片加载，否则整片跳过。可选依赖必须放进optional module，不能让main contribution引用缺失API。plugin依赖以inclusive整数versionCode范围解析。依赖安装不静默发生；enable/disable/uninstall/update展示reverse dependents。当前运行周期不热增删module。

### 3.3 ClassLoader

平台ClassLoader提供Java/Kotlin/Compose/GhostLock SDK。Plugin主ClassLoader看见平台与required dependencies；content module可有自己的child loader，按声明依赖看见API。Android adapter在安装阶段先把DEX/JAR code roots封存为只读、再用`DexClassLoader`加载；Desktop adapter使用隔离的JVM class loader。文件一经装载不覆盖，更新安装到新版本目录。实现通过ExtensionArea/ServiceContainer取得；不鼓励反射私有实现，但不把可信插件间调用包装成安全capability系统。

## 4. Extension Point与Extension

Plugin/Module仍使用已实现的Extension Point、Extension和dependency admission。Tool公开Operation且无UI；用户可选择的外部Source/Provider在Host输入流程贡献自己的Compose UI，并向Host configuration source point产出typed Document或受管Artifact；仅auto-generated/core-hosted与Host builtin source可省自定义UI。普通Plugin还可贡献`AttackDefinition`，把一个普通root Operation、typed request assembler、generated request/source slots与可组合UI贡献关联给Host。AttackDefinition不是Plugin类型、不拥有产品terminal，也不直接枚举Provider或取得任意worker RPC。Host按type/domain和exact PluginSet发现Source，拥有AttackRun admission、Session控制与状态展示。专用type repository继续拥有配置语义与持久化；Artifact-only无需repository。

## 5. Services、公开operation与插件间调用

ServiceContainer直接参考IntelliJ application/project service，提供Host、plugin、UI_SESSION与RUN_SESSION scope。已删除的PREPARATION_SESSION/Preparation API不再列为ServiceContainer scope；Host物理carrier仍保留`IRunHost.prepare`用于worker bootstrap、文件托管和资源准备。Descriptor声明interface/implementation/lifecycle；按scope懒实例化、逆序关闭。

插件依赖调用优先使用typed service或extension interface。需要被其他插件或Custom发现和动态调用的正式功能统一贡献到`ghostlock.operationSurface`；不再存在`scriptVisible`、`ScriptBindableService`或另一套脚本专用API。每个攻击root Operation必须位于显式声明的surface，并把核心攻击入口以及作者承诺公开的NativeBinding/JNA入口放在其公开typed interface上；Tool把承诺公开的功能放入surface，Extractor Tool还公开内容/算法目录并把每个算法指向正式operation。私有helper不因注解扫描意外公开。

插件源码用`@GhostLockOperationSurface(localId)`和`@GhostLockOperation(localId, domains)`标注公开interface/method；full surface id由声明plugin id加local id派生。`:plugin:operation-ksp`在编译期生成operation descriptor、动态dispatcher及普通extension声明，插件构建约定把生成fragment合入最终descriptor；运行时只读取这些显式产物，不做classpath扫描或反射猜测。公开业务合同统一为一个serializable request Q和`OperationOutcome<Result>`，普通Kotlin调用者与Lua/JS generated dispatcher最终调用同一个RUN_SESSION Operation实现，不复制业务逻辑。Host每Session以`execute(request, hostCommands): Flow<WorkerEvent>`承载调用：HostCommand限Cancel/DecisionResponse，WorkerEvent限Started/必要Progress/DecisionRequest及最小Session结果/terminal事件；内层decision仅在该调用内双向往返。该消息流是目标Transport合同，不代表当前插件已有DecisionRequest发起能力：H5 `method(Q)`路径未发现可触达入口，因此插件侧发起映射为独立exact blocker/NOT_RUN，不增造API。kRPC提供call correlation/cancellation，不新增Operation参数、OperationControl、route/router、direction envelope、generic correlation或replay。Operation方法仍为`method(Q)`，既有OperationRegistry/KSP/OperationOutcome与产品fact合同不变。

`NativeMemory`、指定地址写及插件选择公开的JNA mapping方法都是普通operation：Custom可以一步调用；64-bit地址使用精确unsigned integer投影，不经过JavaScript Number。实际JNA对象、pointer、load/call/close仍由提供者插件拥有，Host只注册、查找和路由operation，不代替插件执行native。安装插件即信任这些公开operation，不增加per-call grant/capability permission；Host也不自动重试默认非幂等的native操作。

## 6. Compose UI与i18n

Host的KMP Compose shell持有source picker、AttackRun提交、Session状态/停止控制、navigation与统一MessageRegistry。AttackDefinition关联的UI只提供领域输入/参数/展示贡献；可选外部Provider须在Host输入流程显示自己的Compose UI，自动生成/core-hosted/Host builtin source可省略，Tool没有UI。插件UI代码在主进程与Host共享受信PluginSet；攻击Operation/native在worker以冻结输入运行，不能把Compose对象传过去，也不能从UI取得任意worker RPC。UI session与已接受AttackRun的Session lease独立，UI关闭不替run清理。Host不解释插件字段，Provider不从core取得特殊coordinator。

## 7. Persistent State、Configuration与Artifact

### 7.1 Persistent State

普通CPU、尝试次数、route等设置采用IntelliJ `PersistentStateComponent<T>`职责：插件拥有state class/default/validation/UI，Host负责namespace、序列化、原子保存、恢复和observable state。首版固定使用`kotlinx.serialization` JSON；state class只需`@Serializable`，Host从声明插件的同一ClassLoader取得编译器生成的serializer，不要求插件手写codec，也不为每个setting建立immutable revision generation。JSON保留为namespaced可检查文件，原子替换并隔离单文件损坏。

Load Configuration按root request schema中生成的多个source slot选择或产生输入，临时选择以slot identity映射给AttackDefinition-associated input assembler；组装后的唯一typed request `Q`仍是运行ref authority，KSP collector提取refs，Host冻结后跨进程传编码值与文件，不传UI object。Provider生产/提取/下载及提交在Load Configuration完成；Run只读取已完成refs与options并构造、校验、冻结Q，不启动Provider。43284当前build-time `.incbin` KO仍嵌在native且不由Host冻结为外部ArtifactRef；只有单独批准的未来外部KO选择迁移才使用受管ArtifactRef。

### 7.2 Configuration Repository与Host Catalog

可导入、提取、共享、导出或独立更新的profile/config进入一个Host catalog，但Host不实现其业务CRUD。定义`configurationType`的插件同时贡献一个repository/persistence实现，集中注入该类型的create/read/update/delete、bytes↔Document、校验、原生导入/导出、编辑/fork与metadata投影逻辑。Document只需继承公共marker或使用公开annotation；首个未发布版本不为兼容旧schema增加version adapter。Host向repository提供受控文件目录、metadata database/catalog transaction、staging/fsync/atomic rename、digest、picker和只读安装资源句柄，并负责事务终结；Host不解释字段、格式或编辑语义。

配置文件bytes是内容authority，内存Document只是一次解码快照。导入默认保留插件确认接受的原始bytes，包括注释、顺序和用户可读格式；提取或结构化编辑若产生Document，由同一repository序列化成文件后再提交。普通原生格式导出是repository经Host picker执行的配置动作；额外格式可以由同插件组的普通UI贡献提供，但不得迫使普通用户在“攻击”和“保存配置”之间选择平级任务。

package附带配置、用户导入、Middleware输出和编辑结果进入同一查询视图，但不强制同一物理位置：package-backed record的bytes留在插件只读安装目录；Host-owned record保存为用户可管理文件。编辑package record先fork为Host-owned revision。卸载data-only插件只使其package records unavailable，不删除Host-owned导入、提取或fork结果。损坏隔离到record；攻击中的未知结束只进入attempt history，不改变配置有效性。

需要耐久结构化配置时，configuration type、Document marker/class及repository由type owner contract module声明；SDK/Host-owned `ghostlock.configurationSource`接收Provider source contribution，外部Provider和data-only插件依赖共享type contract，AttackDefinition不依赖Provider实现。

Extractor Tool必须贡献可读取的`ExtractionCatalog`：列出稳定content id、输入/输出类型、可用algorithm id及完整`surfaceId + operationId`。PluginSet构造前验证operation属于Extractor绑定surface且类型匹配。Middleware和Custom都调用同一operation；目录是描述，不保存第二份算法。面向用户的导入请求、参数和结果保存由Tool之外的Host-owned task shell及普通UI/source贡献负责。

Data-only插件可以只有descriptor、resources和bean extensions，无DEX/DSO。它向Host configuration-resource point注册resource；Host用configuration type owner的repository投影只读package record，编辑时fork为Host-owned文件。data-only插件不重复实现repository，也不把安装目录变成第二套用户配置存储。

### 7.3 ArtifactManager

KO、固件、原始输入、脚本、WebUI bundle、编译输出等大字节由ArtifactManager保存为namespaced文件；metadata/index与payload分离。Picker import/export由Host平台adapter处理，插件不直接依赖Android filesystem URI。

## 8. 安装、启停、更新与恢复

```text
.glplugin.zip
  -> staging extract
  -> descriptor/path/hash/API/target/ABI validation
  -> atomic rename to plugins/<id>/<version>-<target>/
  -> refresh installed plugin list
```

文件系统展开目录是installed payload权威；源ZIP是用户文件或有界download cache，不是运行前提。插件列表可通过扫描目录重建；每plugin selection文件记录当前选定版本/来源/last-known-good。`disabled-plugins.txt`每行只记录禁用id，和IDEA一样是独立恢复状态，不要求所有事实进入单一catalog transaction。

内置插件不走Host私有注册捷径。APK/App bundle携带普通`.glplugin.zip`；首次启动或内置版本升级时，PluginManager把它复制到staging并执行同一验证、展开、原子安装和版本选择。源ZIP只是可重新播种的应用资源，不是runtime读取位置。

安装/更新新版本不覆盖活动目录。当前PluginSet在App/Host启动或明确reload时解析并固定，并持有其成员安装目录直到PluginSet关闭；独立RunHost持有自己的精确版本目录直到run关闭。更新、启停、依赖改变在下一PluginSet生效，卸载仅先取消选择并把仍被持有的目录标记为延迟清理；不建立全系统generation lease。Safe mode在加载外部插件前读取disabled/crash marker，启动minimal Host/plugin manager。

Selection按plugin id分别原子写：安装目录已提交但selection失败时旧selection不变，新目录只是installed-unselected；builtin缺selection由minimal Host按bundled compatible版本补选，external不自动猜版本。单个selection损坏只隔离该plugin；disabled文件整体不可读时本次启动不加载external plugins并要求显式修复。新set到达Host ready后才更新last-known-good，失败时safe mode只提供显式rollback。

Builtin与外部插件的运行路径相同，区别仅是seed位置、默认enabled、removable和更新来源。

## 9. Native约定

插件源码包含C/C++；DSO/KO/DEX/ZIP只在build目录产生。产物约定：

```text
native/<platform>/<abi>/libname.so
```

Host在安装时验证路径、hash、目标ABI及必要的ELF基本信息，并向插件提供自己的安装/native目录：

```kotlin
context.pluginPaths.nativeLibrary("backend43499")
```

插件Kotlin/JNA自行声明mapping、load/call/close。Host不绑定symbol、不持有pointer。首版不设计DT_NEEDED allowlist、native lease或跨插件native permission；真实冲突证明需要时再增强。

## 10. Tool、Source、AttackDefinition与运行控制

Tool是无UI的正式Operation和可选catalog。可选外部Source/Provider是Host输入流程中的typed贡献，必须提供自己的Compose源界面；只有自动生成/core-hosted/Host builtin source可省略。Source可调用Tool，产出正确的Document或受管Artifact。Host将Document交给唯一type repository作验证、序列化/导入及原子发布，Artifact交给ArtifactManager；warning先确认、partial至多DRAFT、失败零发布。Host既有配置和用户导入是source picker内置入口。43499的AUTO先查精确target的READY候选，缺失才提供兼容source；不把这个规则强加于43284/98260或普通Operation调用者。43284当前build-time `.incbin` KO仍嵌在native，Host不将其冻结为外部ArtifactRef；只有单独批准未来外部KO选择迁移才用ArtifactRef，不转成KO ByteArray/Document。

root `@GhostLockOperation`的单一typed request`Q`是该次execution的完整唯一业务输入：插件参数、配置/Artifact refs、`PayloadDefinition`和`FinishDefinition`都在Q内。AttackDefinition只引用这个普通Operation、typed assembler、generated binder/source slots和可组合UI贡献，不复制Q或建立第二份ref列表。Host接受攻击任务时用当前UI/source选择与Host Payload/Finish状态一次组装Q，generated binder一次编码并收集所有受管refs；AttackRun冻结Q、collector指向的exact files/digests、PluginSet/module closure、locale/domain。worker由同一binder预解码/注入typed Document后调用同一普通Operation；owner/type/digest错在service/native构造前拒绝。运行identity与decision association只是基础设施metadata，不能携带第二份业务值。Host物理`IRunHost.prepare`仍只表示跨进程资源准备，不建立通用插件prepare。

Custom直接调用攻击root Operation时也提供完整Q；若合同允许可显式使用empty Payload/Finish。它只取得现有`OperationOutcome<Result>`，不进入AttackRun、不生成产品terminal，也不受新增per-call权限系统限制。Operation内部编排core、step/race retry、Payload、Finish与domain cleanup；目标Host每Session双向execute Flow承载WorkerEvent.DecisionRequest与HostCommand.DecisionResponse，但当前H5插件没有DecisionRequest发起入口，该映射是exact blocker/NOT_RUN。dismiss/UI不可用/deadline/Host loss保守Stop。外层overall rerun只在前一Session Finished后创建successor并复用同一AttackRun冻结Q；旧AttackRun已terminal、Q变化、新boot auto attack或新外部调度都创建新AttackRun。Session Finished封存本attempt的root/Payload/Finish/domain cleanup/decision/carrier与资源事实，不发布产品terminal。AttackRun仅在决定没有successor后，以全部attempt历史合成并恰好一次发布产品terminal。日志继续走现行`RunHostLoggingRpc`，不进入Operation outcome或产品projector；kRPC负责调用关联/取消，不新增通用route/router/envelope/replay框架。

## 11. 多target与包体

参照IDEA target platform，code-bearing插件按Android ABI或Desktop OS/arch发布thin variant；同plugin id/version可有多个target artifact，安装只选择当前目标。Universal data-only插件不分ABI。Multidex/JAR roots由descriptor有序列出；不设置此前拒绝的固定ZIP/entry/manifest/解压大小合同上限，CRC只作ZIP容器检查，普通文件仍有manifest hash。

## 12. 迁移顺序

<a id="cross-plan-supersession-audit"></a>

### 12.1 过去计划的处置

| 既有计划/实现 | 当前处置 | 保留 | 被取代或必须重做 |
| --- | --- | --- | --- |
| 决策06 Plugin/Module/Dependency/Extension/Service | 保留 | IntelliJ式组织、可信安装、固定PluginSet、ClassLoader、scoped service、safe mode | “一个ZIP只能是一个Plugin”扩展为安装事务组包；不增加真正子插件生命周期。 |
| SDK H1/H2/H2.5 | 保留 | manifest/module identity、依赖解析、ExtensionArea、ServiceContainer、公开Operation/KSP、native owner | core point bean从Backend/Preparation/Extractor/Custom迁移为Tool/Source/repository与Operation贡献；曾定义的Consumer bean只是当前SDK-R1实现事实，后继AttackDefinition representation由Host exact mapping决定。 |
| Host H3 | 部分保留 | KMP Compose宿主、UI_SESSION owner、PluginContext、i18n基础 | 顶层Backend/Custom UI枚举作为历史实现被取代；Host拥有任务shell/AttackRun状态与产品terminal，插件只贡献组合式领域UI，Tool UI删除，Provider UI由Host source flow承载。 |
| Host H4 Configuration/Artifact/Preparation | 目标被实质取代，源码作为迁移基线 | Host物理文件、catalog、package projection、artifact大字节、staging/原子提交和lease可复用 | Host generated serializer、canonical JSON内容authority、Host通用CRUD、Preparation直接发布typed value和Importer/Exporter分离合同必须由plugin-injected repository/file authority替换。 |
| Host H5 PluginRunRuntime | 部分保留 | exact closure、materializer、PluginPaths、RunResources、OperationRegistry、RUN_SESSION和逆序cleanup | JSON ConfigurationSnapshot、Backend primary outcome即总结果、无RunTransport、Payload/Finish不进入v2 run和逐Operation fact作为产品模型被取代。 |
| 原H6 exact design | 由2026-12-05 AttackRun/Session authority取代，并按本纠正恢复有限双向execute控制 | App UID/Shizuku现有carrier、PFD私有workspace、bind/close/destroy/death物理生命周期、Diagnose走普通builtin插件路径、已实施logging RPC | 通用Consumer全运行页、StartedAck、durable worker terminal snapshot、startup/reboot reconcile、primary Operation terminal与固定identity等旧目标均已取代；每Session `execute(request, hostCommands): Flow<WorkerEvent>`只恢复Started/必要Progress/DecisionRequest/最小结果terminal及Cancel/DecisionResponse，不恢复快照、reconcile、reconnect/replay。Operation仍为`method(Q)`。Session Finished只封存attempt事实，AttackRun在没有successor后恰好一次发布产品terminal。DecisionRequest流是目标Transport合同，当前H5插件无可触达发起入口，故映射exact blocker/NOT_RUN。每个平台须证明插件安全清理后worker自终止且owner可观察退出；崩溃死亡仅证明cutoff，cleanup仍UNKNOWN/FAILED；单独强杀属可能不安全的非正常非成功处置，不能证明cleanup安全或carrier受支持。未确认cutoff则Cleaning中保留lease/resource/slot并阻止successor。App UID、Shizuku、Desktop证明不足均为exact blocker/NOT_RUN。 |
| runtime-foundations旧BackendDefinition/Flow | 部分历史、部分仍有效 | Host Payload/Finish authority、root script协议、产品成功与失联保守语义 | static BackendDefinition/catalog与Host公共Flow不恢复；Flow只可作为插件内部编排实现，旧重启恢复不进入新Session目标。 |
| datastore-runtime / typed DataStore | 部分保留 | 应用设置、普通插件settings、Payload与Finish的小型typed state及UI进程单writer | profile/configuration Document不进入DataStore；其分发、导入、提取、编辑和选择转由configuration repository + file/catalog。 |
| plugin-followups `gl-9lz` | 需求保留，旧exact design取代 | profile可独立分发、按configuration type/domain或AttackDefinition输入合同匹配、data-only包与用户数据统一查询 | Host typed Document/`ConfigurationManager`与旧Provider角色改为Host source point、type repository和file authority。匹配由稳定的配置类型/执行域或当前AttackDefinition输入合同决定，不再依赖Consumer角色。 |
| BXP3-B1 builtin Diagnose | 当前production基线，未来接入取代 | `.glplugin.zip`、插件Kotlin/JNA/native owner、现有carrier与builtin seed经验 | format-1 BackendDefinition/Flow、旧wire/log callback和Diagnose专用装配不进入新H6；目标为普通builtin Plugin contribution + AttackDefinition + ordinary Operation。 |
| runhost-foundations / diagnose-handoff | 物理基线保留，业务wire取代 | App UID/Shizuku生命周期、PFD、process-death UNKNOWN、native/handoff资源终结 | static backend/profile/RunReport、同APK Flow/JNA owner、专用callback不定义新业务合同；目标改为Host-owned AttackRun、包含Payload/Finish的完整Q、bounded RunHost Session及窄decision control。 |
| diagnose-stress候选 | 场景需求保留，方案重开 | producer churn、动态FD、drain、>10 MiB、stop/cleanup压力判据 | 按AttackRun/Session、ordinary Operation和独立logging adapter重开场景与验证；不继承`DiagnoseFlow/BackendDefinition`、自研LogHub扩建或旧业务wire方案。 |
| logging-runtime自研LogHub目标 | 后继迁移取代，当前源码暂留 | 当前已实现日志能力和真实caller作为迁移需求/回归基线 | 不再把LogHub扩成通用logging framework；需先评估成熟库，再只写plugin/run context、cross-process/native/shell/Compose/Logcat adapters。 |
| data-only package设计 | 保留并修正 | package bytes留只读安装目录、统一catalog投影、卸载后unavailable、编辑fork | 解析/CRUD不由Host serializer负责，统一调用configuration type owner的repository。 |
| Custom公开Operation设计 | 保留 | 无脚本后门、所有可调用能力走正式Operation、可深入NativeBinding/JNA公开方法 | Custom保留为普通Operation调用者，不创建AttackRun或产品terminal；它仍不能反射未公开实现。 |

本矩阵中的`Consumer`与`RunTransport`只描述SDK-R1或旧实现沿革，不是当前目标的业务角色或新合同。

### 12.2 新迁移顺序

1. 2026-11-28跨批修订完成作者自检、critic关闭和用户认可；决策06原版批准不能代替本次批准。
2. 用IntelliJ-style descriptor/model替换尚无production Host consumer的旧v2 schema/API/testkit/convention；不做决策04/05 adapter。
3. PluginInstaller、filesystem scan、disabled state、DependencyResolver、PluginSet。
4. ExtensionArea、ServiceContainer、PersistentStateStore fixtures。
5. Compose PluginUiHost与最小KMP shell。
6. 已实现的Configuration/Preparation H4与Run H5作为迁移基线冻结；先完成§12所列合同差异设计，不继续扩张旧API。
7. 用plugin-injected configuration repository、Tool/Source contributions和Host task shell/AttackRun/Session contract替换未发布旧业务接线，并迁移H4/H5 callers；不冻结Consumer bean或完整运行页schema。
8. 按2026-12-05 AttackRun/Session authority完成Host exact mapping：普通AttackDefinition→Host AttackRun→bounded RunHost Session；四态所有出口经Cleaning，cleanup至多一次且一定尝试；run control与Android/Desktop carrier只承载Session所需能力。保留logging RPC，不引入重启恢复、daemon、worker pool、并发root、任意UI RPC、自动重连或通用重试框架。获批后才迁移Diagnose并同批删除`diagnostic-v1`。
9. 按 logging-runtime 现行设计使用已选Log4j2，先完成库兼容性研究与当前日志功能对照，再接入 Host/SDK/logging adapters 并删除LogHub；不重开library选择。
10. 43499 Host source/Provider/Extractor Tool纵向完成后，再做43284、98260及Custom普通Operation调用路径。

每个`plugin/packages/<name>/`有独立Gradle build script、unit/conformance/integration tests和`.glplugin.zip`产物。Host/App不持有公共backend native实现。

## 13. Fitness functions

- descriptor、content module、required/optional dependency、target variant、cycle、reverse dependent、builtin/external同路和安装事务组包；
- Extension Point/Extension、scoped Service、Persistent State、固定PluginSet与活动session/run持有旧精确closure；
- Tool无UI；Host task shell/AttackRun拥有运行控制与产品terminal，插件只提供组合式输入/展示；Provider source UI由Host source flow装配；Android/Desktop共享UI/i18n合同；
- configuration repository独占CRUD、bytes与Document转换、校验、导入导出和编辑语义；Host只提供受控文件/catalog事务且不存在第二个typed JSON authority；
- package-backed、import、Middleware输出和fork进入统一查询视图；卸载、损坏、selection missing和活动snapshot遵守各自物理owner；
- AUTO/PINNED、warning确认、partial draft、total failure与last-known-success只按§7.2和§10的最低语义执行，未知中断不得反推配置有效性；
- Operation/KSP typed与dynamic调用同一实现，Custom只能调用正式surface且可到达插件公开的NativeBinding/JNA operation；
- Extractor内容/算法目录与operation descriptor一致，Middleware与Custom不复制算法；
- AttackRun冻结包含Payload/Finish的单一完整root Q、collector所指配置/Artifact文件与精确closure；插件Kotlin/JNA独占native binding；
- AttackDefinition是普通贡献且只引用普通Operation；Custom直调只得OperationOutcome，Host AttackRun才拥有Payload/Finish、retry/stop、cleanup与产品terminal；
- RunHost Session遵守Starting→Running→Cleaning→Finished；Finished只封存本attempt事实，AttackRun仅在无successor后发布唯一产品terminal；所有退出经Cleaning，cleanup至多一次且一定尝试，未确认access cutoff时保留资源/lease/slot、禁止释放和successor；
- logging RPC保持独立Host内部合同，不拥有run结果；run control不预定execute Flow、route/router、snapshot或重启reconcile，也不把文件内容复制进消息；
- 无足够root/Payload/Finish/cleanup事实时保持保守非成功；不从日志、progress、Operation success或重启残留补造产品terminal，不自动重连、replay或retry；
- H3–H5迁移资产通过caller replacement复用；旧Backend/Preparation typed JSON、primary outcome产品终态、日志callback和无Transport合同不得重新成为production authority；
- Android Binder/PFD、App UID/Shizuku、Desktop、AVD与真机仍属后继H6门；各carrier须证明插件安全清理后worker自终止、仍存活owner观察退出及Host失联截止；崩溃死亡观察不证明cleanup安全，强杀不构成正常支持证据，不足即exact blocker/NOT_RUN；本次文档验证不得冒充实现或设备证据。
