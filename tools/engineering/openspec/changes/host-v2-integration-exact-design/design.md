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

**已关闭 H6-U1（以已选 Log4j2 为上层决定细化）**：沿用现有 Log4j2 2.26.1 依赖、`Log4jRuntime` 与 `PluginRuntimeEnvironment.loggerProvider`。`PluginContext.logger(name): org.apache.logging.log4j.Logger` 是 SDK 唯一插件日志入口；Host 不增加 logger facade。产品接收端明确为三个 OS 进程：App 主进程安装产品 appenders；App-UID `:flowhost` 进程安装 RunHost transport appender；Shizuku RunHost 进程安装另一实例的 RunHost transport appender。三个进程分别 bootstrap 本地 `Log4jRuntime`/`LoggerContext`；两个 RunHost 均经 IPC 向 App 主进程 receiver 重投 LogEvent，Logger 实例和 Context 不跨进程。事件只序列化 loggerName、level、message、Marker、ThreadContext 与 throwable 的有界可传输表示；App receiver 在 App LoggerContext 重新投递，由 App 产品 appenders 分发。sequence、terminal、dropped 仅是各 RunHost 私有 logging transport 的交付/排空证据，不能进入插件 SDK 或 RunTransport。复用 93cb4a5f 的 Log4j2 运行时、Host 组件 Logger 与 App 产品 appender 配置；原生 SDK loggerProvider 接线复用既有 Host 注入点。v1 LogDraft connector、onLog callback 路径在原子 cutover 删除，不兼容并存。native SDK helper 每次由插件 caller 传入自己的 Log4j `Logger`，把 native callback 事件和 caller 指定 FD 的有界行逐条转换为该 Logger 的事件；返回/关闭后不保留 Logger 或 FD。`native-source/common` 的 C ABI 提供每次调用显式传入的 sink callback/context `(context, level, file, line, message)`，不再隐式写 Logcat、stderr 或全局 export FD；FD 读取/所有权仍由调用者按已有 native resource contract 管理。转成 Log4j event 后自动走当前进程 appenders。插件可选择使用，Host 不监管插件 debug。manifest 不区分 UI/攻击日志，进程本地 runtime 决定 Logger 行为。

**已关闭 H6-U2（首 caller 为 format-2 Diagnose）**：首版 Diagnose 不发起用户 decision；它的运行不得等待决策，也不为此新增 UI。H6 wire 保留最小 typed decision 合同供后续真实 Consumer：每个 run 最多一个未决 request；最多 8 个稳定 `choiceId`，request schema 加 choices 总编码预算 4 KiB；deadline 是 App 进程 `elapsedRealtime` 域的绝对毫秒值，允许窗口 1–120 秒。未知/迟到/重复响应忽略；用户关闭 UI、Host/Transport 失联或 deadline 到期一律选冻结的保守 fallback `STOP_AND_CLEANUP`，cancel 优先。Diagnose v2 首版不产生这些字段或请求。以后增加请求并发数、选项数、编码预算、deadline 上限或可继续危险动作的 fallback 均需基于具体 caller 重新设计，不可静默扩大。

