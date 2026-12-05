# Host v2 replacement design：保留迁移资产，重做业务接线

## 0. Authority与当前状态

本设计依赖[P-BACKEND-X-002/决策06](../plugin-architecture/design.md#p-backend-x-002-decision-06)。原Decision06 Host输入及H1–H5历史批次曾获批准并已产生实现；该批准只证明历史基线，不授权2026-11-28 replacement合同、caller migration或任何新的production source。

用户在H6批准前取代了旧`Backend + PreparationTool + Host typed JSON + primary Operation terminal + no RunTransport`目标。旧H3–H6 exact正文从现行authority移除，由Git历史和[跨计划取代矩阵](../plugin-architecture/design.md#cross-plan-supersession-audit)保留沿革。2026-12-04用户明确要求“先把v2插件系统和sdk接入生产”，恢复gl-sbg/H6 exact design工作；随后又要求Host内部kotlinx-rpc以日志为首个真实消费者，并明确每run execute RPC与session-scoped日志RPC边界。最终定点critic已PASS、两项finding CLOSED；用户另行授权面向日志需求的Host内RPC实施，但不扩展未来插件UI↔worker SDK工具，也不等于授权完整H6插件replacement切换。`diagnostic-v1`仍是唯一production truth；除该日志RPC范围外的production source、AIDL cutover、AVD及真机均NOT_RUN。

## 1. 已实现且可复用的Host资产

### 1.1 H1/H2/H2.5

- expanded installed directories、filesystem scan、selection/disabled state、固定PluginSet和safe mode；

- required/optional dependency、module loader、ExtensionArea、ServiceContainer、PersistentStateStore；
- format-2 exact plugin/module/extension identity、Operation/KSP基础和plugin-owned native path。
### 1.2 H3

- Android/JVM共享的KMP Compose宿主；
- PluginContext、UI_SESSION owner、统一i18n/message基础和精确generation retention；
- Composition detach后逆序关闭session的物理生命周期。
旧Backend/Custom顶层枚举、Tool页面和固定Host攻击结果布局不是未来合同。

### 1.3 H4

- 受控文件目录、package resource projection、metadata catalog、artifact大字节文件、staging、digest和atomic commit；
- immutable snapshot/lease、卸载后package unavailable和活动snapshot继续可读的物理能力。
旧Host generated serializer、typed JSON内容authority、Host通用CRUD、Preparation直接发布Document及独立Importer/Exporter所有权不是未来合同。

### 1.4 H5

- exact dependency closure、verified materializer、PluginPaths、独立PluginRunRuntime和module loaders；
- RunResources、OperationRegistry、RUN_SESSION service、有限stop和逆序cleanup；

- 平台中立`HOST`与Android专用`SHIZUKU_SHELL`执行身份。
旧JSON ConfigurationSnapshot、Backend primary outcome即产品结果、OperationFacts充当产品模型、Payload/Finish排除和“不需要RunTransport”不是未来合同。

## 2. Host当前职责

Host只承担平台和物理owner：

- 安装、PluginSet、ClassLoader、Extension/Service/State生命周期；
- KMP Compose环境、navigation、platform adapter、MessageRegistry和UI session controller；
- configuration受控文件、package roots、metadata DB/catalog transaction、picker、staging、digest和atomic commit；
- Artifact文件存储与immutable snapshot；
- frozen run、Payload/Finish、RunAttempt、RunTransport、Android carrier、workspace和终态持久化；
- 成熟logging library的plugin/run/session、IPC、native/shell、Compose、Logcat和diagnostics薄adapter。
Host不承担configuration字段语义、bytes与Document转换、插件页面布局、插件native binding、脚本反射后门或攻击核心编排。

## 3. Plugin接入目标

Host拥有任务入口、统一catalog/source picker、受控文件动作、Run提交与大型runtime modal容器；Consumer拥有完整Compose运行页和自己的decision dialog，可嵌入匹配的Middleware/Provider UI以及Host提供的进度、日志视图组件。普通用户按选择/导入/提取/微调/导出/运行操作，不见插件流水线。可选择的外部Provider在Host Load Configuration流程贡献自己的Compose UI并产出typed Document或受管Artifact；仅Host/KSP实际生成的内部入口与Host builtin existing/import可省自定义UI。Tool无UI。Core不枚举或调用Provider，Host按type/domain在exact PluginSet发现它。UI插件代码在主进程，攻击/native在worker；不跨进程传Compose对象。

只有需要耐久结构化配置的type贡献唯一repository，负责CRUD、bytes/Document转换、验证、导入/导出、编辑/fork及metadata。Host提供受控文件、catalog transaction和picker。插件可显式选择SDK简单持久化/序列化默认实现，语义owner仍为type插件；不引入强制StorageCodec插件或Host第二份typed JSON authority。Artifact-only output走ArtifactManager。

## 4. UI与配置选择

Consumer页面组合自己的options、配置行和匹配的Provider/Middleware UI；Host提供统一catalog查询、picker、source session及提交入口。43499 `AUTO`先查同一精确target fingerprint的READY compatible verified/preferred record；无候选才展示兼容source。`PINNED`固定exact ref缺失即阻断。Provider Complete经repository保存，warning先确认、partial只可DRAFT、failed/cancelled零发布。用户导入经Host picker及repository.import保留被接受原bytes；既有配置是Host内置source入口。该选择规则只约束其真实43499 caller，不要求所有Consumer执行43499流程。

## 5. Attack run目标

Load Configuration按root request schema中生成的多个source slot选择或产生输入，临时选择以slot identity映射给Consumer assembler；由此组装出的Q仍是唯一运行ref authority。Provider生产、提取、下载与Document/Artifact提交均须在Load Configuration完成。Run只读取已完成的slot引用和Consumer options，经assembler构造Q、由generated binder校验编码并冻结；Run不得启动Provider生产、提取或下载。`Q`内含ConfigurationRef、ArtifactRef与选项；KSP现有`EncodedOperationRequest`收集refs，Host校验并冻结，不另存`ConsumerLaunch`/`OperationInvocation` ref列表。worker用同一生成binder在单参数`method(request)`调用前从冻结文件预解码并注入typed Document，owner/type/digest错在service/native构造前拒绝。Host冻结exact closure、Payload/Finish与locale/domain；接受后独立run lease和modal存活到terminal/UNKNOWN disposition及cleanup。Android现有物理`IRunHost.prepare`保持资源准备含义，不引入通用插件prepare。43284当前build-time `.incbin` KO仍嵌在native，Host不将它冻结为外部ArtifactRef；只有另行批准未来外部KO选择迁移时，才经Load Configuration产出并提交ArtifactRef，也不强制ByteArray/Document。root Operation可被Custom调用，但产品成功由实际Payload/Finish与cleanup事实决定。

## 6. 每run execute RPC与RunAttempt

Host对每个run只发起一次双向KRPC业务调用：`execute(request, hostCommands): Flow<WorkerEvent>`。`request`就是START；运行前的平台文件托管/worker bootstrap完成资源准备，不再设计独立PREPARE/START frame。`HostCommand`只保留实际反向业务动作（Cancel、DecisionResponse）；`WorkerEvent`只保留Started、必要Progress、DecisionRequest和SnapshotAvailable等业务事件。kRPC负责通用call关联与call cancellation；本合同不造direction envelope、route、router、通用correlation、event sequence或call retry/replay。

危险攻击入口前，worker仍须向App Host durable owner取得identity-bound Started确认；只有该确认才使`RunAttempt STARTED`成立。该交互作为本run双向调用里的typed业务请求/响应完成，不是第二结果authority。普通terminal仅在必要产品事实与cleanup之后durable commit；获批的durable reboot handoff仍按既有更高优先级恢复为`REBOOT_REQUESTED`。process death、panic或无合法durable result的reboot恢复为`ABRUPT_END_UNKNOWN`；不得由日志或Operation outcome推断terminal，也不得自动retry。

日志不进入本run execute Flow。每run/session由`RunSessionOwner`统一拥有独立`RunHostLoggingRpc.connect(runId, generation, hostReplies)`调用；它在`execute`前建立，与execute共用同一KrpcTransport连接但不是跨run长期call。日志调用与execute分开，使sink/barrier不阻塞run业务Flow，同时由同一session owner协调取消和资源关闭。配置/Artifact大字节由平台文件托管和PFD/ref承载，run RPC只含Host逻辑引用及有界typed元数据。

## 7. 平台carrier与文件托管

Android保留App UID/Shizuku service启动、Binder绑定、权限/执行域核验、Binder death观察、PFD交接和授权close/destroy等物理生命周期。Binder/Shizuku adapter实现自定义`KrpcTransport` actual；每run execute与每session logging各为明确KRPC调用，不再由多组业务AIDL RPC、callback/control binder或日志AIDL承载。AIDL以对称oneway endpoint传输tagged `KrpcTransportMessage` parcel（只含String或ByteArray）；双端endpoint由`IRunHost` bootstrap同步交换。`IRunHost`只保留bootstrap、平台文件托管及worker生命周期/权限owner。单sender coroutine按顺序调用同一remote endpoint；receive callback写入无固定容量Channel。每条普通日志record保留现有8 KiB上限；整个parcel不得超过`IBinder.getSuggestedMaxIpcSizeBytes()`建议值，不定义自造固定字节数或分片。`linkToDeath`/call close终结transport。平台文件actual在logging/execute前授权/准备受管输入与worker workspace，只向RPC提供`HostedFileRef`；PFD/路径/文件内容不进入kRPC消息。

Desktop也通过平台`KrpcTransport` actual与child worker通信；攻击Consumer默认必须在child worker执行，不能在UI进程运行。同进程只可用于安全Host工具与测试。Desktop文件actual独立负责Host逻辑引用到worker可访问资源的映射；不引入Desktop执行域枚举或将Desktop拓扑写进Android wire。

## 8. Diagnose cutover

Diagnose最终是普通trusted builtin attack Consumer，走同一安装目录、descriptor、dependency、extension/service、repository、Host运行页、OperationRegistry、plugin-owned JNA/native、Payload/Finish、每run execute RPC、RunAttempt与独立logging RPC路径。Builtin差异只在seed/update/removal政策。

在全部replacement合同、Host caller migration、Android carrier测试及适用门通过前，`diagnostic-v1`保持唯一production runtime。最终只允许一次原子cutover，不保留v1/v2双production authority。

<a id="host-h6-exact-slice"></a>

## 9. H6 replacement exact slice（CDA EVOLUTION；待critic及用户认可）

### 9.1 约束、假设与仍待回答的问题

**已定约束**：[SDK-R1 replacement](../plugin-sdk-v2-exact-design/design.md)的单个typed root `Q`、generated binder/ref collector、type-owner repository与Host物理事务；[公共执行合同](../runtime-foundations/design.md)的Host Payload/Finish、一份脚本、产品终态优先级；现有`IRunHost`的App UID/Shizuku物理生命周期。H1–H5的已实现部分仅作迁移资产，不恢复旧业务合同。此处细化上层的运行交接与Android carrier，不批准生产改动。

**暂定假设**：同一run只接受一个攻击Consumer root Operation；Host一次只持有该UI session的一个活跃攻击run；consumer声明的decision类型及fallback能在manifest/admission时验证。若真实caller需要同run多root并发，须先重审单terminal与资源owner，不在实现中临时扩展。

**已定 H6-U1（Log4j2与PluginContext）**：沿用现有 Log4j2 2.26.1、`Log4jRuntime` 与 `PluginRuntimeEnvironment.loggerProvider`。`PluginContext.logger(name): org.apache.logging.log4j.Logger`仍是SDK唯一插件日志入口。App主进程、App-UID `:flowhost`和Shizuku RunHost各持本地`LoggerContext`；Logger实例和Context不跨进程。Host内KRPC日志service把不可变LogRecord从worker Context送至App Context；kotlinx-rpc不进入SDK/ABI。native helper及插件内部日志实现不属本批新增合同，历史实现细节不外推为当前目标。

**已关闭 H6-U2（首 caller 为 format-2 Diagnose）**：首版 Diagnose 不发起用户 decision；它的运行不得等待决策，也不为此新增 UI。H6 wire 保留最小 typed decision 合同供后续真实 Consumer：每个 run 最多一个未决 request；最多 8 个稳定 `choiceId`，request schema 加 choices 总编码预算 4 KiB；deadline 是 App 进程 `elapsedRealtime` 域的绝对毫秒值，允许窗口 1–120 秒。未知/迟到/重复响应忽略；用户关闭 UI、Host/Transport 失联或 deadline 到期一律选冻结的保守 fallback `STOP_AND_CLEANUP`，cancel 优先。Diagnose v2 首版不产生这些字段或请求。以后增加请求并发数、选项数、编码预算、deadline 上限或可继续危险动作的 fallback 均需基于具体 caller 重新设计，不可静默扩大。

**旧H6-U3值模型取代状态**：上一版Android v2 parcel/event enum、预算和多方法AIDL表只作历史草案，不再约束kRPC业务调用。当前Host合同以typed `request`作为`execute`调用请求，以平台文件托管在调用前准备worker可访问资源；run identity仍含`runId + generation`并进入请求、WorkerEvent和terminal snapshot。文件内容通过平台文件actual及`HostedFileRef`引用，不进入RPC帧。Android Binder/Shizuku AIDL KrpcTransport合同已选定；Desktop worker server绑定loopback随机端口，Host client拥有child/client；child先bind并回报bootstrap端口、Host验证后携token认证连接、首连成功后拒绝其它连接。认证必须在WebSocket upgrade前通过官方Ktor auth hook执行，否则停止carrier实现；kotlinx-rpc序列化与插件版本集成尚未在KMP构建中执行。terminal snapshot仍由worker durable commit后发`SnapshotAvailable`通知，App按既有identity核验后提交RunAttempt。decision约束保留前段已定的单pending/choice/deadline/fallback合同；format-2 manifest不变且不新增module字段。

### 9.2 真实调用者与冻结事务

现行App `RunSessionCoordinator → AndroidRunHostDispatchAdapter → AppRunHostClient/ShizukuRunHostClient → IRunHost.prepare/start/cancel/requestClose/destroy → RunHostBinderEndpoint → RunHostController → ProductRunPreparer`持有旧`FrozenRunInput`、backendKey/profileArtifactId、LogHub connector和v1 `Flow`结果。H5 `PluginRunRuntime`已有closure/materializer、RUN_SESSION、OperationRegistry、逆序cleanup，却尚未接到这条Android产品链。H6将旧模型的业务字段与Flow/RunReport调用方整体替换，保留bind/prepare/start/cancel/close/destroy/death及PFD所有权；不允许v1/v2并列production路由。

Host在Run提交线性点从选定Consumer的同一`Q`调用assembler、generated binder `encode`/collector并交叉检查owner、slot、type、revision、digest、domain。Host只依据collector冻结exact refs，不能附加第二个配置/Artifact ref列表；Q以冻结编码值成为一次run的请求authority。repository在同一catalog snapshot中解析每个`ConfigurationRef`为不可变file revision、common envelope和type-owner metadata；package-backed记录保持原package lease，Host-owned记录保持文件lease。Host复制精确bytes到只读run snapshot并记录size/digest；`Document`只是worker decode后的内存快照。缺失、DRAFT、unavailable、CAS过期、owner/type/target不匹配在冻结前拒绝，且不写STARTED。ArtifactRef同理冻结受管文件。Host另外冻结Payload/Finish各自独立authority、item顺序/策略与所需文件、canonical locale、executionDomain、exact PluginSet/module closure与loader order；这些是不同owner的输入，不嵌回Q，也不提供配置的第二权威。修改catalog、插件选择或UI session之后不改变已接受run。所有lease由run coordinator持有到terminal或UNKNOWN disposition且destination cleanup/FD关闭，UI detach不提前释放。

目标端`prepare`只做request结构、身份/domain、exact closure与PFD清单复核，私有workspace物化和hash/re-admission；随后worker在RUN_SESSION service/native构造前由同一generated binder核对Q/ref collector、type-owner repository run decoder预解码并填充显式`@RunDocument`。`OperationRegistry`只分派生成的单参数`method(request)`，entered call至多一次。Provider生产/下载、repository写入、catalog选优与UI Compose对象均不进入worker。

### 9.3 攻击执行、产品事实与持久attempt

攻击Consumer root执行点由Host runtime包裹；Consumer的Operation取得root原语后，通过RUN_SESSION提供的只读Host root-script artifact在该root execution point派发一次。公共writer仍只生成一份依次执行Payload→Finish并写结构化状态的脚本；Consumer不得重新解释Payload设置或拼接另一份脚本。插件拥有native/JNA及攻击安全cleanup，Host拥有Payload/Finish设置、renderer、结果codec和产品projector；无`PayloadExecutor`/`FinishExecutor`对象链。普通Custom调用同一公开Operation只得到Operation outcome，不因此产生产品成功。攻击run的primitive、script dispatch、Payload items、Finish items、plugin cleanup、Host cleanup分别保留typed事实；RunTransport phase/progress及日志均不能代替任何事实。按现行[产品终态优先级](../../specs/runhost-wire/spec.md#product-terminal-precedence)合成唯一产品terminal，`SUCCESS`必须含全部required Payload成功及必要cleanup成功；普通/安全关键Finish失败分别按既定DEGRADED/NEEDS_ATTENTION等规则处理，reboot durable handoff按原结果合同处理。

`RunAttempt`由App Host durable store单独持有，key为`runId +
  generation`，含exact
  target、所用配置refs/revisions/digests、Consumer/closure身份及状态。所有preflight失败只记录拒绝事实，不写`STARTED`。worker在危险攻击entry之前，以`StartedRequest(runId,
  generation, preparedIdentity,
  startRequestId)`经唯一RunTransport控制通道向App Host durable
  store请求一次性STARTED确认。App核对完整attempt与prepared worker
  identity，使用attempt CAS只允许该prepared execution
  claim写入`STARTED`；事务落盘并flush后才返回同identity的`StartedAck(startRequestId,
  durableState=STARTED)`。相同request
  id的重发是幂等的：已提交时回同一ACK，未提交时重新尝试同一个CAS；不同claim、旧generation、identity不匹配或已进入其它终态均拒绝，不会获得进入权。持久化失败返回明确拒绝。超时、Binder/Transport断开或ACK丢失时，worker不进入攻击；commit是否成功由App对该identity读取durable
  attempt确认，不能用日志、callback或`onStart`推断。若commit已发生而ACK丢失，attempt仍是`STARTED`并按reconcile处理。此ACK是attempt门，不是另一种terminal/fact
  callback。
`PRODUCT_ROOT`完成脚本只通过已批准的[runhost-wire reboot durable
  handoff](../../specs/runhost-wire/spec.md#reboot-durable-handoff)提供事实，不是RunTransport
  terminal。唯一物理owner仍是`data.rootscript`；结果文件、脚本和该run所需workspace由对应destination
  RunHost作为一个保留的run
  lease持有。为支持设备在callback前重启，`handoff=1`完整结果及workspace须在`RunAttempt`完成启动reconcile前保留，不能随进程死亡、Binder断开、重启或普通worker
  cleanup删除；publisher在App Host attempt metadata中保留原`runId +
  generation`、精确destination/workspace locator及预创建result object
  identity，workspace重开必须经原domain carrier读取，不能改走App路径或latest
  workspace。启动reconcile按同一identity定位该对象，`data.rootscript`在同一`O_NOFOLLOW`
  descriptor上复核device/inode/mode/object identity、bounded
  size，再调用现行纯codec校验fixed
  order、完整`complete=1`、`handoff=1`及所有request/item身份与状态；不得接受部分内容、path
  replacement、另一run/generation或仅有handoff marker。合法结果由现行product
  projector按获批优先级合成`REBOOT_REQUESTED`，不得补写`SUCCESS`。App Host以同一`runId
  + generation`对durable
  `RunAttempt`执行CAS：仍为`STARTED`时将已校验facts和唯一`REBOOT_REQUESTED`
  terminal一起持久化；已有同一合法terminal则幂等返回，任何冲突终态不得覆盖。durable
  attempt提交后才释放workspace/result与相关FD。若没有可读取的identity匹配对象，或完整性、grammar、policy、handoff校验任一失败，则没有合法complete
  script result，按同一attempt
  CAS将`STARTED`记为`ABRUPT_END_UNKNOWN`；不得从script
  dispatch、finish请求、marker、日志或中间文件推断handoff。App重启时destination仍可达且仍执行的非重启run继续保留`STARTED`并恢复观察；仅设备重启恢复路径按以上结果校验裁决。UNKNOWN提交后迟到terminal仅可附加证据，不覆写已观察事实，也不改变配置有效性或自动retry。
### 9.4 每run execute RPC、Android bootstrap与文件托管

Host每run调用`execute(request, hostCommands): Flow<WorkerEvent>`一次。请求是START，PREPARE不是run RPC method/frame；平台文件托管在调用前完成worker bootstrap和冻结文件准备。kRPC负责调用关联与call cancellation；HostCommands和WorkerEvent只表达本run业务事件，不套通用消息封套或自定义router。Android `IRunHost`/Shizuku职责退到service bootstrap、执行域核验、KrpcTransport actual、PFD handoff、death观察与授权生命周期；不以多方法AIDL再复制run business/control/event语义。App UID/Shizuku共用metadata校验、private workspace materialization、hash/re-admission与PluginRunRuntime。所有PFD仅由Android file hosting actual持有/转交；RPC字段只引用Host逻辑文件身份，不解析App private path，不含文件bytes。Desktop以child worker承载攻击Consumer，平台文件服务和KrpcTransport actual内部映射Host引用，不进入Android wire或插件ABI。

日志由同一KrpcTransport连接上的独立session-scoped `RunHostLoggingRpc`调用承担；`RunSessionOwner`在每run execute前，以该run的`runId + generation`建立并统一持有，具体合同见§9.6和logging-runtime；它不并入execute Flow。

### 9.5 UI、日志与Diagnose单线cutover

Host提供runtime modal容器、可嵌入progress和按plugin/logger/session过滤的Compose日志视图及decision挂载点；Consumer拥有运行布局、文案与typed dialog，并可嵌入Middleware/Provider UI。UI关闭不关闭run，decision fallback仍执行。App主进程、App UID `:flowhost`、Shizuku RunHost各持独立Log4j2 Context；Host内`RunHostLoggingRpc`及其barrier合同见§9.6/§9.9，日志不进入run `WorkerEvent`或HostCommand、不更新RunAttempt、不参与产品terminal。SDK未来需提供Host托管UI↔worker通信工具，但自定义程度OPEN，本批不造占位API。format-2 manifest不区分UI/攻击日志，不添加module字段。

Diagnose首版不请求decision，但通用typed decision wire必须完整实现。Diagnose以format-2 trusted builtin攻击Consumer及其声明的repository/Operation/native module进入同一安装目录、descriptor、依赖、UI、RUN_SESSION及Android carrier。诊断行为不能伪装产品Payload成功；若Consumer承诺产品run，必须经过真实Payload/Finish及产品判据。最终cutover batch同时更换App选择/运行/显示caller、builtin seed与service入口、App bootstrap和Android App UID/Shizuku IRunHost业务字段；同批删除v1 catalog/UI/execution authority、`diagnostic-v1`注册/Flow/DTO及旧log connector/onLog，确保同一构建没有半套或双production authority。替换门失败时v1仍唯一production；v2 fixture只用于host/AVD验证。

### 9.6 App/worker日志RPC与生命周期（新合同）

| Owner | Logger / transport | 生命周期与失败 |
|---|---|---|
| App主进程 | 唯一产品`LoggerContext`与UI/private/app-file/MediaStore/Logcat sink；按session调用`RunHostLoggingRpc.connect(runId, generation, hostReplies)`并接收`WorkerLogItem` | App日志reader只快速交付LogRecord到本地Log4j2；对BarrierRequest按序插入本地barrier后继续读；各参与sink ack/fail后经hostReplies回BarrierResult。 |
| App UID `:flowhost` worker | 本地`LoggerContext`、Host contextual Logger与Log4j appender；Android Binder `KrpcTransport` actual | 每run/session一个绑定`runId + generation`的`connect`调用，由`RunSessionOwner`在execute前建立并统一关闭；无固定容量队列/Flow。 |
| Shizuku worker | 同一Host内部Logger与`RunHostLoggingRpc`合同；Shizuku Binder `KrpcTransport` actual | 每run/session同一owner与取消语义；peer death终结call及全部pending barrier为incomplete，不重连、不重放。 |
| Desktop child worker | worker本地`LoggerContext`与同一`RunHostLoggingRpc`合同；Desktop `KrpcTransport` actual | 攻击Consumer隔离在child worker；每run/session由同一owner管理，worker/载体死亡终结call及全部pending barrier为incomplete，不把同进程测试结果外推为child IPC验证。 |

日志RPC是同一kRPC连接上的每run/session独立调用，在`execute`前建立。`RunSessionOwner`统一持有execute、logging call、producer停止、cleanup、barrier收口与关闭；插件SDK只返回原生Log4j Logger，kotlinx-rpc及barrier ack能力不进入插件ABI。

**Android KrpcTransport actual（AUTHOR-SELECTED）**：`IRunHost`在worker service bootstrap时同步交换App与worker各自的Binder endpoint，随后不承载业务日志callback。两端endpoint是同一AIDL contract，唯一数据参数是tagged parcel：tag区分`KrpcTransportMessage.StringMessage`与`BinaryMessage`，payload只为String或ByteArray。每个KrpcTransport有一个无固定容量send Channel和唯一sender coroutine，顺序调用一个oneway remote endpoint；endpoint回调只做tag/size校验及无固定容量receive Channel的`trySend`，`receive()`消费该队列。两endpoint `linkToDeath`；peer death或KRPC/call owner关闭取消transport scope并结束双方Channel。App UID与Shizuku使用相同合同。平台文件host独立持有/交接PFD；任何PFD、文件bytes、路径不进入parcel或RPC，request仅带`HostedFileRef`。单条LogRecord遵守现有8 KiB上限；每个编码parcel按`IBinder.getSuggestedMaxIpcSizeBytes()`建议上限校验，超限不分片而使transport send失败、当前call按incomplete终结。该建议值是运行时依据，不在设计中虚构固定字节预算。

**Desktop KrpcTransport actual（AUTHOR-SELECTED）**：使用官方kotlinx-rpc Ktor WebSocket integration及其KtorTransport，不实现自定义frame。worker实现`RunHostLoggingRpc`，故每个Desktop child启动Ktor RPC server并绑定`127.0.0.1`随机端口，Host作为client连接。Host owns child process与client；Host生成一次性token，通过child启动环境传入。child先bind，再加载插件或启动插件日志；通过专用bootstrap pipe/stdout首行回传固定前缀`GHOSTLOCK_KRPC_PORT=<port>`。Host验证固定前缀及有效非零端口，消费首行后将后续stdout送现有native/platform diagnostics。Ktor官方HTTP/WebSocket handshake authentication hook在RPC route前校验token，成功连接原子消费token并拒绝其它连接。token/header API名留给实现使用官方Ktor request/auth hook确定；若无法在WebSocket upgrade前强制认证，必须停止Desktop carrier，不接受无认证或自制frame降级。child death或Host关闭client/child终结session。

Android App UID/Shizuku与Desktop carrier都由平台`KrpcTransport` actual提供；平台文件托管不属于日志RPC，只传`HostedFileRef`。worker的Logger/appender把LogRecord快速放入无固定容量队列/Flow。App reader将LogRecord快速转投App Log4j2，永不等待sink。worker→App Flow内BarrierRequest严格位于该worker此前日志之后；App插入本地barrier marker后继续收后续LogRecord，所有参加的App sink各自处理到barrier并ack/fail，private file须在此前完整行写入且force/fsync后ack，再向hostReplies回同ID结果。peer death或call cancel使未决barrier为incomplete，不重连、不重放、不用日志结果改写typed attack result。

取消与关闭分三层：单个`awaitFlushed()` waiter取消只移除等待者，不取消logging call或撤回已发BarrierRequest；App继续完成已插入barrier，迟到BarrierResult无waiter则忽略。run cancel先取消execute并允许worker cleanup继续产生日志，logging call维持到producer停止、本地队列/适用barrier收口，再由RunSessionOwner关闭；既有run deadline到期可强制关call并使pending barrier incomplete。peer death/worker process close终结logging call及全部pending barrier为incomplete。正常顺序是停止新Logger获取/停止producer→cleanup并排队日志→终结appender输入→等待已要求barrier或既有deadline→关闭logging Flow/call→关闭worker LoggerContext/KrpcTransport/file lease。不新增BarrierCancel、通用timeout或retry/reconnect。

#### 9.6验收边界

验证必须分别覆盖 App UID、Shizuku与Desktop child worker的实际KrpcTransport actual、Android同一remote Binder endpoint上的oneway顺序、`IBinder`建议大小限制及8 KiB LogRecord边界、Desktop child先bind再加载插件/启动日志、Host验证bootstrap前缀与port、Ktor upgrade前一次性token认证/成功后拒绝第二连接、stdout首行后诊断转交、child death/Host close关闭session、worker Logger→App产品链、execute前建call且runId/generation绑定、三层取消及正常关闭次序、单次barrier前缀、App reader不等sink继续接收、所有启用sink ack/fail、private file force/fsync后ack、慢sink彼此隔离，以及peer death时全部pending barrier incomplete且typed run结果不变。Kotlin2.4.20与kotlinx-rpc0.10.4官方兼容配对已核实。当前 Android Binder AIDL/KrpcTransport 已接入；API 35 `emulator-5554` 的 App UID worker→App sink/barrier 与 service-death→incomplete instrumentation 实测通过。Android lifecycle 整类报告为9 tests/0 failed/0 ignored，但其中两个 Shizuku 运行用例因`AssumptionViolatedException: Shizuku shell domain is not ready`跳过，两个 external kill gate 也因缺少所需参数跳过；这不构成 Shizuku 或 external-gate 实测。Shizuku实际授权运行、Desktop Ktor认证/bootstrap及child carrier仍为`NOT_RUN`，因此本段完整多平台验收未关闭；宿主测试不得冒充其余跨进程/设备证据。

### 9.7 每run execute RPC（H6业务边界）

Android `IRunHost`/Shizuku service仍可作为KrpcTransport和平台文件托管的bootstrap owner，但run业务只走每run `execute(request, hostCommands): Flow<WorkerEvent>`。平台文件托管在调用前校验、打开/复制冻结文件，向worker登记run-scoped `HostedFileRef`；RPC request冻结`runId + generation`、Consumer/root operation、Q、closure、locale、Payload/Finish、execution domain和这些引用，不包含PFD、路径或文件字节。具体序列化由kotlinx-rpc配置生成，不重造通用wire/codec。

`HostCommand`反向业务消息为`Cancel`与`DecisionResponse`；取消语义同时遵守worker安全点与kRPC call cancellation，不能强杀仍持有攻击资源的线程。`WorkerEvent`只含`Started`、bounded `Progress`、`DecisionRequest`、`SnapshotAvailable`。只有decision有稳定`decisionId`，Cancel不另造request/event ID；run identity通过请求与该调用的现有上下文绑定。kRPC负责call correlation，不在消息内重复。

App在危险entry前持久化STARTED，并按现有identity-bound合同回传Started确认；worker未确认不得进入攻击。decision最多每run一个未决，最多8个稳定choiceId、schema+choices≤4KiB、App elapsedRealtime绝对deadline 1–120秒；未知/迟到/重复响应忽略，关闭UI、call失联或超时使用冻结`STOP_AND_CLEANUP`，cancel优先。首个Diagnose Consumer不发起decision。

worker先durable commit唯一terminal snapshot，再发`SnapshotAvailable(snapshotId,revision)`。App拉取并核验该identity-bound snapshot后提交RunAttempt；日志和进度均不可替代。连接死亡不重连旧run；Host记录UNKNOWN并从仍可达的durable snapshot核对，否则保留UNKNOWN。平台对现有snapshot存储的读取路径属OPEN，但不得用日志重放、retry/reconnect或callback terminal代替snapshot authority。

### 9.8 Terminal snapshot 是唯一结果 authority（H6-CRITIC-05）

worker 是其 `runId + generation + preparedIdentity` terminal snapshot 的唯一写入者；App `RunAttempt`中保存的terminal只是App从durable snapshot核验后的projection，不是第二个结果authority。每run `WorkerEvent.SnapshotAvailable(snapshotId,revision)`只提示不可变快照已可读取，不携带terminal、facts或cleanup payload。快照字段固定为 `runId,generation,preparedIdentity,snapshotId,snapshotRevision,terminal,factsDigest,factsSummary,cleanupDisposition`；`snapshotRevision`对唯一terminal固定为1。App核对identity、revision、SHA-256与本地RunAttempt；callback、phase/progress、Log4j event均不能作为结果。

worker先将完整snapshot写入destination private durable store，flush/fsync并原子commit immutable identity key，再发`SnapshotAvailable`。App通过平台文件托管仍可访问时核对snapshot identity、revision和digest；App durable CAS后，平台owner才可按cleanup合同回收snapshot/workspace。重复、乱序或早到通知只合并到同一identity/ref；run call断开后绝不reconnect该run或重发ref，App只可通过已存在的durable/platform读取路径核对，路径不可达或snapshot缺失即将本次观察记录为UNKNOWN。snapshot写失败不得发available，worker不伪造terminal；同identity不同digest拒绝覆盖并保留冲突证据。验证包括commit-before-notify、丢失/重复/乱序通知、snapshot读取失败/身份不符/冲突、写失败及call断开；不得以Run RPC重试、日志重放或callback代替snapshot authority。

### 9.9 Host contextual loggerProvider 与 reserved ThreadContext（H6-CRITIC-06）

不改变 `PluginContext.logger(name): Logger`。`PluginRuntimeContextFactory` 用已加载的 authenticated plugin/module identity 与 UI_SESSION/RUN_SESSION scope 为每个 `PluginContext` 建立 logger-provider closure；closure 从现有 `PluginRuntimeEnvironment.loggerProvider(name)` 取同进程 delegate，再包成 Host contextual Log4j Logger（Host 实现基于 Log4j `ExtendedLoggerWrapper` 的 `logMessage` emission seam）。每次 Logger API emission 前 wrapper 覆写 reserved ThreadContext，再同步调用 delegate 使 Log4j event capture/AsyncAppender enqueue 完成，finally 恢复调用线程原 ThreadContext。字段固定为 `ghostlock.plugin.id`、`ghostlock.module.id`、`ghostlock.run.id`、`ghostlock.run.generation`；前两个从 Host authenticated contribution identity 创建，后两个仅从 run coordinator identity 创建。插件预先写入同名键时 Host 值覆盖该条事件；其他 ThreadContext 项保留。transport codec 原样传输这四个字段与其他 ThreadContext；App receiver 重投时不重写或猜测字段。

UI `PluginContext` logger scope 从该 UI session context 构造至 UI session close；RUN_SESSION logger scope从冻结 PluginSet/module context 构造至 run cleanup 和 native callback/Fd reader join 完成。Host 先阻止新事件、等待该 scope 内异步工作终结，再关闭 logger context lease；已排队事件在 AsyncAppender/event transport 内保留其 emission 时 captured context，scope 关闭后的新调用不再接受。无 run 的 UI 日志保留 plugin/module 字段，`ghostlock.run.id`与`ghostlock.run.generation`均缺省，不写空字符串或伪造 run。receiver重投不再套用当前 UI/run scope。验收用相同 loggerName 的两个 plugin、同一 plugin 两 module、并发两个 run，以及 plugin 预置 reserved keys/异步线程切换/close 后日志，确认每条 event 的归属由 Host identity 决定且无串扰；SDK API dump 保持 `Logger` 原签名。

## 10. 串行批次

1. 本轮 exact design 完成作者自检、非作者 critic 与用户认可；在此之前不进入production source/AIDL。
2. SDK/Host内部适配批：保持`PluginContext.logger(name)`公共合同及`PluginRuntimeEnvironment.loggerProvider` owner；实现App主进程、App UID `:flowhost`、Shizuku RunHost三进程Log4j2 bootstrap/contextual logger、两个独立transport appender/App receiver与native callback/FD→caller Logger helper及native-source/common C配套。此批不开放用户可达v2入口。
3. Host run/log RPC批：在Android Binder/Shizuku与Desktop worker接入`KrpcTransport` actual；平台文件托管先准备冻结Q/files，再用`execute(request, hostCommands): Flow<WorkerEvent>`跑一次run，并以同连接专用`RunHostLoggingRpc.connect(hostReplies)`承载日志/屏障；App UID/Shizuku共用业务controller、PFD materializer与snapshot authority，Desktop攻击Consumer用child worker。
4. 唯一production cutover批：App v2 bootstrap、format-2 builtin seed/runtime/UI、Android App UID/Shizuku v2 IRunHost request/event/control/snapshot与Diagnose v2 caller同批上线；同批删除v1 catalog/UI/execution authority、`diagnostic-v1`注册/Flow/DTO、旧connector/onLog。任何一侧未就绪都不开放用户可达v2，不能留下半套或双权威。
5. Cutover后依次通过Android AVD/进程死亡门，再按批准的攻击关键路径执行目标真机门；43499纵向完成后，再扩展43284、98260与Custom Consumer。

每批只在上一批适用门通过后进入下一批。本文不把未来批次标成已批准、已实现或设备通过。

## 11. 验收矩阵

- Plugin/Module/Dependency/Extension/Service/State、builtin/external同路及活动generation retention；
- Host统一任务入口与文件动作、Provider source UI、Consumer完整运行页/modal、Tool无UI和统一i18n；
- repository独占配置语义，Host只提供物理transaction，且无typed JSON第二authority；
- package/import/extract/fork统一查询，AUTO/PINNED/warning/partial/failure分支符合第4节；
- exact frozen closure、configuration/artifact files、Payload/Finish、locale/domain与loader order；
- public Operation typed/dynamic同实现，Custom可调用公开NativeBinding/JNA方法但无反射后门；
- 每run execute RPC只含run控制/decision/progress及snapshot reference；文件走平台托管引用，日志走同kRPC连接上的专用长寿命日志RPC；产品终态只从durable worker snapshot核对并提交；
- RunAttempt STARTED、durable terminal、process death/panic/reboot与cleanup failure保持保守事实；
- App UID/Shizuku共用PFD materializer、re-admission与runtime，无direct path或第二production service；
- Diagnose走普通builtin Consumer路径并一次cutover；
- OpenSpec/API/KSP/Host unit/fixture/architecture门通过后才进入AVD，攻击成功仍须目标真机。
| 后继验证层 | 具体观察 | 可关闭的范围 |
| --- | --- | --- |
| 设计/静态 | OpenSpec strict、交叉链接、SDK-R1 owner/ref/slot一致性、v1可达路径清单、U1–U3合同/预算与目标UML | 只证明设计自洽；H6-CRITIC-03..06关闭及用户批准另记 |
| SDK/Host JVM | Q collector拒绝缺失/额外ref，repository revision/package lease/file digest、AUTO/PINNED/partial/CAS，单参数binder hydrate，Payload/Finish terminal表，STARTED same-identity重试/ACK丢失与attempt CAS竞争，合法/非法reboot complete result的重启projection，decision迟到/重复/失联fallback | 纯合同与进程内行为，不证明Binder/设备 |
| Android AVD / Desktop worker | Android Binder/Shizuku与Desktop child worker分别经KrpcTransport actual工作；平台文件托管/PFD transfer owner与half-workspace逆序回收；每run execute的StartedAck/decision/cancel/snapshot边界；独立日志connect双向Flow、无固定容量队列、App reader快速转投、barrier all-sink ack/fail、private force/fsync；peer death/call cancel不重连旧调用、不影响typed结果；App/Shizuku/Desktop各自LoggerContext与PluginContext logger字段隔离；snapshot commit-before-notify与断线后UNKNOWN/durable核对。 | 集成，不宣称攻击真机成功 |
| 目标真机 | 明确设备serial/固件/插件closure/配置revision与产物digest；攻击entry、Host Payload实际效果、Finish、cleanup、唯一durable terminal及重启后attempt恢复的原始记录 | 仅对应设备与运行，按现行真机门归档；未执行保持NOT_RUN |

作者自检反例：若Q选中READY ref后repository更新同一record，worker不能从latest catalog重读；必须持有revision file lease并复核digest。若Shizuku worker在STARTED确认后完成Payload、App在terminal持久前死亡，重启只能从可达worker的合法snapshot恢复，否则记录ABRUPT_END_UNKNOWN，不能用日志或Operation success显示产品成功。若用户在decision弹窗出现时关闭UI，冻结deadline/fallback使worker转安全cleanup，不能隐式继续重试。这些是设计推演，不是运行证据。
