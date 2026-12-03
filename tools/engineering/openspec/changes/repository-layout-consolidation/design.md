# 仓库目录归位：物理位置变，产品与构建身份不变

<a id="layout-target"></a>

## 目标与不变量

依据：2026-12-03，目录和直接依赖核对至 `01ac2d49`。**根 `plugin/` 的读者是编写插件的人；只有他们编写、构建或测试插件时直接使用的合同、工具或公共源码才属于这里。** 类型与插件有关、Host 传递暴露它、内部测试依赖它，都不是把实现放在作者入口的理由。

```text
plugin/                         给插件作者使用，不再套一层 sdk/
  api/                          插件实现调用的公共接口
  ui-api/                       插件提供 UI 时使用的接口
  operation-ksp/                构建插件时使用的编译期处理器
  native-source/common/         具体 native 插件直接编入的公共源码；非宿主库
app/
  src/                          Android 应用代码
  plugin-model/                 原 plugin/core；宿主读取的包身份、清单、目录模型和校验
  plugin-host/                  原 plugin/host；发现、装载和运行插件的宿主实现
    testing/testkit/            当前用于宿主验收的测试工具
    testing/host-fixture/       由宿主测试加载的独立插件样品
  bundled-plugins/diagnose/     App 随附的产品插件，不是 SDK 示例
  logging-runtime/              原顶层日志模块；仍独立构建
docs/{development,analysis,archive,profile}/   原文档分类
tools/engineering/              OpenSpec、Beads、skills 和依赖原位
```

目录说明服务对象，不改变编译、发布或加载边界。保留 Gradle ID、任务路径、构件、包名、API/ABI、插件身份及 App 的日志 owner。`app/plugin-model/` 仍是独立的 `:plugin:core`，不是 `:app` 的源码集，更不依赖 Android App；同理，内置插件虽然与 App 放在一起，仍独立产包，不进入 App 编译或运行类路径。原设计的“统一 plugin/ 子树”与新布局有明确分歧；本次请批仅取代这一物理约定，不重写原批准记录。没有行为或组件关系变化；只更新因搬迁失效的现行路径及布局说明，不复制正文或重画运行架构。

<a id="plugin-cutover"></a>

## 插件作者入口与 App 宿主归位（gl-877.1）

**谁直接使用。** `:app` 依赖 `:plugin:core`，`:plugin:host` 也依赖并导出它；KSP 与 testkit 的 core 依赖位于测试配置。核心模型的生产职责是宿主识别/校验插件包，而不是作者实现插件的 SDK，因此直接移到 `app/plugin-model/`，不塞进 `app/src`，不把它锁在 Host 实现里，也不撤销已有可见性。Host 的 JVM 测试直接依赖 testkit、并加载单独构建的 host-fixture JAR。当前查到的 testkit 外部模块消费者是 Host 测试，而不是插件构建；保持其逻辑坐标和调用能力，不凭名字将它宣称为公开开发套件。与之相反，`native-source/common` 是具体插件直接编译使用的 source-only 入口，原设计明确它不属于 Host；因此原位保留。

**切换。** 五个逻辑模块按上图移动：core、host、testkit、host-fixture、packages:diagnose。其余四个原入口不动。由根 `settings.gradle.kts` 的 `projectDir` 指向真实目录；原隐式父项目 `:plugin:packages` 映射到 `app/bundled-plugins`，不靠遗留空 `plugin/packages/` 维持配置。产品包仍经现有的独立打包和 App 装配合同交付。更新构建脚本、测试、CI 和现行文档中直接读取旧物理位置的地方；区分输入源码路径与既有构件/输出路径，不机械改包名、Gradle ID、API dump 或产物名。特别核对根构建文件对内置插件源码的读取，以及内置插件移动后对原位公共源码的相对引用。实施时在[原内置插件设计](../builtin-diagnose-plugin/design.md)的现行入口指向本布局；保留历史批准和当时路径。

**旧入口与验收。** 在无旧输出、无空目录兜底的检出中，`./gradlew projects` 仍解析原项目集合；`plugin/` 第一层只有上述四个作者入口，五个迁出的旧子树不再有受跟踪文件或活动路径消费者。在仓库根执行 `./gradlew :plugin:api:checkPluginApiV2Dump :plugin:ui-api:checkPluginUiApiV2Dump :plugin:operation-ksp:test :plugin:core:jvmTest :plugin:host:jvmTest`，确认原测试实际执行、Host 加载真实 fixture，不重生成基线来过门。再以原 `:plugin:packages:diagnose:verifyGlPluginZip` 和 `:app:assembleDebug` 核实 App 仍装配独立的内置插件包；维持原类路径隔离、构件校验及适用设备门，不以构建成功冒充运行通过。若发现已有受支持的插件工程直接消费待迁文件路径，仅暂停相应路径切换，先交接，不保留两份源码。