**已关闭 H6-U3（v2 Android wire）**：事件方向、terminal 权威和 RPC 契约由本节后续表格规范；terminal event 仅是 snapshot reference 通知，不复制 terminal facts。v2 `RunHostRequest` 字段顺序为 `runId:String`、`generation:long`、`prepareRequestId:String`、`consumerId:String`、`rootOperationId:String`、`executionDomain:int`、`canonicalLocale:String`、`encodedQ:byte[]`、`closureManifest:byte[]`、`inputFiles:List<RunInputFile>`（每项 `logicalId:String, kind:int, byteCount:long, sha256:String, readOnlyFd:ParcelFileDescriptor`）、`payloadPlan:byte[]`、`finishPlan:byte[]`、`decisionFallback:int`；文件内容只经 PFD，不进 Parcel。v2 独立固定枚举：`RunDomain HOST=1, SHIZUKU_SHELL=2`；`InputFileKind CONFIGURATION=1, ARTIFACT=2`；`DecisionFallback STOP_AND_CLEANUP=1`；`RunState NEW=0, PREPARED=1, RUNNING=2, TERMINAL=3, DESTROYED=4`；`RunCode OK=0, ALREADY_APPLIED=1, BAD_STATE=10, STALE_GENERATION=11, RUN_MISMATCH=12, BUSY=13, INVALID_REQUEST=14, LIMIT_EXCEEDED=15, UNKNOWN_CONSUMER=16, NOT_READY=17, INPUT_FILE_INVALID=18, IO_FAILURE=19, UNSAFE_TO_CANCEL=20, UNSAFE_TO_DESTROY=21, HOST_DIED=22, INTERNAL_CONTRACT_FAILURE=23, EXECUTION_DOMAIN_MISMATCH=24`；`Terminal NONE=0, SUCCESS=1, DEGRADED=2, FAILED=3, CANCELLED=4, UNKNOWN=5, NEEDS_ATTENTION=6, REBOOT_REQUIRED=7, REBOOT_REQUESTED=8, DIAGNOSTIC_COMPLETE=9`；`CleanupDisposition SUCCESS=1, FAILED=2, CANCELLED=3, UNKNOWN=4`；event kind 和 callback payload 由§9.7固定，terminal snapshot字段由§9.8固定。snapshotId为不可猜测UUID，factsDigest与所有文件digest均为64位小写hex SHA-256。budget：request Parcel≤256KiB，单 event≤16KiB，snapshot≤256KiB；`encodedQ`≤64KiB、closure manifest≤64KiB、Payload/Finish plan各≤32KiB；最多32 input files、单文件≤512MiB、总计≤1GiB；decision最多8个choice、schema+choices≤4KiB。编码和解码均拒绝缺字段、未知枚举、超限、尾随数据、重复identity及FD数量/顺序不符；App UID与Shizuku使用同一codec。format-2 manifest保持原样，不加module字段。本设计明确生命周期AIDL保留、业务parcel v1删除；具体RPC方向、幂等、线程、snapshot读取及错误处理以§9.7–§9.9为准。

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

RunTransport按`runId + generation`认证，只承载STARTED握手、cancel/terminate、bounded phase/progress、typed decision及terminal snapshot reference通知；它不是配置、日志或结果存储。App UID与Shizuku RunHost共用同一Android `IRunHost`生命周期owner、request/event codec、PFD materializer与re-admission逻辑；两域各在自己的private workspace复制PFD并复核size/digest/closure，不解析App private path。具体AIDL方法、双向事件/控制方向、request IDs、线程、deadline、Binder death与不可重入条件见§9.7；terminal唯一authority和snapshot ref重试/消费见§9.8。

Android v2 request以bounded typed parcel传run identity、Consumer/root operation id、Q encoded metadata、domain/locale、closure manifest、ref/file descriptors、Payload/Finish plan metadata与decision fallback；文件bytes只经只读PFD。所有FD在dup/transfer/失败/close各有唯一owner；prepare失败逆序关闭未转移FD与半成workspace，start只消费已prepare identity，cancel/terminal竞争沿安全线性点，requestClose须等访问者停止与cleanup完成，destroy只在授权关闭后释放进程。Desktop仅用`HOST`，其本地线程/子进程不进入Android parcel或ExecutionDomain枚举。

### 9.5 UI、日志与Diagnose单线cutover

Host提供runtime modal容器、可嵌入progress和按plugin/logger/session过滤的Compose日志视图及decision挂载点；Consumer拥有运行布局、文案与typed dialog，并可嵌入Middleware/Provider UI。UI关闭不关闭run，decision fallback仍执行。App主进程、App UID `:flowhost`、Shizuku RunHost各持独立Log4j2 Context；native callback/FD helper把事件发给调用者本地Logger；RunHost Log4j IPC、ThreadContext与生命周期合同见§9.6/§9.9。日志不进入RunTransport、不更新RunAttempt、不参与产品terminal；旧LogHub/LogDraft/onLog路径只作v1迁移来源并在单线cutover删除。format-2 manifest不区分UI/攻击日志，不添加module字段。

Diagnose首版不请求decision，但通用typed decision wire必须完整实现。Diagnose以format-2 trusted builtin攻击Consumer及其声明的repository/Operation/native module进入同一安装目录、descriptor、依赖、UI、RUN_SESSION及Android carrier。诊断行为不能伪装产品Payload成功；若Consumer承诺产品run，必须经过真实Payload/Finish及产品判据。最终cutover batch同时更换App选择/运行/显示caller、builtin seed与service入口、App bootstrap和Android App UID/Shizuku IRunHost业务字段；同批删除v1 catalog/UI/execution authority、`diagnostic-v1`注册/Flow/DTO及旧log connector/onLog，确保同一构建没有半套或双production authority。替换门失败时v1仍唯一production；v2 fixture只用于host/AVD验证。

