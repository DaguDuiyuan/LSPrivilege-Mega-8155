# LSPrivilege

> English: [README.md](README.md)

## 文档

- [开发环境](docs/development/development-environment.md) —— 按任务安装依赖、定位固定版本与官方安装入口，区分环境缺失和工作树接线问题。

- [Kernel Profile 适配指南](docs/profile/README_ZH.md) —— 如何支持一款新内核。LSPrivilege 按精确 `uname -r` 匹配，未匹配的内核直接拒绝运行并在 App 顶部显示状态。应用私有资产位于 `androidApp/src/main/assets/`；内核 profile 已从当前树移除。
- [支持设备列表](docs/profile/SUPPORTED_DEVICES_ZH.md) —— 内置内核清单。
- [公共执行默认值](docs/profile/defaults_ZH.md) —— 每个 `execution` 字段的默认值与取舍。
- [Profile 结构文档](docs/profile/PROFILE_SCHEMA_ZH.md) —— profile 的完整结构、字段语义与数据流。
- [新增组件指南](docs/development/adding-a-component.md) —— 为 native 添加新 backend / terminal / route 的开发者指南。

## 开发导航

- [当前状态 UML](docs/development/full-process-uml.md#global-current-view) —— 本工作树已存在结构与行为的唯一权威视图。
- [活跃计划目标 UML](docs/development/active-plan-target-uml.md#global-active-plan-target-view) —— 汇总当前活跃计划的最终目标，不代表已经实现的状态。
- [开发环境与规划工具](docs/development/development-environment.md#planning-tools) —— 环境设置及日常 Beads / OpenSpec 命令；[规划工具职责分工](docs/development/documentation-standards.md#planning-tool-authority)说明计划与执行证据分别由哪里维护。
- 工程脚本与 skills 位于 [`tools/engineering/`](tools/engineering/)；按任务选择入口见规划工具指南。

新增设备的完整流程、内核版本模板跳转和公共参数理由见[Kernel Profile 适配指南](docs/profile/README_ZH.md)。

## 仓库模块

- `androidApp/` 放 Android 应用入口、manifest、launcher 资源、AIDL 与 Android RunHost transport endpoint。
- `shared/` 按 Kotlin source set 承载 KMP runtime、Android UI 与应用组装、plugin Host runtime 和 Log4j runtime；Kotlin 包名仍为 `org.lsposed.lsprivilege`。
- `plugin-devel/` 放 plugin API、KSP 工具、共享 UI API 与 package Gradle plugin build。
- `bundled-plugins/` 放 APK 内置 production plugin。
- `tools/tests/` 放共享测试 fixture 与 host 支撑代码。

明确标记为**需要 Shizuku**的固件通过 shell UserService 执行。先使用 ADB 启动 Shizuku，再点击顶部支持状态区域授权；其余固件沿用应用内执行路径。

## Android 应用架构

当前架构权威由公共运行设计（[gl-4tt 设计](tools/engineering/openspec/changes/runtime-foundations/design.md#record-gl-4tt)）和当前 Diagnose/Host 设计（[内置 Diagnose 设计](tools/engineering/openspec/changes/builtin-diagnose-plugin/design.md)）共同确定；当前状态的唯一全局图位于 [full-process-uml.md](docs/development/full-process-uml.md)。

Kotlin 应用采用中性 Clean Architecture 边界。domain 模型不包含 Android、Compose、具体 backend 或持久化类型；Android 存储与平台副作用位于 data adapter；应用组装统一由 AppContainer 持有；Screen 与 ViewModel 只消费不可变状态和 action contract。

`PluginManager` 通过统一 package 路径安装 bundled archives 并维护 runtime membership。`PluginSelectionStore` 持有全局启用状态；`PluginActivationStore` 按 execution domain 持有安装集合和 exact Attack/Operation/Extension 引用。RunPage 按 exact ref 打开 Attack，持久化用户明确选择，并且只允许 `Ready` 状态运行。当前 APK 携带两个独立归档：Diagnose core 与 plan Provider。

Android App execution 显式注入 `AppUidPluginRunLauncher`。`PreparedPluginRun` 分离物理 descriptor/只读输入和 Operation invocation；物理准备通过 `IRunHost.prepareExecution` 进入 `:flowhost`，插件 Operation 与日志共用一个 composite KRPC transport。停止请求是协作式 KRPC Cancel，Host 在插件终态后继续完成关闭与 worker teardown。JVM fixture 显式注入 local launcher。Shizuku execution、Android Provider runtime、外部导入 UI 与 Android 设备/AVD execution 均为 `NOT_RUN`；build 和 host tests 不构成设备行为证据。

Payload 与 Finish 是两份独立的 version-3 document。公共 renderer 只发布一份 root script；具体 backend 只负责到达自己的 root execution point、派发该 exact artifact，并回报 backend-private cleanup facts。R4 已删除 caller-zero 的旧 SessionPhase。自动日志导出仍是产品能力：Host 各组件使用具名 Log4j2 Logger，进入 App 配置的唯一 Context，并独立投影到 UI、应用私有文件、run 私有文件、可选 MediaStore 和 Android Logcat。run 私有文件与 MediaStore 消费同一组按 run 过滤的事件并采用相同编码规则，I/O 与故障彼此独立；手动分享和诊断只复制 run 私有文件已完成的稳定前缀。诊断报告、手动分享与自动导出都是日志输出，不决定 run 结果。

当前未启用 production-root backend。Diagnose 与独立 plan Provider 是两个 bundled packages；APK packaging 和 host tests 不证明 Android runtime 成功。Android `CODE` 以 D8 生成的 dex code root 打包。Android 设备/AVD、Shizuku、Desktop Container 与真实攻击 backend execution 仍为 `NOT_RUN` 或后续工作。2026-12-02 经用户明确要求，旧 App native backend、profile migration assets 与 Rust extractor 已删除；当前并未实现真实攻击 backend。删除前基线 commit：`23247e414d3b811ea9668ff366396a235a5f43d4`。

## 快速开始

当前构建没有可选择的 production-root backend。Diagnose package assembly 与 host-side behavior 有构建和测试证据；Android App UID、Shizuku 与设备运行仍为 `NOT_RUN`。诊断完成仍不代表 root、Payload 或 Finish 成功。

真实 product-root backend 只有在自己的 carrier 计划获批并通过目标设备门后才可 selectable。Diagnose 的 build 与 host 结果只证明诊断机制；source presence 或 AVD diagnostic PASS 都不是 CVE、root primitive 或 supported-device 证据。

## 命令行调试

旧 core CLI 及其 load-prebuilt-profile、攻击选择和 JNI bridge 参数已经退出 current entry point。production execution 从 Android 应用进入；RunPage 使用持久化 exact Attack/domain activation，不再通过旧 backend catalog 选择，也不允许用临时命令行参数旁路。

保留的 native executable tree 只是冻结的 carrier candidate，不是受支持的 public CLI。应用内 transport 诊断统一使用 Diagnose。未来桌面 extractor 可以拥有自己的 CLI，但它与 backend execution 和 root 产品成功相互独立。

## Profile 工具状态

2026-12-02 经用户明确要求，App 中旧 native backend、profile converter/assets 与 Rust 镜像/OTA 提取器已删除。当前没有实现替代的 profile 编写或提取流程；插件替代尚未完成。删除前基线 commit 为 `23247e414d3b811ea9668ff366396a235a5f43d4`。

## 插件

当前插件封装是普通、方便用户检查的 `.glplugin.zip`。typed manifest 用 SHA-256 列出每个 regular payload file；Host 在安装与 workspace materialization 时逐文件校验。Package identity 使用 `groupId/pluginId/versionCode/target` 坐标，每次运行持有精确的 installation references。ZIP CRC 只检查容器意外损坏。

APK 携带两个独立归档：Diagnose core 与 plan Provider。paths-only index 只保存归档路径，Android `CODE` 由 D8 转成 dex code roots。此为 APK packaging/build 事实，不代表已在 AVD 或设备运行。外部插件导入/更新、Custom/raw-memory component 与其他 ABI 仍属后续工作。

## 来源与许可证

基于以下项目改写，继承 Apache License 2.0（见 [LICENSE](LICENSE)）：

- [NebuSec/CyberMeowfia](https://github.com/NebuSec/CyberMeowfia)
- [JoinChang 提供的 OnePlus 适配](https://github.com/JoinChang)
- [x-spy/CVE-2026-43499-popsicle](https://github.com/x-spy/CVE-2026-43499-popsicle)

### CVE-2026-43284 参考来源

43284 backend 是独立重写，编写时参考了下列上游项目（**仅参阅、未 vendored**）。其中多个项目
**未提供 LICENSE**，因此本仓库不再分发其源码；如需复用上游代码须先取得其授权：

- [ankitrawatgit/DirtyFrag-Android-Root-Jailbreak](https://github.com/ankitrawatgit/DirtyFrag-Android-Root-Jailbreak)（`de2ab7b`）—— IpSec + crash_dump + libc++ sentry + LKM/UMH 链
- [lsposed/lspromise](https://github.com/lsposed/lspromise)（`0258165`）—— 页缓存 splice 原语
- [diabl0w/DFRoot](https://github.com/diabl0w/DFRoot)（`3050d5b`）—— LKM/UMH（soft_reboot）
- [polygraphene/DFReroot](https://github.com/polygraphene/DFReroot)（`9edc769`）—— 最小 SELinux LKM
- [combeng6th/DirtyInit](https://github.com/combeng6th/DirtyInit)（`3409c35`）—— 无特权 XFRM/IpSec 思路

### 第三方来源与署名

- [ludocode/mpack](https://github.com/ludocode/mpack) —— MessagePack 读/写库，MIT，上游版本 commit `c9d1820`。MPack 曾 vendored 于 `core/lib/mpack/`，并在 commit `2933b838` 从当前树删除；它不是当前源码或构建依赖。历史 `LICENSE` 与署名可从 Git 历史追溯（引入提交 `16709005`）。
