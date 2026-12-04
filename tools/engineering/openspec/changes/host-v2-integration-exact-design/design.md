# Host v2 replacement design：保留迁移资产，重做业务接线

## 0. Authority与当前状态

本设计依赖[P-BACKEND-X-002/决策06](../plugin-architecture/design.md#p-backend-x-002-decision-06)。原Decision06 Host输入及H1–H5历史批次曾获批准并已产生实现；该批准只证明历史基线，不授权2026-11-28 replacement合同、caller migration或任何新的production source。

用户在H6批准前取代了旧`Backend + PreparationTool + Host typed JSON + primary Operation terminal + no RunTransport`目标。旧H3–H6 exact正文从现行authority移除，由Git历史和[跨计划取代矩阵](../plugin-architecture/design.md#cross-plan-supersession-audit)保留沿革。2026-12-04用户明确要求“先把v2插件系统和sdk接入生产”，恢复gl-sbg/H6 exact design工作；该指令不等于批准现行H6替代设计或production source。`diagnostic-v1`仍是唯一production truth；本轮U1/U2/U3设计delta仍待非作者critic与用户认可，source/AIDL cutover/AVD/真机未获授权或执行。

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

## 6. RunTransport与RunAttempt

`RunTransport`只承载取消/终止、identity-bound STARTED request/ack、correlated
  typed decision
  request/response、必要phase/progress和唯一terminal。STARTED是worker进入危险攻击前向App
  Host durable store发起的控制请求及其同步确认，不是第二种terminal/fact
  callback。configuration/artifact大字节走workspace/PFD，日志走logging
  adapter，不在Transport复制。
Consumer可在Host modal内组合progress、Host日志组件和自己的retry decision dialog。UI不可用或deadline结束时使用冻结的保守fallback，不让worker无限等待。第9节固定事件与correlation；具体上限值与logging库兼容性是实现前具名未知。

Host通过RunTransport identity-bound STARTED确认在危险entry前持久化
`RunAttempt STARTED`。普通合法terminal只在必要产品事实与cleanup之后持久化；获批的
durable reboot handoff按既有更高优先级恢复为`REBOOT_REQUESTED`，不等待设备重启中断的普通
terminal投递。只有同一精确target的durable legal terminal可更新last-known-success/preferred。
process death、panic及无合法durable result的reboot恢复为`ABRUPT_END_UNKNOWN`；重启先按§9.3
校验获批的完整durable reboot handoff，合法时恢复`REBOOT_REQUESTED`，不得推断配置有效性或自动retry。

## 7. Platform carrier

Android保留现有App UID与Shizuku `IRunHost`的bind/prepare/start/cancel/close/destroy/death物理生命周期。两个domain必须使用同一typed metadata、read-only PFD、private workspace copy/hash/re-admission和PluginRunRuntime，不建立App UID direct-path捷径。

Desktop只暴露平台中立`HOST`；本地线程或child JVM由Desktop平台私下决定，不新增`DESKTOP_CHILD`执行身份，也不把Desktop topology塞进Android wire。

## 8. Diagnose cutover

Diagnose最终是普通trusted builtin attack Consumer，走同一安装目录、descriptor、dependency、extension/service、repository、Host运行页、OperationRegistry、plugin-owned JNA/native、Payload/Finish、RunTransport、RunAttempt和logging adapter路径。Builtin差异只在seed/update/removal政策。

在全部replacement合同、Host caller migration、Android carrier测试及适用门通过前，`diagnostic-v1`保持唯一production runtime。最终只允许一次原子cutover，不保留v1/v2双production authority。

<a id="host-h6-exact-slice"></a>

## 9. H6 replacement exact slice（CDA EVOLUTION；待critic及用户认可）

### 9.1 约束、假设与仍待回答的问题

**已定约束**：[SDK-R1 replacement](../plugin-sdk-v2-exact-design/design.md)的单个typed root `Q`、generated binder/ref collector、type-owner repository与Host物理事务；[公共执行合同](../runtime-foundations/design.md)的Host Payload/Finish、一份脚本、产品终态优先级；现有`IRunHost`的App UID/Shizuku物理生命周期。H1–H5的已实现部分仅作迁移资产，不恢复旧业务合同。此处细化上层的运行交接与Android carrier，不批准生产改动。

**暂定假设**：同一run只接受一个攻击Consumer root Operation；Host一次只持有该UI session的一个活跃攻击run；consumer声明的decision类型及fallback能在manifest/admission时验证。若真实caller需要同run多root并发，须先重审单terminal与资源owner，不在实现中临时扩展。

**已关闭 H6-U1（以已选 Log4j2 为上层决定细化）**：沿用现有 Log4j2 2.26.1 依赖、`Log4jRuntime` 与 `PluginRuntimeEnvironment.loggerProvider`。`PluginContext.logger(name): org.apache.logging.log4j.Logger` 是 SDK 唯一插件日志入口；Host 不增加 logger facade。App 与 Shizuku RunHost 各自 bootstrap 独立 `Log4jRuntime`/`LoggerContext`：App 安装产品 appenders；RunHost 安装一个 Log4j2 transport appender。Logger 实例和 Context 不跨进程。transport appender 仅序列化 LogEvent 的 loggerName、level、message、Marker、ThreadContext 与 throwable 的可传输表示并送往 App receiver；receiver 在 App LoggerContext 重新投递，由 App 产品 appenders 分发。sequence、terminal、dropped 仅是私有 transport 的交付/排空证据，不能进入插件 SDK 或 RunTransport。复用 93cb4a5f 的 Log4j2 运行时、Host 组件 Logger 与 App 产品 appender 配置；原生 SDK loggerProvider 接线复用既有 Host 注入点。v1 LogDraft connector、onLog callback 路径在原子 cutover 删除，不兼容并存。native SDK helper 每次由插件 caller 传入自己的 Log4j `Logger`，把 native callback 事件和 caller 指定 FD 的有界行逐条转换为该 Logger 的事件；返回/关闭后不保留 Logger 或 FD。`native-source/common` 的 C ABI 提供每次调用显式传入的 sink callback/context `(context, level, file, line, message)`，不再隐式写 Logcat、stderr 或全局 export FD；FD 读取/所有权仍由调用者按已有 native resource contract 管理。转成 Log4j event 后自动走当前进程 appenders。插件可选择使用，Host 不监管插件 debug。manifest 不区分 UI/攻击日志，进程本地 runtime 决定 Logger 行为。

**已关闭 H6-U2（首 caller 为 format-2 Diagnose）**：首版 Diagnose 不发起用户 decision；它的运行不得等待决策，也不为此新增 UI。H6 wire 保留最小 typed decision 合同供后续真实 Consumer：每个 run 最多一个未决 request；最多 8 个稳定 `choiceId`，request schema 加 choices 总编码预算 4 KiB；deadline 是 App 进程 `elapsedRealtime` 域的绝对毫秒值，允许窗口 1–120 秒。未知/迟到/重复响应忽略；用户关闭 UI、Host/Transport 失联或 deadline 到期一律选冻结的保守 fallback `STOP_AND_CLEANUP`，cancel 优先。Diagnose v2 首版不产生这些字段或请求。以后增加请求并发数、选项数、编码预算、deadline 上限或可继续危险动作的 fallback 均需基于具体 caller 重新设计，不可静默扩大。

**已关闭 H6-U3（v2 Android wire）**：同一 AIDL facade 仅承载生命周期调用 `setCallback/prepare/start/getSnapshot/cancel/requestClose/destroy`；生命周期入口和物理语义沿用，不沿用 v1 业务字段。v2 `prepare` request 字段按顺序为 `runId:String`、`generation:long`、`consumerId:String`、`rootOperationId:String`、`executionDomain:int`、`canonicalLocale:String`、`encodedQ:byte[]`、`closureManifest:byte[]`、`inputFiles:List<RunInputFile>`（每项 `logicalId:String, kind:int, byteCount:long, sha256:String, readOnlyFd:ParcelFileDescriptor`）、`payloadPlan:byte[]`、`finishPlan:byte[]`、`decisionFallback:int`；文件内容只经 PFD，不进 Parcel。v2 独立固定枚举：`RunDomain HOST=1, SHIZUKU_SHELL=2`；`InputFileKind CONFIGURATION=1, ARTIFACT=2`；`DecisionFallback STOP_AND_CLEANUP=1`；`RunState NEW=0, PREPARED=1, RUNNING=2, TERMINAL=3, DESTROYED=4`；`RunCode OK=0, ALREADY_APPLIED=1, BAD_STATE=10, STALE_GENERATION=11, RUN_MISMATCH=12, BUSY=13, INVALID_REQUEST=14, LIMIT_EXCEEDED=15, NOT_READY=17, IO_FAILURE=19, UNSAFE_TO_CANCEL=20, UNSAFE_TO_DESTROY=21, HOST_DIED=22, INTERNAL_CONTRACT_FAILURE=23, EXECUTION_DOMAIN_MISMATCH=24`；`Terminal NONE=0, SUCCESS=1, DEGRADED=2, FAILED=3, CANCELLED=4, UNKNOWN=5, NEEDS_ATTENTION=6, REBOOT_REQUIRED=7, REBOOT_REQUESTED=8, DIAGNOSTIC_COMPLETE=9`；`CleanupDisposition SUCCESS=1, FAILED=2, CANCELLED=3, UNKNOWN=4`。Transport callback event envelope 固定为 `runId,generation,eventId,kind,payload`，`kind` 为 `STARTED_REQUEST=1, PHASE=2, PROGRESS=3, DECISION_REQUEST=4, TERMINAL=5`；`Phase ADMISSION=1, PREPARATION=2, EXECUTION=3, PAYLOAD=4, FINISH=5, CLEANUP=6`。`payload` 按 kind 解码为 StartedRequest(identity,preparedIdentity,startRequestId)、Phase(phase)、Progress(phase,completed,total)、DecisionRequest(id,schema,choices,absoluteDeadlineElapsedRealtimeMs,fallback)、Terminal(terminal,factsDigest,factsSummary,cleanupDisposition)。回包为 `StartedAck(startRequestId,durableState=STARTED)`或带稳定 `RunCode` 的 Reject、`DecisionResponse(id,choiceId)`及 `Cancel/Terminate` 控制请求。Snapshot 字段固定为 `runId,generation,state,lastCode,terminal,factsDigest,factsSummary,cleanupDisposition`；不含日志、sequence、dropped、逐 fact callback、v1 Flow/RunReport 或 v1 backend/profile 字段。v2 对称 codec 门：request Parcel ≤256 KiB，单事件 ≤16 KiB，snapshot ≤256 KiB；`encodedQ` ≤64 KiB、closure manifest ≤64 KiB、各 Payload/Finish plan ≤32 KiB；input files ≤32、单文件 ≤512 MiB、总计 ≤1 GiB，decision choices ≤8/4 KiB。编码与解码对每个字段拒绝缺失、未知枚举、超限、尾随数据与FD数量不符；两域使用同一 codec。具体实现仍须按该合同通过 Parcel 边界测试后才可过 AIDL gate。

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
### 9.4 RunTransport与Android wire

一次run的`RunTransport`按`runId + generation`认证，唯一Host run
  controller持有控制和消费端；它不是结果/日志/配置存储。worker→Host只发送`StartedRequest(runId,generation,preparedIdentity,startRequestId)`、有序bounded
  `Phase`、`Progress`、`DecisionRequest(id,type,typed options,absolute
  deadline)`和**一个**`Terminal(identity, product facts digest/summary,

  cleanup disposition)`；Host→worker只发送对应的`StartedAck(startRequestId,
  durableState=STARTED)`或明确拒绝、`Cancel/Terminate`及`DecisionResponse(id,typed
  choice)`。STARTED请求与ACK属于本控制消息白名单，且唯一owner分别为prepared worker与App Host
  RunAttempt store；二者均必须匹配run/generation和prepared identity。相同request
  id重发只幂等读取/确认同一CAS结果，不产生第二次STARTED或第二次执行权；身份/claim冲突、持久化失败有明确拒绝，Transport/ACK失联时worker不得进入，App端commit状态不明则按identity重新读取attempt。Terminal仍是唯一worker结果投递，durable
  script result只经原reader/projector读取，不增加callback、snapshot或fact
  authority。
类型只允许同一已准入Consumer贡献声明的decision
  schema，Host只验schema/identity/deadline，具体dialog由Consumer Compose
  UI负责。每个未决id在run内唯一，响应只能匹配本run、已发出且未完成的id；重复、迟到、未知id不触发第二次动作。UI
  detached、Host失联或deadline到达时，worker使用随冻结请求携带并在admission时验证的保守fallback（停止新增危险重试、转安全cleanup）；Consumer
  UI不得把未响应当继续。cancel若先于decision
  resolution，cancel赢并走安全终结；已进入不可安全中断区时只登记请求，等安全点处理。phase/progress可丢/合并，不能推进产品状态；terminal不靠callback送达证明，Host可按identity取唯一持久snapshot，缺失则UNKNOWN。

Android v2 request以一个bounded typed parcel传run identity、Consumer/root operation id、Q encoded metadata、domain/locale、closure manifest、ref/file descriptors、Payload/Finish plan metadata与decision fallback；文件bytes仅以只读PFD传输。两个domain复用同一request codec与`RunHostBinderEndpoint`业务controller：App UID也必须在自己的private workspace复制PFD、比对size/digest并对closure重新admit，不能直接解析App路径；Shizuku shell只能读取传入FD并物化自己的private workspace。所有FD在dup/transfer/失败/close各有唯一owner，prepare失败逆序关未转移FD与半成workspace，start只消费已prepare identity，cancel/terminal竞争沿现有安全线性点，requestClose须等访问者停止与cleanup完成，destroy只在授权关闭后释放进程。Binder callback可承载Transport事件与logging appender的独立IPC适配，但不得建立callback terminal和snapshot两套结果authority；旧`onLog/onTerminal`与逐fact/snapshot双通道在cutover时删除或重写为单一terminal读取/投递机制。Host Binder death只导致App侧UNKNOWN disposition，不能推断worker未执行、重启相同run或提前删除workspace。Desktop仅用`HOST`，其本地线程/子进程是Desktop adapter私事，不进入Android parcel或ExecutionDomain枚举。

### 9.5 UI、日志与Diagnose单线cutover

Host提供runtime modal容器、可嵌入的progress和按plugin/logger/session过滤的Compose日志视图及decision挂载点；Consumer拥有其运行布局、文案与typed dialog，并可嵌入Middleware/Provider UI。UI关闭不关闭run，decision fallback仍可执行。App 与 RunHost 进程分别配置 Log4j2；RunHost transport appender 把可传输 LogEvent 发给 App receiver，再投递到 App LoggerContext。SDK 不暴露跨进程 Logger，native callback/FD 桥接接收调用者自己的 Logger。日志不进入RunTransport，不更新RunAttempt，不参与产品terminal；旧LogHub/LogDraft connector仅作为v1迁移源，在单线 cutover 删除，不能并行成为v2日志权威。format-2 manifest 不区分 UI/攻击日志。

Diagnose以format-2 trusted builtin攻击Consumer和声明的repository/Operation/native module进入同一安装目录、descriptor、依赖、UI、RUN_SESSION及Android carrier。诊断行为仍可区分自己事实，不能把`DIAGNOSTIC_ONLY`结果伪装产品Payload成功；若作为攻击Consumer承诺产品run，则它必须经过真实Payload/Finish及产品判据。最终cutover batch同时改App选择/运行/显示caller、builtin seed和service入口，删除v1 `diagnostic-v1` production注册/Flow/DTO路径，且同一构建只有一条可达production authority。任何替换门失败时v1仍唯一production，v2 fixture只用于host/AVD验证，不提供隐蔽第二入口。

## 10. 串行批次

1. 当前exact design完成作者自检、非作者critic和用户认可；production source/AIDL保持未获批。
2. SDK/Host 内部适配批：保持 `PluginContext.logger(name)` 公共合同及 `loggerProvider` owner；实现 App/RunHost 双进程 Log4j2 bootstrap、transport appender/receiver，以及 callback/FD→caller Logger 的 native SDK 工具和 native-source/common C 配套。此批无用户可达 v2 入口。
3. H5 run caller 批：在现有 IRunHost 生命周期下实现 frozen Q/files、Payload/Finish、RunAttempt、RunTransport 与 v2 对称 codec；App UID/Shizuku 共用业务 controller 和 PFD materializer，按 U3 字段取代 v1 业务 DTO。
4. 唯一 production cutover 批：App v2 bootstrap、format-2 builtin seed/runtime/UI、Android App UID/Shizuku v2 IRunHost request/event/terminal、Diagnose v2 caller 一起上线；同批删除 v1 catalog/UI/execution authority、`diagnostic-v1`注册/Flow/DTO、旧 connector/onLog。任何一侧未就绪就不开放用户可达 v2，不能留下半套或双权威。
5. cutover 后依次通过 Android AVD/进程死亡门，再按批准的攻击关键路径执行目标真机门；43499纵向完成后，再扩展43284、98260与Custom Consumer。

每批只在上一批适用门通过后进入下一批。本文不把任何未来批次标成已批准、已实现或设备通过。

## 11. 验收矩阵

- Plugin/Module/Dependency/Extension/Service/State、builtin/external同路及活动generation retention；
- Host统一任务入口与文件动作、Provider source UI、Consumer完整运行页/modal、Tool无UI和统一i18n；
- repository独占配置语义，Host只提供物理transaction，且无typed JSON第二authority；
- package/import/extract/fork统一查询，AUTO/PINNED/warning/partial/failure分支符合第4节；
- exact frozen closure、configuration/artifact files、Payload/Finish、locale/domain与loader order；
- public Operation typed/dynamic同实现，Custom可调用公开NativeBinding/JNA方法但无反射后门；
- RunTransport只含控制/decision/progress/terminal，文件与日志不进入；
- RunAttempt STARTED、durable terminal、process death/panic/reboot与cleanup failure保持保守事实；
- App UID/Shizuku共用PFD materializer、re-admission与runtime，无direct path或第二production service；
- Diagnose走普通builtin Consumer路径并一次cutover；
- OpenSpec/API/KSP/Host unit/fixture/architecture门通过后才进入AVD，攻击成功仍须目标真机。
| 后继验证层 | 具体观察 | 可关闭的范围 |
| --- | --- | --- |
| 设计/静态 | OpenSpec strict、交叉链接、SDK-R1 owner/ref/slot一致性、v1可达路径清单与目标UML | 只证明设计自洽；U1–U3、critic及批准仍另记 |
| SDK/Host JVM | Q collector拒绝缺失/额外ref，repository revision/package lease/file digest、AUTO/PINNED/partial/CAS，单参数binder hydrate，Payload/Finish terminal表，STARTED same-identity重试/ACK丢失与attempt CAS竞争，合法/非法reboot complete result的重启projection，decision迟到/重复/失联fallback | 纯合同与进程内行为，不证明Binder/设备 |
| Android AIDL/AVD | App UID和Shizuku同一parcel codec、0/1/limit/limit+1大小与enum、FD转移/半成workspace逆序回收、身份/哈希/re-admission、cancel/terminal/close/death竞争、callback丢失后snapshot、单线Diagnose及UI modal | Android集成，不宣称攻击真机成功 |
| 目标真机 | 明确设备serial/固件/插件closure/配置revision与产物digest；攻击entry、Host Payload实际效果、Finish、cleanup、唯一durable terminal及重启后attempt恢复的原始记录 | 仅对应设备与运行，按现行真机门归档；未执行保持NOT_RUN |

作者自检反例：若Q选中READY ref后repository更新同一record，worker不能从latest catalog重读；必须持有revision file lease并复核digest。若Shizuku worker在STARTED确认后完成Payload、App在terminal持久前死亡，重启只能从可达worker的合法snapshot恢复，否则记录ABRUPT_END_UNKNOWN，不能用日志或Operation success显示产品成功。若用户在decision弹窗出现时关闭UI，冻结deadline/fallback使worker转安全cleanup，不能隐式继续重试。这些是设计推演，不是运行证据。
