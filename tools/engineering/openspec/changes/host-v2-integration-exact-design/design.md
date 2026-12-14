# Host v2 replacement design：消费 typed SDK 与绑定 Container

## 0. Authority 与状态

本设计只定义 Host 如何消费 [SDK v2 exact design](../plugin-sdk-v2-exact-design/design.md#sdk-v2-exact-design)。SDK 类型、Provider/Resource语义与manifest不在此重复定义。

当前工作树已经删除 bundled diagnostic-v1 source、APK seed producer及直接Gradle/CMake装配；Host可在零builtin Attack时READY。用户已批准以真正 [bundled Diagnose v2](../builtin-diagnose-plugin/design.md)作为第一条产品纵切。旧BackendCatalogProjection/RunHostPluginLoader等v1硬编码源码仍待迁移，不能再被描述为production authority。本文所述v2 Host/Android运行仍NOT_RUN。

## 1. 可复用资产与必须退出的合同

可复用实现资产：

- versioned install directories、package scanning、dependency/classloader基础；
- App UID与Shizuku shell RunHost service、Binder/PFD/private workspace和physical lifecycle；
- Log4j2 App context、worker RPC appender、native callback/fd bridge与flush barrier；
- Compose Multiplatform、AndroidX owners、DataStore；
- Gradle package producer、KSP类型分析及fixture基础。

不得因复用而保留public OperationClient/Executor/Catalog、ServiceKey/Scope/Container、PluginStateComponent、ProviderSlot、Consumer/global Source、RunCleanupFact、semanticContentRoot或mandatory interaction lane。Host internal helper可以重写/复用，但不进入SDK。

## 2. 安装、Registry 与 isolation domain

Host把builtin与外部.glplugin.zip交给同一installer。每个group内plugin独立解压到versioned directory；安装目录是authority，Registry是持久化可重建cache。扫描只需解析plugin.conf建立索引；使用文件前按其非空sha256验证，空/缺省sha不检查。

Host分开保存global enabled与domain enabled。首闭环只写入/读取单一bundled Diagnose exact Attack + default App UID domain所需的最终binding record，并在普通run page显示选中Attack；不先造完整管理中心。后续多版本增量才通过窄产品管理/绑定 UI 暴露已安装版本、两层enable及需消歧的exact bindings，复用同一store；这些状态必须重启后保留，不能只存在于fixture。准备期isolation domain根为用户选定的精确Attack contribution/installation与Host domain ID。

Host按到达的消费者增量建立以下binding；只有首闭环root/Provider所需子集是第一批门：

- caller/domain/contract → one Operation implementation binding；
- caller/domain/SINGLE EP → one contribution binding；
- caller/domain/MULTIPLE EP → effective contribution list；
- caller/domain/ResourceType → 一个 ResourceCodec binding，默认使用该 type 的 SDK/KSP codec；零个自定义覆盖用默认值，一个自定义覆盖使用已绑定版本，多个未消歧覆盖报告activation conflict。

冲突在activation阶段可观察；插件不自行搜索版本。一次AttackRun冻结该run使用的PluginSet/bindings，安装或启用变化只影响新run。

## 3. Host App UI 与 AttackSession

Host运行页拥有Attack选择器和统一运行按钮。选择一个AttackDefinition并完成domain activation后，Host创建一个core AttackSession，并解析插件提供或明确选择的AttackUiProfile/Host最简终端模板；profile切换只销毁UI-local state，保留core preparation。Host不要求每个Attack具备固定的ResourceSelector入口；Attack UI可按需嵌入零个或多个ResourceSelector。

Host在插件Compose根提供LocalPluginContext、标准Lifecycle/ViewModel/SavedState owners、theme/window/locale、Compose resources与推荐Fluent环境。Host只共享实际提供的依赖包，不以整个androidx命名空间拒绝插件私有库。

没有可用UI时，只有Attack显式选择的Host模板可用；Host不推断first contribution或注入决策状态机。普通运行必须始终由Host按钮进入。

## 4. ResourceSelector 与 Host存储实现

ResourceSelector由Attack UI按需嵌入，但其通用行为由SDK/Host托管：existing、import、有效ProviderDefinition列表、选择和提交反馈。Provider只publish T。Host ResourceLibrary实现负责group-scoped user resources及package read-only resources、metadata index、revision、事务与索引；PluginStorage负责plugin-scoped install files/data/cache。ResourceCodec/Matcher/CrudHooks与UI ResourceEditor按ResourceType、domain和caller binding确定性解析，type owner负责T语义而Host保持transaction/index/path/delete-retry owner。

正常顺序：

1. Provider UI产生T；
2. Selector调用Library create/update；
3. 物理commit成功并返回ResourceRef<T>；
4. Selector确认generation仍有效；
5. 更新AttackSession preparation。

任何失败、取消或迟到结果都不改变当前ref。包内受保护resource编辑时复制到user library。ArtifactStore为KO/boot.img等提供stream/path/ref，不把大文件写入Document数据库。

## 5. Host run入口与 Container

运行开始时：

1. Host等待preparation I/O完成并调用AttackSession.getQ()；
2. AttackInputException回到preparation UI，不创建physical run；
3. Host按已选execution domain绑定Container，并只调用一次`AttackSession.execute(boundContainer)`；
4. AttackSession在插件内编排并按需调用一个或多个Operation，root调用沿`Container.execute(OperationRef,Q)`通过现有RunHost physical carrier传递OperationRef与完整Q；Host不再次直接调用Container；
5. 收到OperationOutcome<R>时，Host调用`AttackSession.onResult(outcome)`并由当前AttackUiScope展示业务结果；
6. 若Container不能交付业务终态，它抛出`RunInfrastructureFailure`。AttackSession.execute不转换或吞掉它，Host在execute调用边界捕获该异常，释放run occupancy并把该基础设施事实交给当前AttackUiScope单独展示；不调用onResult，不合成R或OperationOutcome；
7. Host关闭logging/runtime/workspace；close failure只记日志，不改已收到的outcome。

Container隐藏AIDL、PFD、workspace与physical DTO。取消映射cooperative stop，插件自行清理/exit；Host不默认kill。Host death由worker检测后请求stop、尽量cleanup并exit，不设计restart recovery。

Host不读取Q字段；generated transport metadata随encoded request列出Q引用的ResourceRef/ArtifactRef。Container在同一run snapshot冻结exact ref/revision，worker-scoped Library/Artifact ports只解析该snapshot中的ref。首闭环实现ResourceRef冻结/读取；Artifact在其后续Diagnose增量复用此路径。缺失、revision drift、materialize/decode失败发生在Operation入口前并由Container抛出RunInfrastructureFailure。

## 6. Logging 与 native

App/Host/插件UI都使用同一产品Log4j2 context中的独立logger。worker plugin logger经RPC appender重投；native callback/fd进入worker插件logger。记录与barrier走日志基础设施，不复活LogHub/LogDraft或混入Operation result。writer/post-processing后续。

Host parent loader为SDK及其明确共享依赖提供稳定identity，包括选定JNA；Android packaging提供匹配jnidispatch。当前target的manifest native-search目录在worker加载前配置。Host不创建插件binding、不解析symbol、不禁止trusted plugin的JNA/JNI/System.load或同进程native类型。

## 7. Bundled Diagnose v2 Host walkthrough

以下是本活跃计划后续能力全部到达后的合并目标，不是首闭环前置。首闭环只取其中统一安装、exact Attack/default App UID binding、Live Provider→ResourceRef、一个suspend transported root与final report路径；Shizuku及其他能力属于后续增量。

1. APK发现真正 `bundled-plugins/diagnose` package并交给普通installer；首闭环Registry/run page读取exact Attack/default domain record，后续产品管理UI才展示多版本global/domain enabled与binding。后续用户选择不得被bundle更新覆盖。
2. Host列出exact Diagnose AttackDefinition，完成首闭环root与Provider binding后创建AttackSession和graphical UI；其他Operation、EP、resource-hook binding在真实consumer到达时加入。
3. 用户在ResourceSelector选择existing/import/Live Provider。Provider publish DiagnosePlanDocument；codec/hooks/Library commit成功且generation仍有效后Selector才把ResourceRef写回session。ArtifactStore独立返回optional ArtifactRef。
4. 首闭环preparation只需Live Provider与generated/default codec；root Q含ResourceRef。额外local Operation、Artifact、Payload/Finish等仅在对应Diagnose production consumer满足具名caller/边界/用户可观察作用判据后增量加入。
5. runtime overlay显示plugin-local Continue/Stop与MinimalRunLog；decision/logs不等于R。Continue后Host按全局设置绑定默认App UID或用户明确选择的Shizuku Container。
6. session调用Container；worker按冻结binding解析root Operation，读取PluginFiles data和frozen resources/artifact，写Log4j2并执行无特权只读检查。基线不要求JNA/native。
7. 收到OperationOutcome<DiagnoseReport>时，Host只把该真实outcome交给onResult并更新runtime overlay。若panic/transport先断，Container抛RunInfrastructureFailure，经AttackSession.execute传播；Host在该execute调用边界释放run占用并由AttackUiScope单独展示，不调用onResult，也不伪造R/outcome；已提交资源仍在Library。

这条链中Host不解释Document字段/Q/诊断阶段，Provider不管理持久化，UI拿不到Container，builtin来源不改变runtime。

## 8. Consumer-driven production increments

Host不得先实现完整SDK foundation再等待plugin。首个增量与真实 `bundled-plugins/diagnose` 同时交付：统一installer discovery、最小exact Attack/default-domain record、one Provider/typed ResourceLibrary path、Attack preparation/run/overlay、App UID Container mapping和final R。它只删除该纵切已经替代的旧Host caller。

后续增量由同一Diagnose production caller逐项拉入existing/import/Artifact/hooks、其它Operation/EP、Payload/Finish、Fluent/settings/files/storage/logging、Shizuku及多版本binding UI。每项先满足具名caller、实现/物理/版本边界和用户可观察作用，再同批增加Host implementation与focused fixture；fixture本身不算consumer，也不宣称product closure。

切换不保留v1兼容层；当前没有v1 bundled plugin可回退。某个后续增量失败只阻断该能力，不取消已经观察到的首闭环，也不重新引入diagnostic-v1。

## 9. 验证

- 首闭环fixtures/product：real package fresh install/restart、minimum exact Attack/default-domain record、one Provider→ResourceRef commit、App UID Container与final report；fixture不能替代真实package。
- 后续Registry/binding：部分安装/升级/多版本、global+domain UI、contract conflict、SINGLE/MULTIPLE与per-caller selection在相应Diagnose consumer到达时验证。
- 后续UI/Resource/context：existing/import、codec/matcher/editor/CRUD hooks、Artifact、Fluent/settings/files/storage、decision/MinimalRunLog逐项与Diagnose production caller同批验证。
- 后续Android：Shizuku、PFD/workspace、cooperative stop、host death、panic/no-outcome和logging barrier按相应consumer增量验证，不阻断App UID首闭环。
- 真实43499 preparation/native/panic风险窗口另按后继真机门验证；Diagnose不标攻击supported。

## 10. Deferred

Desktop Container、高级UI↔worker KRPC decision API、完整Custom runtime、Exporter、在线仓库/签名、发布后Resource迁移、D8工具、日志writer、真实43499/Extractor与optional native/JNA Diagnose probe。Diagnose所需最小Host管理/exact binding UI属于当前纵切。远期项不阻断Android首批，也不授权预建公共抽象。