### 9.6 三个进程的日志接线与生命周期（H6-CRITIC-03）

| OS process | Log4j2 owner / appenders | 交付边界 |
|---|---|---|
| App 主进程 | bootstrap 一个 App `Log4jRuntime`/`LoggerContext`，安装 UI、应用文件、run private file、可选 MediaStore、Logcat 产品 appenders；持有唯一产品日志接收权威 | 接收来自下方两个 RunHost 的 LogEvent IPC 后，在本 Context 重新投递；不把接收事件再转回 RunHost |
| App UID `:flowhost` | bootstrap 独立 `Log4jRuntime`/`LoggerContext`；RunHost logger 只接一个 transport appender | transport appender 发给 App 主进程 receiver；断连期间按既有 Log4j 无固定容量队列积压，恢复时按序重送，sequence/terminal/dropped 只用于此日志 transport |
| Shizuku RunHost | bootstrap独立`Log4jRuntime`/`LoggerContext`；RunHost logger只接一个transport appender | 经 Shizuku Binder IPC 发给同一 App 主进程 receiver；独立 sequence/terminal/dropped，不与`:flowhost`合并计数 |

启动顺序：App主进程先安装Log4j产品Context及receiver，再允许绑定RunHost；`:flowhost`与Shizuku进程各先完成本地Log4j bootstrap/transport appender，再报告RunHost可服务。任一RunHost logger初始化失败返回`NOT_READY`且不接受prepare；App receiver暂时不可达时只暂停logging sender，run control仍按自身合同工作。正常退出先关闭新日志发出、排空AsyncAppender到transport sender、发送并确认`LogStreamEnd`，再关闭LoggerContext；进程异常死亡没有end marker，重启以新`streamId`启动新Context，旧stream仍记录incomplete，不推导run结果。receiver binder death通过Binder death recipient触发sender重连，不与run callback/control binder共用。

两个 RunHost transport 使用同一 LogEvent codec：loggerName、level、rendered message、Marker 表示、完整 ThreadContext map、throwable 类名/message/stack/cause 有界表示；记录 `runId/generation`只从 Host contextual ThreadContext 获取。独立日志AIDL为 `IRunHostLogReceiver.appendLogBatch(LogBatch):LogBatchAck` 与 `closeLogStream(LogStreamEnd):LogStreamAck`；均由 RunHost 专用 logging sender thread 同步调用，绝不占插件/operation线程或Binder callback线程。`LogBatch`字段为 `processRole(FLOWHOST=1|SHIZUKU_RUNHOST=2),streamId,firstSequence,events[]`，每event有连续sequence与上述LogEvent；单批Parcel≤64KiB。App receiver只接受当前注册stream的连续序号，先按原context字段向App `LoggerContext`投递，再返回`acceptedThroughSequence`；重复序号不重投并回相同ack，缺口返回当前accepted cursor供重送。sender保留未ack前缀，断连后同streamId/sequence重送；该异步队列遵循既有Log4j无固定容量积压设计，IPC单批有界不代表积压有界。`LogStreamEnd(streamId,lastSequence,droppedCount)`只有全部序号已ack才获`LogStreamAck`；它只是日志transport drain marker。App主进程死亡导致stream中断时不合成end、不改RunAttempt；receiver重启后RunHost重新注册receiver并按其cursor续传，日志传输失败只影响日志可观察性，不改变typed run result。App receiver在日志transport私有元数据中保留每个`processRole+streamId`的accepted cursor；cursor用于重连去重，不是产品事实、RunAttempt或RunTransport authority。Logger 与 Context 均不跨进程；日志 transport 不是 RunTransport。

日志 binder 方法精确定义如下；所有网络式等待均发生在logging sender/receiver专用executor，不阻塞插件线程、RunHost event dispatcher、App main thread或Binder callback thread。

