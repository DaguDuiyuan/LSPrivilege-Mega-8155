# 仓库目录归位：物理位置变，产品与构建身份不变

<a id="layout-target"></a>

## 目标与不变量

依据：2026-12-03，目录与构建入口核对至 `adc08144`。目标同时满足两条要求：**根 `plugin/` 给插件作者；宿主与 App 随附组件归 `app/`，但不能把独立模块塞进 Android 模块根或源码集。** 先确定目录的角色：分组回答“去哪里找”，模块根回答“从哪里构建”，源码集回答“哪些文件一起编译或测试”。模块自己的清单、构建脚本、资源、API 基线可以与其 `src/` 共存，另一个独立构建单元不行。

```text
app/                                  产品分组；不是 :app 的物理模块根
  android/                            :app，唯一负责装配 APK 的模块
    src/{main,test,androidTest}/       产品源码、本地单测、Android 仪器测试
  plugin-host/                        宿主子系统分组；此处没有 src/ 或构建脚本
    package-model/                    :plugin:core；宿主读取的清单、身份与校验
    runtime/                          :plugin:host；宿主加载与执行插件
    testing/                          独立测试依赖，不是 runtime 的测试源码集
      testkit/                        :plugin:testkit；宿主测试调用的工具库
      fixture/                        :plugin:host-fixture；供加载测试使用的独立 JAR
  logging-runtime/                    :logging-runtime；App 所有，保留独立 JVM 验证
  bundled-plugins/                    随 App 分发的插件，不是 SDK 或 APK 源码集
    diagnose/                         :plugin:packages:diagnose；单独产包
plugin/                               插件作者入口，不嵌套另一个 sdk/
  api/                                插件公共合同；自己的 API 基线跟随本模块
  ui-api/                             仅实现界面时使用的公共合同
  operation-ksp/                      构建插件用的编译期处理器，不属于运行时
  native-source/common/               具体 native 插件直接编入的公共源码，非 Gradle 模块
docs/                                 文档按用途分，不放项目源码或构建工具
  development/                        日常开发规范、当前图与目标图（区分时间视点）
  analysis/                           调研、分析与证据，不充当当前架构入口
  archive/                            退役资料；旧 UML 在这里保留历史身份
  profile/                            面向配置维护者的格式与适配文档
tools/                                工程操作，不随 APK 交付
  engineering/                        OpenSpec、Beads、skills、安装与依赖仍在同一入口
  tests/                              现有工具回归和宿主侧测试入口；其余工具不重排
build-logic/                          Gradle 编译的构建逻辑；不是产品模块
gradle/                               wrapper 与 Gradle 自身配置；不是构建逻辑源码
.github/workflows/                    GitHub 发现 CI 的约定位置
```

**为什么移动 Android 模块根。** 当前 `app/` 是有 `build.gradle.kts`、`proguard-rules.pro` 和 `src/` 的 APK 模块。继续保留 `app/src` 再加模块只会重现混排；把独立库挪进 `src/main` 会改变编译边界；另起顶层 `host/` 虽然便宜，却又把宿主拆出 App 产品区。本方案将 APK 模块整体归位到 `app/android/`。普通业务代码和只测它的用例仍在各自模块的源码集中，不因为目录整理就拆新模块。package-model 是 APK 和 Host 的共同依赖；fixture 必须能单独加载；独立运行时、样品与 source-only 公共源码不互相冒充。

**不变量。** 通过根 settings 的 `projectDir` 分开 Gradle 逻辑 ID 和磁盘路径。所有原 ID、任务、包名、API/ABI、插件身份、产物位置约定和 owner 均不变。特别是 `:app` 仍产 APK，`:plugin:packages:diagnose` 仍产独立插件，不进入 App 的编译/运行类路径。新的物理分组不隐式变成 Gradle 模块；不留软链接、转发脚本或第二份源码。原“统一 plugin/ 子树”的物理约定以及 `:app` 根路径变更须按本次差异请批；原打包隔离和批准记录不改写。

<a id="plugin-cutover"></a>

## APK 模块与宿主一次归位（gl-877.1）

