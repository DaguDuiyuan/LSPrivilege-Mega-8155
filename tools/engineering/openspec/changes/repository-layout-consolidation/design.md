# 仓库目录归位：物理位置变，产品与构建身份不变

<a id="layout-target"></a>

## 目标与不变量

依据：2026-12-03，工作树基线 `a71c6494`。从插件作者找 API、Host 维护者找加载实现、测试作者找样品、App 维护者找日志配置，以及读者找当前设计这五种用法出发。只改变其中有歧义的入口。

```text
app/
  src/                       原 App 源码与 Android 适配，保持
  logging-runtime/           原顶层 logging-runtime；仍独立构建
plugin/
  sdk/{api,ui-api,operation-ksp}/  公共合同、UI 合同、编译期处理器
  host/                      宿主实现，保持
  package-model/             原 core：包身份、清单、目录模型和校验
  packages/diagnose/         实际内置插件，保持
  testing/{testkit,host-fixture}/  测试工具库、单独构建供 Host 加载的插件样品
  native-source/common/      不属于单一插件包的共享源码，保持
docs/{development,analysis,archive,profile}/   保持四个用途不同的现有入口
tools/engineering/           OpenSpec、Beads、skills 和依赖原位
```

图中的新中间目录只分组，不是新 Gradle 项目。保留现有项目 ID、任务路径、构件名、Kotlin/Java 包名、SDK API/ABI、插件身份与产物内容约定，不改公开依赖和产品日志的 owner。用根 `settings.gradle.kts` 的 `projectDir` 将原 ID 映射到新目录；例如 `:plugin:api` → `plugin/sdk/api`、`:logging-runtime` → `app/logging-runtime`。不添加旧路径副本、符号链接、转接模块或新脚本。没有行为或组件关系变化，不重画当前/目标架构，只修移动造成的现行路径失效。

<a id="plugin-cutover"></a>

## 插件：按使用者归位（gl-877.1）

**切换。** 将 `plugin/{api,ui-api,operation-ksp}` 分别移入 `plugin/sdk/`，`plugin/{testkit,host-fixture}` 移入 `plugin/testing/`，`plugin/core` 移至 `plugin/package-model`。保留六个模块各自的源码集、基线和构建文件。Host 的 JVM 测试把 fixture 当独立 jar 加载；它不能合并为普通测试源码。package-model 有 App 和插件 Host 两个消费者，不并入其中之一。共享 native 代码并非 Gradle 子模块，保留现有 CMake 来源；不为目录对称调整它。

**先解除一条真实路径依赖。** 基线的 `Log4jRuntimeTest.kt` 直接从 `../plugin/api/src/…/PluginRuntimeContracts.kt` 和 `../plugin/api/build.gradle.kts` 读 SDK 的公开日志合同。插件目录或日志测试工作目录挪动都会使它失效。此批让已有 JVM Test 任务按逻辑项目 `:plugin:api` 的 projectDirectory 定位这两个文件，声明为 Gradle 测试输入并传给原测试，保留原断言；不把 SDK 搬进日志模块，也不靠切换测试工作目录。用同一提交切换六个 projectDir、源码目录及所有直接消费旧物理路径的构建、CI、测试或现行设计指针。不得把包名、Gradle ID 或 API dump 中合法的逻辑名称一并替换。

**旧入口与验收。** 旧物理目录无受跟踪源码、无活动读者，生成物不作为“未搬完”的证据，也不清理别人的构建目录。在仓库根运行 `./gradlew projects`，原 ID 集合仍在且没有多余分组项目；再运行 `./gradlew :plugin:api:checkPluginApiV2Dump :plugin:ui-api:checkPluginUiApiV2Dump :plugin:operation-ksp:test :plugin:core:jvmTest :plugin:host:jvmTest :logging-runtime:jvmTest`。原 API 基线不得为使任务通过而重生成；原 Host 集成用例须实际用新位置构建的 fixture，SDK 日志合同用例须实际运行。若搬迁影响 Android 构建/装配，再走原适用构建、设备门，不以 JVM 结果代替。