| Method | Direction / mode / arguments → result | ID, timeout, retry, death |
|---|---|---|
| `IRunHost.setLogReceiver(IRunHostLogReceiver)` | App→RunHost; synchronous → `RunCode` | ≤5s；process scoped，无run identity；同binder no-op，新binder替换已death/旧receiver后resume发送；App端receiver死亡由Binder death通知sender暂停重试 |
| `IRunHostLogReceiver.openLogStream(processRole,streamId)` | RunHost→App; synchronous → `LogStreamAck(acceptedThroughSequence)` | `streamId`每个Log4jRuntime bootstrap唯一；≤2s；同stream幂等返回连续cursor；receiver restart后cursor从该stream已接收记录恢复或声明stream interrupted，worker不得改用另stream假装连续 |
| `IRunHostLogReceiver.appendLogBatch(LogBatch)` | RunHost→App; synchronous → `LogBatchAck(acceptedThroughSequence)` | 每批连续seq，≤2s；同stream/seq重复只接收一次；缺口返回当前cursor，sender从cursor+1重送；ack丢失则原batch原序号重发；deadline/death保留未ack前缀 |
| `IRunHostLogReceiver.closeLogStream(LogStreamEnd)` | RunHost→App; synchronous → `LogStreamAck(acceptedThroughSequence,closed)` | ≤5s；同stream,lastSequence,droppedCount幂等；未收齐lastSequence则closed=false并返回cursor；收齐后记录private terminal marker并closed=true；Binder death时sender保留end并重试，进程异常退出无end标志为incomplete |

验收必须分别覆盖三个进程的 bootstrap/appenders 安装、一个 LogEvent 从两个 RunHost 各自送达 App 且只进入产品链一次、`:flowhost`和 Shizuku 各自 receiver 断开后的未ack队列/重连重送/重复序号去重/排空、RunHost orderly close 时停止新事件—发送end marker—关闭Context，以及异常终止后重启新LoggerContext并重新注册receiver。未交付日志不得被当作 RunTransport 事件或产品终态。

### 9.7 AIDL 双向 RPC 表面与线程/失败合同（H6-CRITIC-04）

v2 保留现有 `IRunHost` 物理 service owner 与 bind/prepare/start/cancel/requestClose/destroy 生命周期概念，但固定单向worker-event callback、单向Host-control binder及§9.6独立Log4j receiver；App UID 与 Shizuku 必须使用同一 request/event/snapshot codec、事务编号和语义。每个run-scoped方法均带 `runId + generation`；所有retry使用原request ID，不得按timeout生成新身份。process-scoped log receiver明确没有run identity，身份来自绑定的processRole/streamId。