<a id="logging-cutover"></a>

## 日志：归 App 所有，不合并模块（gl-877.2）

**切换。** 原 SDK 路径 `plugin/api/` 这次不动。但 `Log4jRuntimeTest.kt` 从工作目录通过 `../plugin/api` 读取 SDK 源文件和构建文件；日志模块挪动仍会使它们失效。因此由**本批**从逻辑项目 `:plugin:api` 的 `layout.projectDirectory` 定位两个文件，在现有 JVM Test 任务中声明输入并传给原断言，不依赖插件搬迁。基线中只有 `:app` 直接依赖 `:logging-runtime`；插件 API 使用上游 Log4j API，不依赖这个运行时。Android/JVM 两个编译目标是保留独立编译和 JVM 验证的理由，不是占用仓库顶层的理由。将整个模块移至 `app/logging-runtime/`，只改物理映射与真实路径消费者；`:app` 的依赖、日志配置资源、已有 JVM 和 Android 源集不变。本次明确**不**合并到 `app/src`，也不为假想消费者建立 `shared/`。

**旧入口与验收。** 原根目录不再有受跟踪的模块文件；使用原任务路径运行 `./gradlew :logging-runtime:jvmTest :app:assembleDebug`，确认测试读到 SDK 输入，App 从新目录编译/装配该模块，仍使用原 Log4j 配置资源；以原模块建成的旧输出或缓存不能证明新路径成功。至少一次在无旧模块输出的受控环境复验受影响任务，既有发布/设备证据不得因迁移改标通过。

<a id="navigation-cutover"></a>

## 文档与工具：区分日用入口和历史（gl-877.3）

**切换。** 在现有中英文 README 的开发入口分别直达当前 UML、目标 UML 和现有开发环境/工程工具入口；当前图和目标图各留一份。把 `docs/development/old-full-process-uml.md` 按现有归档命名规则归位到 `docs/archive/`，保留历史原文、原路径和原快照来源，改归档头及现行直接引用（含当前图、`docs/archive/INDEX-plans.md`）。两份 README 的 `core/lib/mpack` 链接当前无对应目录；核实实际依赖/分发来源后修链接或改正 vendored 说法，不因目录失效删除必要署名或许可证。

**不搬的部分。** 不逐篇重编 `docs/analysis/`，不批改历史证据中的旧路径；`tools/engineering/`、Gradle wrapper 和 build-logic 保持原位。`tools/tests/` 的 CMake 测试与 Python 工具回归用途不同：只在现有开发环境相应命令旁说明各自入口，不挪已被构建消费的目录。不趁此重分 App 包、重新发布 SDK 或扩建文档索引。

**旧入口与验收。** 从两份 README 分别能找到当前、目标和工程操作入口，从当前图与归档索引能打开旧快照；现行相对链接从所在文件解析正确。按最终 mpack 说法核对来源和署名。若文档批先于源码批，文档不把拟议目录写成已存在；各源码批切换时同步其直接指针。文档批不触发产品构建。

## 执行依赖与完成定义

- 本次只出计划。用户批准前不认领实施；原合同和各自未完成的审批/门禁不变。实现任务、依赖、审批和实测证据以 Beads 为准。
- `gl-at4` 改动宿主、SDK 和日志模块；两项物理搬迁都等待它交接最终文件，各自直接依赖 `gl-at4`，不以“工作树干净”代替交接。插件批不再搬 SDK，日志批不再消费插件批的产出；两者没有先后依赖。但都要改根 settings 并用共享构建，实际写入/集成串行或在独立工作树中协调。文档批没有这条依赖。
- 每个子批将路径切换、直接消费者修订、旧入口清理同批提交；新入口通过不自动证明旧入口已退出。保留历史记录中的旧路径，排查只针对活动读者。若发现仓外仍受支持的物理路径消费者，先处理其迁移/兼容合同，不能默设无人使用。真正改变已批准合同或 owner 时停在受影响的批次，走原差异审查，不借整理改行为。
- 三批各自的完成条件均满足、真实依赖和旧入口已收口才算整体完成。计划校验不等于实施或真机通过；未执行产品门保持 `NOT_RUN`。