<a id="logging-cutover"></a>

## 日志：归 App 所有，不合并模块（gl-877.2）

**切换。** 基线中只有 `:app` 直接依赖 `:logging-runtime`；插件 API 使用上游 Log4j API，不依赖这个运行时。Android/JVM 两个编译目标是保留独立编译和 JVM 验证的理由，不是占用仓库顶层的理由。将整个模块移至 `app/logging-runtime/`，只改物理映射与真实路径消费者；`:app` 的依赖、日志配置资源、已有 JVM 和 Android 源集不变。本次明确**不**合并到 `app/src`，也不为假想消费者建立 `shared/`。

**旧入口与验收。** 原根目录不再有受跟踪的模块文件；使用原任务路径运行 `./gradlew :logging-runtime:jvmTest :app:assembleDebug`，确认测试读到 SDK 输入，App 从新目录编译/装配该模块，仍使用原 Log4j 配置资源；以原模块建成的旧输出或缓存不能证明新路径成功。至少一次在无旧模块输出的受控环境复验受影响任务，既有发布/设备证据不得因迁移改标通过。

<a id="navigation-cutover"></a>

## 文档与工具：区分日用入口和历史（gl-877.3）

**切换。** 在现有中英文 README 的开发入口分别直达当前 UML、目标 UML 和现有开发环境/工程工具入口；当前图和目标图各留一份。把 `docs/development/old-full-process-uml.md` 按现有归档命名规则归位到 `docs/archive/`，保留历史原文、原路径和原快照来源，改归档头及现行直接引用（含当前图、`docs/archive/INDEX-plans.md`）。两份 README 的 `core/lib/mpack` 链接当前无对应目录；核实实际依赖/分发来源后修链接或改正 vendored 说法，不因目录失效删除必要署名或许可证。

**不搬的部分。** 不逐篇重编 `docs/analysis/`，不批改历史证据中的旧路径；`tools/engineering/`、Gradle wrapper 和 build-logic 保持原位。`tools/tests/` 的 CMake 测试与 Python 工具回归用途不同：只在现有开发环境相应命令旁说明各自入口，不挪已被构建消费的目录。不趁此重分 App 包、重新发布 SDK 或扩建文档索引。

**旧入口与验收。** 从两份 README 分别能找到当前、目标和工程操作入口，从当前图与归档索引能打开旧快照；现行相对链接从所在文件解析正确。按最终 mpack 说法核对来源和署名。若文档批先于源码批，文档不把拟议目录写成已存在；各源码批切换时同步其直接指针。文档批不触发产品构建。

## 执行依赖与完成定义

- 本次只出计划。用户批准前不认领实施；原合同和各自未完成的审批/门禁不变。实现任务、依赖、审批和实测证据以 Beads 为准。
- `gl-at4` 的日志/SDK 变动涉及同一批文件。插件批消费该批已交接的最终构建、SDK 和测试输入；不以“工作树干净”代替交接。日志批再消费插件批交付的位置无关测试，因此 `gl-at4 → gl-877.1 → gl-877.2`。文档批没有这条依赖；独立工作树可并行，同一工作树和共享构建仍按已有排他规则执行。
- 每个子批将路径切换、直接消费者修订、旧入口清理同批提交；新入口通过不自动证明旧入口已退出。保留历史记录中的旧路径，排查只针对活动读者。若发现仓外仍受支持的物理路径消费者，先处理其迁移/兼容合同，不能默设无人使用。真正改变已批准合同或 owner 时停在受影响的批次，走原差异审查，不借整理改行为。
- 三批各自的完成条件均满足、真实依赖和旧入口已收口才算整体完成。计划校验不等于实施或真机通过；未执行产品门保持 `NOT_RUN`。