| Interface / method | Direction; mode; exact args → result | 线程、幂等、deadline 与失败 |
|---|---|---|
| `IRunHost.setCallback(runId,generation,IRunHostCallback)` | App→worker; synchronous → `RunHostControlReply{code:RunCode,control:IRunHostControl?}` | ≤5s。验证 identity 后以新 event callback 替换同 identity 旧 callback；成功时返回同identity control binder；相同 binder 是 no-op。由 worker serial control executor 注册 Binder death recipient；无重入调用 |
| `IRunHost.setLogReceiver(IRunHostLogReceiver)` | App→worker; synchronous → `RunCode` | process-scoped日志receiver单独绑定，按§9.6重新连接和cursor续传；不与run event callback混用 |
| `IRunHost.prepare(RunHostRequest)` | App→worker; synchronous → `RunCode`（仅接受/拒绝） | ≤5s。快速验证结构、绑定 `prepareRequestId`/request digest、dup FD 并排队后台 materialize；相同 ID+digest 幂等，ID相同但digest不同返回`RUN_MISMATCH`。完整时异步发 `PREPARE_COMPLETE`；FD ownership 从 dup 成功点转到 worker |
| `IRunHost.start(runId,generation,preparedIdentity,startRequestId)` | App→worker; synchronous → `RunCode`（仅接受/拒绝） | ≤5s。只接受同 identity 已 PREPARED；相同 `startRequestId` 只排队一次，重复返回`ALREADY_APPLIED`；不同 ID 或 prepared identity 拒绝。实际危险 entry 必须等 App `StartedAck` |
| `IRunHost.getTerminalSnapshot(runId,generation,snapshotId)` | App→worker; synchronous → `RunCode + nullable immutable TerminalSnapshot` | ≤5s。只读 exact identity/ref，重复读取字节与 digest 相同；无快照返回`NOT_READY`，worker store 不可读/校验失败返回稳定错误，不合成结果 |
| `IRunHost.cancel(runId,generation,cancelRequestId)` | App→worker; synchronous → `RunCode` | ≤5s。identity+requestId 幂等；在安全点只记取消并排队执行，不在 Binder thread 等 native cleanup；不可安全中断返回`UNSAFE_TO_CANCEL` |
| `IRunHost.terminate(runId,generation,terminateRequestId,reason)` | App/service owner→worker; synchronous → `RunCode` | ≤5s。用于Host关闭/失联处置的终止请求；同ID幂等，仍遵守攻击安全点与必要cleanup，不强杀正在持有资源的线程；不能安全接纳则`UNSAFE_TO_CANCEL` |
| `IRunHost.requestClose(runId,generation)` | App→worker; synchronous → `RunCode` | ≤5s。相同 identity 重复关闭幂等；先禁止新访问，再等待 callback/event reader 和 run cleanup 退出；仍被访问返回`BUSY`，不得释放 FD/workspace |
| `IRunHost.destroy()` | App/service owner→worker; synchronous → `RunCode` | ≤5s；只在无 session、无 reader、cleanup完成时销毁；重复销毁成功，活动资源返回`UNSAFE_TO_DESTROY`。Android framework onDestroy 只能在同一授权关闭检查通过后执行 |
| `IRunHostCallback.onEvent(RunHostEvent)` | worker→App; oneway | 单一 worker event-dispatch thread 按 `eventId` 顺序调用；Binder 线程只复制/入队，App callback 只校验并投递自身 executor，不同步回调 worker。callback death 通过 Binder death recipient观察 |
| `IRunHostControl.ackStarted(StartedAck)` | App→worker; oneway control binder | body含 identity/preparedIdentity/startRequestId；worker按serial executor处理。StartedRequest每2s同ID重送，最多10s；App对同 ID读取/重放相同 durable ACK；deadline无ACK则worker不进危险entry并进入保守终止，App以 attempt identity reconcile |
| `IRunHostControl.rejectStarted(StartedReject)` | App→worker; oneway | 含同identity/startRequestId/stable RunCode；重复同拒绝幂等，冲突回复不改变已线性化结果；收到后只做安全cleanup |
| `IRunHostControl.respondDecision(DecisionResponse)` | App→worker; oneway | 含identity/decisionId/choiceId；同id同选择幂等，异选择、未知/迟到ID忽略。deadline或Binder death用冻结`STOP_AND_CLEANUP`；绝不在Binder callback thread执行用户代码 |
| `IRunHostControl.ackSnapshotConsumed(identity,snapshotId,snapshotRevision,terminalDigest)` | App→worker; oneway | App核验snapshot且durable RunAttempt CAS成功后发送；同digest重复幂等，错误identity/digest拒绝并保留snapshot。只有收到该ACK才可按cleanup contract释放可回收workspace/snapshot |

`setCallback`同步返回 `RunHostControlReply`；成功时含worker持有的 `IRunHostControl` binder，该binder是此identity唯一反向控制面。App在专用IO executor调用同步RPC，绝不从主线程或callback线程调用；worker Binder入口只做参数/identity校验并投递 per-session serial executor，材料复制/哈希/native cleanup都不占Binder线程。Worker所有状态迁移在该serial executor/锁内线性化；不持锁调用外部callback，不在callback中同步re-enter `IRunHost`。App客户端同步RPC本地超时不取消Binder操作：可重试的prepare/start/cancel/terminate/close复用原request ID；不允许第二个并发prepare/start。同identity reconnect替换callback后，worker重发尚未ACK的StartedRequest/DecisionRequest（复用原eventId/requestId），并通知已提交snapshot ref。App与Shizuku两种域都必须覆盖callback death、重连、重复/丢失StartedAck、延迟/重复decision response；Diagnose首版虽不创建decision，通用表面仍须实现。

v2 callback event envelope 为 `runId,generation,eventId,kind,payload`；event kind 固定 `PREPARE_COMPLETE=1, STARTED_REQUEST=2, PHASE=3, PROGRESS=4, DECISION_REQUEST=5, SNAPSHOT_AVAILABLE=6`。payload固定为 `PrepareComplete(prepareRequestId,code,preparedIdentity?)`、`StartedRequest(preparedIdentity,startRequestId)`、`Phase(phase)`、`Progress(phase,completed,total)`、`DecisionRequest(decisionId,schemaId,choices,absoluteDeadlineElapsedRealtimeMs,fallback)`、`SnapshotAvailable(snapshotId,snapshotRevision=1)`；run identity始终取envelope。StartedRequest在ACK前每2秒重送、最多10秒；decision request在响应或deadline前每2秒重送；重试复用`eventId`与业务request ID。其他event在session内单调递增且不要求业务ACK。Snapshot ref在App消费ACK前每2秒重送，重连立即重送；`SnapshotAvailable`只有快照ref，terminal内容只能经pull读取。log IPC 为独立 synchronous `IRunHostLogReceiver.appendLogBatch(LogBatch):LogBatchAck` 与 `closeLogStream(LogStreamEnd):LogStreamAck`，不与run event或terminal共用消息类型。log batch ≤64 KiB，sender用未ack `streamId/sequence`在断连后重送，receiver返回连续`acceptedThroughSequence`并去重；close marker带最后sequence及dropped计数，只属于日志transport。所有 IPC payload 仍受 U3 256 KiB request/snapshot、16 KiB 单 RunHost event 预算。

