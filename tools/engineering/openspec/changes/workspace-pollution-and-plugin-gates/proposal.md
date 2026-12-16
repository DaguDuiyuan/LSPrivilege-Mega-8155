## Why

当前 Git inventory 有 841 个文件名含“空格＋数字”后缀的未跟踪同步副本，并有两个同类 Git remote ref；连同 ignored build 输出，全仓扫描当前共有 2890 个工作树匹配路径。它们已分别阻断 shared 测试、native inventory、OpenSpec strict validation 与 `git log --all`。现有 `cleanBuildPollution` 只扫描 `build/`、要求同目录存在原文件且不处理目录，不能恢复真实开发入口。用户于 2026-12-15 明确裁定该命名形态是垃圾文件名、正常文件不得采用，发生干扰时使用清理脚本批量删除。

同一轮验证还确认，工程规范继续引用已在 `159bc583` 随 v1 Diagnose 删除的 `nativeBuildAndroid`。用户已明确选择两个当前 v2 package verification task 作为正式替代，不恢复 v1 aggregate。

## What Changes

- 将已有 `tools/engineering/cleanup_space_number_files.py` 收紧为唯一工作树清理入口：删除匹配“名称主体＋空格＋十进制数字＋可选扩展名”的普通文件或符号链接本身，不跟随符号链接，不进入 `.git` 或 package-manager dependency tree；遇到匹配目录或删除失败立即 fail-closed。
- 在 `AGENTS.md` 写入强制规则：正常文件和目录不得使用该命名形态；发现后使用唯一清理任务批量删除，不手工制造忽略、兼容或门禁排除。
- 更新清理脚本的现有测试与直接文档引用；删除 `cleanBuildPollution`，不新增 Gradle alias 或第二入口。
- 按授权尝试从十个 Android WebView assets 及其两级目录移除 `com.apple.provenance`；若当前 OS 以成功退出但仍保留该属性，则如实记录并以真实 asset merge 门判断是否阻断，不新增提权、source 改写或构建绕行。
- 将普通 Android plugin package 构建门改为同时运行 Diagnose 与 Diagnose Plan Provider 的 `verifyAndroidArm64GlPluginPackage`；不恢复 `nativeBuildAndroid`。
- 修复 package Gradle plugin 向 KSP 参数传入 extension-backed Provider 导致的 configuration-cache `Project` 序列化失败，使正式 package gate 在仓库默认配置下可重复运行；不改变 manifest 或 package 内容合同。
- 删除运行时枚举到的全部工作树垃圾副本；同类 Git metadata 在确认无 Git writer、ref 旧目标仍可达且其它非数字权威文件存在后作一次性定点 repair，不纳入常驻工作树清理任务。随后重新执行被它们阻断的适用门禁；删除数按执行时实际 inventory 报告，不预写固定值。

不在本批实现新的插件能力，不改变 `plugin.conf` 合同，不修改产品运行时、攻击路径或真机判据，也不把 package verification 外推为进程加载或攻击成功。

## Capabilities

- `workspace-numeric-copy-cleanup`：仓库拥有一个 fail-closed 的数字冲突副本清理入口和禁止生产该命名形态的 Agent 纪律。
- `plugin-package-verification-gate`：普通 Android plugin package 门由两个当前 v2 bundled package 的真实 verification task 共同组成。

## Impact

- 构建与测试：`build.gradle.kts` 删除旧清理 task；`tools/engineering/cleanup_space_number_files.py` 及其现有单测收紧边界；package Gradle plugin 的 KSP 参数接线与 TestKit coverage。
- 治理与现行命令：`AGENTS.md`、`docs/development/engineering-standards.md`，以及直接描述旧清理入口的活跃 OpenSpec 正文。
- 本机文件元数据：尝试移除 `androidApp/src/main/assets/**` 的 `com.apple.provenance` 并记录当前 OS 的真实结果；Git 内容不变，属性不作为 source 或构建合同。
- 执行状态、批准与实际证据由本 change 对应 Beads 任务维护；`gl-sgd` 继续持有 HOCON 实现批状态。
