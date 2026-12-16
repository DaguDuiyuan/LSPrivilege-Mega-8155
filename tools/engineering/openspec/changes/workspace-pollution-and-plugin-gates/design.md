## Context and scope

基线为 `34b46b93c95a14540f80f225e27dfab64e969903` 加 `gl-sgd` 尚未提交的 HOCON implementation diff。Git inventory 当前有 841 个未跟踪工作树路径符合“空格＋数字”复制副本形态；包括 ignored build 输出的全仓扫描当前为 2890 个工作树匹配路径，另有 `.git/refs/remotes/origin/dev 2` 与 `main 2`。它们已经实际阻断 shared compile、native inventory、OpenSpec strict validation 和 `git log --all`。现有 `cleanBuildPollution` 只扫描根 `build/`，只删除存在无数字 sibling 的普通文件，不处理源树、目录或 Git refs，无法作为本轮恢复入口。执行时数量可能继续变化，因此验收以任务当次 inventory 与执行后归零为准，不以 2890 作为固定门槛。

`docs/development/engineering-standards.md` 仍把 `nativeBuildAndroid` 写成现行门；Git 历史证明该任务在 `159bc583` 随 v1 Diagnose 明确删除。当前两个 v2 bundled package 各自由 package Gradle plugin 注册 `verifyAndroidArm64GlPluginPackage`，其依赖的 `PackageGlPluginTask` 已负责 archive 条目闭包、manifest schema、payload hash 和最终 archive 自验证。用户于 2026-12-15 明确授权删除数字副本、尝试移除 asset provenance，并批准这两个 verification task 取代旧入口。

本批是构建/治理修复，不改变插件产品合同或攻击路径。HOCON implementation 仍由 `gl-sgd` 持有；本批只解除其环境和门禁入口阻断。

## Decisions

### 1. 唯一清理任务与匹配语法

仓库在本批设计前已经由 `ac1aa80f` 提交 `tools/engineering/cleanup_space_number_files.py` 及其单测；它才是用户所称的现有“清理脚本”。因此保留并收紧该脚本作为唯一工作树级入口，删除旧 `cleanBuildPollution` Gradle task，不再新增 `cleanWorkspacePollution` 或兼容 alias。匹配针对每个路径段的 basename，语法为：

```text
^.+ [0-9]+(?:\..+)?$
```

因此 `README 2.md`、`DIFF_FILE 2`、`archive 2.tar.gz`、`directory 3` 均匹配；`report 2026 final.md`、`file2.md`、普通含空格名称不匹配。用户裁定该形态不得成为正常仓库文件名，所以不再要求同目录存在无数字 sibling，也不保留旧的 `x 2.dex` 例外。

任务只扫描仓库工作树根，包含 tracked/untracked/ignored build 输出，但跳过整个 `.git` 和任意 `node_modules` 子树。Git metadata 不属于通用工作树清理 owner。

旧 Gradle task 对显式 `的冲突副本`、`conflicted copy`、`conflict` 标记的额外解释随 task 一并退役；脚本只执行用户裁定的空格数字后缀规则，不把普通业务文字扩成第二套删除语义。

扫描不跟随符号链接。匹配符号链接时只删除链接本身；遇到匹配真实目录时记录路径、跳过其整棵子树并使整次脚本失败，绝不递归删除目录后代。脚本先完成 inventory；任一匹配目录或扫描失败时不删除任何候选。删除阶段任一失败都以非零退出，并输出 `scanned/matched/deleted/blocked_directories/failures/mode`；只有 blocked_directories=0、failures=0 且 delete 模式下 deleted=matched 才成功。

### 2. Agent 纪律只写触发、禁止与唯一入口

`AGENTS.md` §6 增加一条强制纪律：正常仓库文件/目录禁止该命名形态；遇到工作树干扰运行 `python3 tools/engineering/cleanup_space_number_files.py`；不得通过 ignore、source exclusion、兼容读取或复制到另一工作树掩盖。Git metadata 同类污染须停下并作定点 repair，不交给通用脚本。匹配细节只在本 design/spec 和脚本实现维护，AGENTS 不复制实现算法。

### 3. provenance 不再作为构建恢复前提

本轮已按用户授权对 `androidApp/src/main/assets` 下十个 WebView 文件和两级目录执行：

```text
xattr -dr com.apple.provenance androidApp/src/main/assets
```

在当前 macOS 27.3 上，该命令以及单文件 `xattr -d`、`xattr -c` 均以 0 退出，但随后 `xattr -lr` 仍报告同一 `com.apple.provenance`；因此不得把命令退出码记成属性已移除。后续实测 `mergeDebugAssets`、Android unit test asset merge 和 `nativeTestHost` 均在属性仍存在时完成，证明该属性不是当前门禁阻断。设计据此撤销“必须移除才可恢复构建”的错误前提：不加入构建绕行，不复制或改写 source asset，不使用提权命令，也不把 provenance 缺失列为验收条件。

### 4. 正式 package gate 直接调用真实 v2 tasks

工程规范 §8.1 将失效的 `nativeBuildAndroid` 行替换为：

```text
./gradlew :bundled-plugins:diagnose:verifyAndroidArm64GlPluginPackage \
  :bundled-plugins:diagnose-plan-provider:verifyAndroidArm64GlPluginPackage \
  --console=plain
```