### 9.8 Terminal snapshot 是唯一结果 authority（H6-CRITIC-05）

worker 是其 `runId + generation + preparedIdentity` terminal snapshot 的唯一写入者；App `RunAttempt`中保存的terminal只是App读取该snapshot后的durable projection，不是第二个结果authority。RunTransport/Callback 的 `SNAPSHOT_AVAILABLE(identity,snapshotId,revision)`只提示某个不可变快照已可读取，不携带terminal、facts或cleanup payload。快照字段固定为 `runId,generation,preparedIdentity,snapshotId,snapshotRevision,terminal,factsDigest,factsSummary,cleanupDisposition`；`snapshotRevision`对唯一terminal固定为1。App 必须通过 `getTerminalSnapshot(identity,snapshotId)`重新读取，并核对 identity、revision、SHA-256 与本地 RunAttempt；callback、phase/progress、Log4j event 均不能作为结果。

worker 先把完整快照编码、写入其 destination private durable store 的临时对象、flush/fsync、原子提交 immutable identity key，然后才发 `SNAPSHOT_AVAILABLE`；有效 notification 必须引用已可读revision，早到/未提交ref是协议错误，App不凭它提交结果，只按界限重试pull。App 对 RunAttempt terminal 做 identity CAS 后，发送`ackSnapshotConsumed`；在 App durable CAS 前 worker 必须保留 snapshot 和 workspace。重复、乱序或早到通知均合并为同一个 identity/ref；丢失通知时 reconnect 后重发 ref，App恢复时也可按RunAttempt identity pull。快照写失败则不得发 available 通知，worker不伪造terminal；App按已批准规则保守形成`ABRUPT_END_UNKNOWN`，这只记录缺失结果的保守观察，不声称worker返回了另一terminal。相同identity+digest重复写幂等；同identity不同snapshot/digest属不可恢复冲突，worker拒绝覆盖并上报稳定contract failure，App不以第二份结果覆盖已提交terminal，尚未提交时按UNKNOWN关闭并保留冲突证据。跨App UID/Shizuku两域分别验证terminal先提交后通知、通知丢失/重复/乱序/早到、snapshot读取失败/身份不符/冲突、写失败及App重启pull；成功判据必须是App读取并提交snapshot，不是收到callback。

### 9.9 Host contextual loggerProvider 与 reserved ThreadContext（H6-CRITIC-06）

不改变 `PluginContext.logger(name): Logger`。`PluginRuntimeContextFactory` 用已加载的 authenticated plugin/module identity 与 UI_SESSION/RUN_SESSION scope 为每个 `PluginContext` 建立 logger-provider closure；closure 从现有 `PluginRuntimeEnvironment.loggerProvider(name)` 取同进程 delegate，再包成 Host contextual Log4j Logger（Host 实现基于 Log4j `ExtendedLoggerWrapper` 的 `logMessage` emission seam）。每次 Logger API emission 前 wrapper 覆写 reserved ThreadContext，再同步调用 delegate 使 Log4j event capture/AsyncAppender enqueue 完成，finally 恢复调用线程原 ThreadContext。字段固定为 `ghostlock.plugin.id`、`ghostlock.module.id`、`ghostlock.run.id`、`ghostlock.run.generation`；前两个从 Host authenticated contribution identity 创建，后两个仅从 run coordinator identity 创建。插件预先写入同名键时 Host 值覆盖该条事件；其他 ThreadContext 项保留。transport codec 原样传输这四个字段与其他 ThreadContext；App receiver 重投时不重写或猜测字段。

