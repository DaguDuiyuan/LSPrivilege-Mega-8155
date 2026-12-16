## Context and scope

基线为 `34b46b93c95a14540f80f225e27dfab64e969903` 加 `gl-sgd` 尚未提交的 HOCON implementation diff。Git inventory 当前有 841 个未跟踪工作树路径符合“空格＋数字”复制副本形态；包括 ignored build 输出的全仓扫描当前为 2890 个工作树匹配路径，另有 `.git/refs/remotes/origin/dev 2` 与 `main 2`。它们已经实际阻断 shared compile、native inventory、OpenSpec strict validation 和 `git log --all`。现有 `cleanBuildPollution` 只扫描根 `build/`，只删除存在无数字 sibling 的普通文件，不处理源树、目录或 Git refs，无法作为本轮恢复入口。执行时数量可能继续变化，因此验收以任务当次 inventory 与执行后归零为准，不以 2890 作为固定门槛。

`docs/development/engineering-standards.md` 仍把 `nativeBuildAndroid` 写成现行门；Git 历史证明该任务在 `159bc583` 随 v1 Diagnose 明确删除。当前两个 v2 bundled package 各自由 package Gradle plugin 注册 `verifyAndroidArm64GlPluginPackage`，其依赖的 `PackageGlPluginTask` 已负责 archive 条目闭包、manifest schema、payload hash 和最终 archive 自验证。用户于 2026-12-15 明确授权删除数字副本、移除 asset provenance，并批准这两个 verification task 取代旧入口。

本批是构建/治理修复，不改变插件产品合同或攻击路径。HOCON implementation 仍由 `gl-sgd` 持有；本批只解除其环境和门禁入口阻断。

## Decisions

### 1. 唯一清理任务与匹配语法

将 `cleanBuildPollution` 原位替换为工作树级 `cleanWorkspacePollution`，不保留 alias。匹配针对每个路径段的 basename，语法为：

```text
^.+ [0-9]+(?:\..+)?$
```

因此 `README 2.md`、`DIFF_FILE 2`、`archive 2.tar.gz`、`directory 3` 均匹配；`report 2026 final.md`、`file2.md`、普通含空格名称不匹配。用户裁定该形态不得成为正常仓库文件名，所以不再要求同目录存在无数字 sibling，也不保留旧的 `x 2.dex` 例外。

任务只扫描仓库工作树根，包含 tracked/untracked/ignored build 输出，但跳过整个 `.git` 和任意 `node_modules` 子树。Git metadata 不属于通用工作树清理 owner。

原任务对显式 `的冲突副本`、`conflicted copy`、`conflict` 标记的删除能力只在根 `build/` 内保留；它不扩大到源码树，避免删除合法业务文字。

扫描不跟随符号链接。匹配符号链接时只删除链接本身；遇到匹配真实目录时记录路径、跳过其整棵子树并使任务失败，绝不递归删除目录后代。普通文件与 symlink 候选先做 lexical root containment 核验再删除。任一匹配目录或删除失败都抛出 `GradleException`，输出 `POLLUTION matched/deleted/blockedDirectories/failed/scanned` 与有限样本；只有 blockedDirectories=0 且 failed=0 才成功。

### 2. Agent 纪律只写触发、禁止与唯一入口

`AGENTS.md` §6 增加一条强制纪律：正常仓库文件/目录禁止该命名形态；遇到工作树干扰运行 `./gradlew cleanWorkspacePollution --no-configuration-cache --console=plain`；不得通过 ignore、source exclusion、兼容读取或复制到另一工作树掩盖。Git metadata 同类污染须停下并作定点 repair，不交给通用脚本。匹配细节只在本 design/spec 和任务实现维护，AGENTS 不复制实现算法。

### 3. provenance 是一次性环境修复

本轮对 `androidApp/src/main/assets` 下十个 WebView 文件和两级目录执行：

```text
xattr -dr com.apple.provenance androidApp/src/main/assets
```

该动作只移除已确认导致 JDK BSD clonefile `EPERM` 的扩展属性，不改变文件 bytes，不加入构建脚本，不把其它 xattr 或仓库路径纳入清理。

### 4. 正式 package gate 直接调用真实 v2 tasks

工程规范 §8.1 将失效的 `nativeBuildAndroid` 行替换为：

```text
./gradlew :bundled-plugins:diagnose:verifyAndroidArm64GlPluginPackage \
  :bundled-plugins:diagnose-plan-provider:verifyAndroidArm64GlPluginPackage \
  --console=plain
```

不新增 root aggregate，因为 alias 会重新引入已退役入口且隐藏真实 producer。门禁结论限定为两个 package 的构建和 archive 自验证；Android App 单测、RunHost、AVD/真机和攻击成功继续使用各自现有门。

### 5. 当前污染删除范围

首次运行新任务删除当次枚举到的全部工作树数字副本。四个本批 HOCON 新文件不匹配并必须保留。当前两个数字 Git refs 的目标提交先分别证明仍可从有效 `dev`／`origin/main` 历史到达；确认没有活动 Git writer 后，仅定点删除 `.git/refs/remotes/origin/dev 2` 与 `main 2`。清理后分别对完整工作树、Git untracked inventory 与 Git metadata 核验数字副本为零，不用 `git clean`、`reset`、`restore` 或 stash。未来 Git metadata 同类污染沿相同 fail-closed 定点 repair 处理，不扩大通用任务。

### 6. 明确保留

- 不恢复 v1 `nativeBuildAndroid`、旧 Diagnose package 或旧 package verifier。
- 不改变 `plugin.conf` schema、runtime 或 archive 语义。
- 不清理未匹配数字后缀的用户文件，不递归删除匹配目录，不遍历第三方 `node_modules` 或任何 Git metadata。
- 不新增 ignore、临时副本、验证包、rollback 脚本或第二个清理入口。
- 不把 package 构建证据外推为设备、攻击或产品成功。

## Verification and authorization

设计门：OpenSpec strict、作者自检、新 L 非作者 design-critic；用户对删除、provenance 和两项 v2 gate 的批准记录在对应 Beads notes。

实施后按单一 build writer 串行验证：

1. 在单一 build writer 下运行 `cleanWorkspacePollution`，核当次输出 `deleted=matched`、`blockedDirectories=0`、`failed=0`；随后确认完整工作树与 Git untracked inventory 匹配数均为零，并确认四个 HOCON 新文件仍在。
2. 只读证明两个异常 ref 的目标提交仍从有效分支历史可达，确认无活动 Git writer后定点删除这两个 ref，再确认 Git metadata 匹配数为零；通用任务不得触及 `.git`。
3. 确认 `xattr -lr androidApp/src/main/assets` 不再报告 `com.apple.provenance`。
4. 运行清理任务现有单测，覆盖源码、ignored build、多扩展名、匹配目录 fail-closed、符号链接、protected roots 和删除失败。
5. 运行 OpenSpec strict：本 change、`plugin-sdk-exact-design`。
6. 运行 `:package-gradle-plugin:test`、两个正式 v2 package verification tasks、`:shared:jvmTest`、`:androidApp:testDebugUnitTest` 与 `nativeTestHost`；按结构化结果计数，不用定点测试冒充全量。
7. 运行 `git diff --check` 和现行架构/文档适用检查；作者自检后由非作者做实际代码/测试差异审查。
8. 适用门全绿才分别提交设计和实施；push 仍需明确指令。

清理任务成功只证明命名污染被删除；provenance 缺失只证明文件元数据阻断解除；各产品门的行为边界仍按现行工程规范。