**谁直接使用。** `:app` 依赖 `:plugin:core`，`:plugin:host` 也依赖并导出它；KSP 与 testkit 的 core 依赖位于测试配置。核心模型的生产职责是宿主识别/校验插件包，而不是作者实现插件的 SDK，因此移到 `app/plugin-host/package-model/`，不塞进 `app/src`，不把它锁在 Host 实现里，也不撤销已有可见性。Host 的 JVM 测试直接依赖 testkit、并加载单独构建的 host-fixture JAR。当前查到的 testkit 外部模块消费者是 Host 测试，而不是插件构建；保持其逻辑坐标和调用能力，不凭名字将它宣称为公开开发套件。与之相反，`native-source/common` 是具体插件直接编译使用的 source-only 入口，原设计明确它不属于 Host；因此原位保留。

**切换与路径消费者。** 一次交付以下两项，避免中间提交出现“模块与 `src/` 同层”：

1. 将原 `:app` 的受跟踪输入（`app/build.gradle.kts`、`app/proguard-rules.pro`、整个 `app/src/`）一并搬入 `app/android/`，显式映射 `:app`。它的构建目录已指向仓库 `build/app`，不随源目录改名；生成物不搬。模块自身相对地址随模块移动，**从仓库根读 `app/src`、从文件位置回溯根或跨目录取输入的地址不能照抄**。同批更新实际使用旧路径的构建与引用：包括读取版本号的 `.github/workflows/build.yml`、`tools/kotlin_architecture_d0.py` 与其回归、Android/native 构建输入和有效计划的直接执行入口；历史证据中当时的路径不批改。不得因为路径失效跳过输入或放宽检查。
2. 按上图移动 core、host、testkit、host-fixture、packages:diagnose 五个模块的完整目录；四个插件作者入口不动。`:plugin:host` 指向叶子 `app/plugin-host/runtime/`，**不是**父分组；原隐式父项目 `:plugin:packages` 映射到 `app/bundled-plugins/`，不依赖遗留空目录。更新内置插件、本地与 CI 打包所消费的物理输入及原内置设计的当前指针；不机械替换 Kotlin 包名、逻辑 ID 或产物路径。

**旧入口与验收。** 在无旧输出、无空目录兜底的检出中，`./gradlew projects` 仍解析原项目集合；`:app` 的实际 projectDir 为 `app/android`、`:plugin:host` 的为 `app/plugin-host/runtime`，两个分组根均无受跟踪的 `src/` 或模块构建文件。按工作流相同的版本读取方式能从新构建脚本取到预期值；原 architecture 检查和对应回归必须实际读到新 App 源树并保持对原违规的识别，不能以扫空结果通过。运行 `:app:testDebugUnitTest` 并核对实际用例执行，Android 仪器测试原入口仍可发现；`plugin/` 第一层只有上述四个作者入口，五个迁出的旧子树不再有受跟踪文件或活动路径消费者。在仓库根执行 `./gradlew :plugin:api:checkPluginApiV2Dump :plugin:ui-api:checkPluginUiApiV2Dump :plugin:operation-ksp:test :plugin:core:jvmTest :plugin:host:jvmTest`，确认原测试实际执行、Host 加载真实 fixture，不重生成基线来过门。再以原 `:plugin:packages:diagnose:verifyGlPluginZip` 和 `:app:assembleDebug` 核实 App 仍装配独立的内置插件包；维持原类路径隔离、构件校验及适用设备门，不以构建成功冒充运行通过。若发现已有受支持的插件工程直接消费待迁文件路径，仅暂停相应路径切换，先交接，不保留两份源码。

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
- `gl-at4` 改动宿主、SDK 和日志模块；两项物理搬迁都等待它交接最终文件（日志批经 APK/宿主批传递依赖），不以“工作树干净”代替交接。APK/宿主批先将 `app/` 释放为纯产品分组，再落地日志模块；新依赖是可验收的目录结构，不是 SDK 测试依赖。因此实际合入顺序为 `gl-at4 → gl-877.1 → gl-877.2`，不要求日志改动先行，也不把文档批串在后面。
- 每个子批将路径切换、直接消费者修订、旧入口清理同批提交；新入口通过不自动证明旧入口已退出。保留历史记录中的旧路径，排查只针对活动读者。若发现仓外仍受支持的物理路径消费者，先处理其迁移/兼容合同，不能默设无人使用。真正改变已批准合同或 owner 时停在受影响的批次，走原差异审查，不借整理改行为。
- 三批各自的完成条件均满足、真实依赖和旧入口已收口才算整体完成。计划校验不等于实施或真机通过；未执行产品门保持 `NOT_RUN`。