UI `PluginContext` logger scope 从该 UI session context 构造至 UI session close；RUN_SESSION logger scope从冻结 PluginSet/module context 构造至 run cleanup 和 native callback/Fd reader join 完成。Host 先阻止新事件、等待该 scope 内异步工作终结，再关闭 logger context lease；已排队事件在 AsyncAppender/event transport 内保留其 emission 时 captured context，scope 关闭后的新调用不再接受。无 run 的 UI 日志保留 plugin/module 字段，`ghostlock.run.id`与`ghostlock.run.generation`均缺省，不写空字符串或伪造 run。receiver重投不再套用当前 UI/run scope。验收用相同 loggerName 的两个 plugin、同一 plugin 两 module、并发两个 run，以及 plugin 预置 reserved keys/异步线程切换/close 后日志，确认每条 event 的归属由 Host identity 决定且无串扰；SDK API dump 保持 `Logger` 原签名。

## 10. 串行批次

1. 本轮 exact design 完成作者自检、非作者 critic 与用户认可；在此之前不进入production source/AIDL。
2. SDK/Host内部适配批：保持`PluginContext.logger(name)`公共合同及`PluginRuntimeEnvironment.loggerProvider` owner；实现App主进程、App UID `:flowhost`、Shizuku RunHost三进程Log4j2 bootstrap/contextual logger、两个独立transport appender/App receiver与native callback/FD→caller Logger helper及native-source/common C配套。此批不开放用户可达v2入口。
3. H5 run caller批：在现有IRunHost lifecycle下实现frozen Q/files、Payload/Finish、RunAttempt、RunTransport、worker terminal snapshot及v2双向AIDL/对称codec；App UID/Shizuku共用业务controller与PFD materializer，按U3字段取代v1业务DTO。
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
- RunTransport只含控制/decision/progress及snapshot reference通知，文件与日志不进入；产品终态只从App读取的不可变worker snapshot提交；
- RunAttempt STARTED、durable terminal、process death/panic/reboot与cleanup failure保持保守事实；
- App UID/Shizuku共用PFD materializer、re-admission与runtime，无direct path或第二production service；
- Diagnose走普通builtin Consumer路径并一次cutover；
- OpenSpec/API/KSP/Host unit/fixture/architecture门通过后才进入AVD，攻击成功仍须目标真机。
| 后继验证层 | 具体观察 | 可关闭的范围 |
| --- | --- | --- |
| 设计/静态 | OpenSpec strict、交叉链接、SDK-R1 owner/ref/slot一致性、v1可达路径清单、U1–U3合同/预算与目标UML | 只证明设计自洽；H6-CRITIC-03..06关闭及用户批准另记 |
| SDK/Host JVM | Q collector拒绝缺失/额外ref，repository revision/package lease/file digest、AUTO/PINNED/partial/CAS，单参数binder hydrate，Payload/Finish terminal表，STARTED same-identity重试/ACK丢失与attempt CAS竞争，合法/非法reboot complete result的重启projection，decision迟到/重复/失联fallback | 纯合同与进程内行为，不证明Binder/设备 |
| Android AIDL/AVD | App UID和Shizuku同一parcel codec、0/1/limit/limit+1大小与enum、FD转移/半成workspace逆序回收；每条同步/oneway RPC的timeout、requestId幂等、Binder thread不做阻塞工作及不可重入；两域分别验证StartedAck丢失/重试、decision延迟/重复/超时/death；三个进程各自LoggerContext启动/送达/关闭/重连、reserved MDC同名键/跨插件module并发隔离；snapshot commit-before-notify、ref早到/乱序/重复/丢失、pull/reconnect、flush/写失败/identity冲突、App CAS与worker snapshot digest一致；单线Diagnose及UI | Android集成，不宣称攻击真机成功 |
| 目标真机 | 明确设备serial/固件/插件closure/配置revision与产物digest；攻击entry、Host Payload实际效果、Finish、cleanup、唯一durable terminal及重启后attempt恢复的原始记录 | 仅对应设备与运行，按现行真机门归档；未执行保持NOT_RUN |

作者自检反例：若Q选中READY ref后repository更新同一record，worker不能从latest catalog重读；必须持有revision file lease并复核digest。若Shizuku worker在STARTED确认后完成Payload、App在terminal持久前死亡，重启只能从可达worker的合法snapshot恢复，否则记录ABRUPT_END_UNKNOWN，不能用日志或Operation success显示产品成功。若用户在decision弹窗出现时关闭UI，冻结deadline/fallback使worker转安全cleanup，不能隐式继续重试。这些是设计推演，不是运行证据。