不新增 root aggregate，因为 alias 会重新引入已退役入口且隐藏真实 producer。门禁结论限定为两个 package 的构建和 archive 自验证；Android App 单测、RunHost、AVD/真机和攻击成功继续使用各自现有门。

### 5. package gate 必须兼容仓库现行 configuration cache

正式命令首次运行时实际在 configuration-cache store 阶段失败。报告显示两个 `KspAATask.kspConfig` 各有三条 extension-backed Provider 路径把 `PluginArtifactBinding`、`PluginTargetSpec` 或 `LSPrivilegePluginPackageExtension` 连同 Gradle `Project` 捕获进序列化对象图；package task 本身虽为 `UP-TO-DATE`，整道门仍以失败退出，不能记为通过。

package Gradle plugin 改为仍在 project 配置完成后读取 source manifest 和可选 `operationModuleId`，但在写入 `KspExtension.arg` 前把 `groupId`、`pluginId`、`moduleId` 全部解析成普通 `String`。KSP task 不再持有 extension-backed Provider；manifest 读取时机、单 module 推导、多 module 必须显式选择、processor classpath 和 package 内容不变。

TestKit 使用真实 KSP fixture 打开 configuration cache，连续两次运行 package verification：第一次必须成功并 store，第二次必须成功并 reuse；同时核对 KSP 与 package task 结果。该修复只闭合正式门自身，不把整个仓库所有任务的 configuration-cache 兼容性纳入本批。

### 6. 当前污染删除范围

首次运行新任务删除当次枚举到的全部工作树数字副本。四个本批 HOCON 新文件不匹配并必须保留。最初发现的两个数字 Git refs 的目标提交先分别证明仍可从有效 `dev`／`origin/main` 历史到达；完整 Git metadata inventory 随后还发现四个数字 index 副本、三个数字 reflog 副本和一个 commit-graph-chain 副本。确认没有活动 Git writer、每个非数字权威文件均存在后，只定点删除这十个异常 metadata 文件。清理后分别对完整工作树、Git untracked inventory 与 Git metadata 核验数字副本为零，不用 `git clean`、`reset`、`restore` 或 stash。未来 Git metadata 同类污染沿相同 fail-closed 定点 repair 处理，不扩大通用任务。

### 7. 明确保留

- 不恢复 v1 `nativeBuildAndroid`、旧 Diagnose package 或旧 package verifier。
- 不改变 `plugin.conf` schema、runtime 或 archive 语义。
- 不清理未匹配数字后缀的用户文件，不递归删除匹配目录，不遍历第三方 `node_modules` 或任何 Git metadata。
- 不新增 ignore、临时副本、验证包、rollback 脚本或第二个清理入口。
- 不把 package 构建证据外推为设备、攻击或产品成功。

## Verification and authorization

设计门：OpenSpec strict、作者自检、新 L 非作者 design-critic；用户对删除、provenance 尝试和两项 v2 gate 的批准记录在对应 Beads notes。

实施后按单一 build writer 串行验证：

1. 在单一 writer 下运行 `python3 tools/engineering/cleanup_space_number_files.py`，核当次输出 `deleted=matched`、`blocked_directories=0`、`failures=0`；随后确认完整工作树与 Git untracked inventory 匹配数均为零，并确认四个 HOCON 新文件仍在。
2. 只读证明两个异常 ref 的目标提交仍从有效分支历史可达，并对其它异常 metadata 确认非数字权威文件存在；确认无活动 Git writer 后定点删除十个异常文件，再确认 Git metadata 匹配数为零；通用任务不得触及 `.git`。
3. 记录 provenance 删除命令的实际结果；若命令以 0 退出但属性仍存在，不把它记为移除成功，也不以提权、source asset 改写或构建绕行替代。以 Android asset merge 的实际门禁结果判断它是否仍是阻断。
4. 运行 `python3 -m unittest tools.tests.test_cleanup_space_number_files`，覆盖源码、ignored build、多扩展名、匹配目录 preflight fail-closed、符号链接、protected roots、Git metadata 跳过和删除失败；确认 Gradle 不再注册旧/新清理 task。
5. 运行 OpenSpec strict：本 change、`plugin-sdk-exact-design`。
6. 运行 `:package-gradle-plugin:test`，其中 configuration-cache fixture 连续两次通过且第二次确认 reuse；再按现行命令直接运行两个正式 v2 package verification tasks，不附加 `--no-configuration-cache`。
7. 运行 `:shared:jvmTest`、`:androidApp:testDebugUnitTest` 与 `nativeTestHost`；按结构化结果计数，不用定点测试冒充全量。组合诊断命令若因无关 configuration-cache 问题失败，不用已完成 task 冒充整命令 PASS，须回到各正式门分别验证。
8. 运行 `git diff --check` 和现行架构/文档适用检查；作者自检后由非作者做实际代码/测试差异审查。
9. 适用门全绿才分别提交设计和实施；push 仍需明确指令。

清理任务成功只证明命名污染被删除；当前 provenance 仍存在而 asset merge 通过，只证明它不是本机当前门禁阻断，不外推到其它 OS/JDK 组合；各产品门的行为边界仍按现行工程规范。
