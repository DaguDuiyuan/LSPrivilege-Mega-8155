# Host v2 replacement design：消费 typed SDK 与绑定 Container

## 0. Authority 与状态

本设计只定义 Host 如何消费 [SDK v2 exact design](../plugin-sdk-v2-exact-design/design.md#sdk-v2-exact-design)。SDK 类型、Provider/Resource语义与manifest不在此重复定义。

当前工作树已经删除 bundled diagnostic-v1 plugin、APK seed producer及直接Gradle/CMake装配；Host可在零builtin backend时READY。旧BackendCatalogProjection/RunHostPluginLoader等硬编码源码仍待迁移，不能再被描述为production authority。本文所述v2 Host/Android运行仍NOT_RUN。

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

Host分开保存global enabled与domain enabled。准备期 isolation domain 的根为用户选定的精确 Attack contribution/installation 与 Host domain ID。Host只收集两者都为真的安装版本，加载contract identity/shape，合并相同合同，并在创建AttackSession或显示Provider UI前建立：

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

ResourceSelector由Attack UI按需嵌入，但其通用行为由SDK/Host托管：existing、import、有效Provider列表、选择和提交反馈。Provider只publish T。Host ResourceLibrary实现负责group-scoped user resources及package read-only resources、metadata index、事务与索引；PluginStorage负责plugin-scoped install files/data/cache。ResourceCodec按ResourceType、domain和caller binding确定性解析，type owner负责T语义。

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
3. Host读取应用已有的全局execution-domain设置，绑定App UID或Shizuku Container；
4. Host调用AttackSession.execute(boundContainer)；
5. core插件经Container执行root或多个Operation；
6. Host调用`AttackSession.execute(boundContainer)`，core调用`Container.execute(OperationRef,Q)`，Container通过现有RunHost physical carrier传递OperationRef+完整Q；
7. worker返回OperationOutcome<R>时，Host交给AttackSession.onResult和当前runtime UI；若panic/death/transport中断导致无outcome，Host报告独立RunInfrastructureFailure、关闭run占用并通知session/UI观察面，不合成R或OperationOutcome；
8. Host关闭logging/runtime/workspace；close failure只记日志，不改已收到的outcome。

Container隐藏AIDL、PFD、workspace与physical DTO。取消映射cooperative stop，插件自行清理/exit；Host不默认kill。Host death由worker检测后请求stop、尽量cleanup并exit，不设计restart recovery。

## 6. Logging 与 native

App/Host/插件UI都使用同一产品Log4j2 context中的独立logger。worker plugin logger经RPC appender重投；native callback/fd进入worker插件logger。记录与barrier走日志基础设施，不复活LogHub/LogDraft或混入Operation result。writer/post-processing后续。

Host parent loader为SDK及其明确共享依赖提供稳定identity，包括选定JNA；Android packaging提供匹配jnidispatch。当前target的manifest native-search目录在worker加载前配置。Host不创建插件binding、不解析symbol、不禁止trusted plugin的JNA/JNI/System.load或同进程native类型。

## 7. 43499 + Extractor Host walkthrough

1. Host列出43499 AttackDefinition，创建一个AttackSession和graphical UI。
2. 用户进入Attack UI按需嵌入的ResourceSelector选择Extractor；Host解析已激活的core Provider EP contributions并创建选中Provider UI。
3. Provider经typed Extractor proxy产生ProfileDocument；Library commit成功后Selector取得ResourceRef并写回session。
4. 用户设置CPU=4、tries=20、Payload与Finish并点击Host run。
5. Host调用getQ得到完整Q；然后按全局设置绑定Shizuku Container。
6. Host调用`session.execute(boundContainer)`；core调用Container；worker按已冻结binding解析root Operation，插件JNA/native执行并返回outcome。
7. onResult更新runtime overlay；日志由Log4j2筛选显示。若攻击panic导致transport先断，Host报告RunInfrastructureFailure并释放run占用而不伪造R或OperationOutcome；已保存Profile仍在Library。

这条链中Host不解释Profile字段/Q/攻击阶段，Provider不管理持久化，UI拿不到Container。

## 8. Production迁移顺序

1. 删除/替换旧public SDK、schema、generated contracts与Host tests，不迁移旧白盒/黑盒测试。
2. 实现contract generation、typed proxy、flat EP/Contribution、bindings和PluginContext。
3. 实现ResourceLibrary/ArtifactStore/PluginStorage/PluginFiles、ResourceSelector和Compose environment。
4. 建立Container→现有App/Shizuku RunHost exact mapping，删除BackendSpec/Flow/Diagnose loader/projection。
5. 以真实43499 core + Extractor Provider作为第一条production纵向切片；再迁移其他backend。

切换时不保留v1兼容层；当前没有v1 bundled plugin可回退。阶段失败只恢复到该阶段前的源码/构建状态，不重新引入diagnostic-v1为目标。

## 9. 验证

- Registry/install fixtures：HOCON group部分安装、独立升级、多版本、global+domain enable、rebuild cache和optional SHA。
- Loader/binding fixtures：contract shape合并/冲突、per-caller Operation/SINGLE binding、MULTIPLE列表和published-only Custom proxy。
- UI/Resource fixtures：standard Compose environment、profile切换保留core、Provider generation、commit-before-ref、Artifact streaming。
- Android host tests：App/Shizuku Container、PFD/workspace ownership、cooperative stop、host death self-exit、唯一outcome和logging barrier。
- 产品/设备：真实43499 preparation、Payload/Finish、native与panic风险窗口按既有真机门验证；其前的设计、JVM和AVD结果不标supported。

## 10. Deferred

Desktop Container、高级UI↔worker KRPC decision API、完整Custom runtime、Exporter、在线仓库/签名、发布后Resource迁移、D8工具、日志writer和最终Host管理/binding UI。它们不阻断Android首批，也不授权预建公共抽象。
