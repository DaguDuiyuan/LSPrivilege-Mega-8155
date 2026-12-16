## ADDED Requirements

### Requirement: 数字冲突副本只有一个清理入口

仓库 MUST 将任一路径段中“非空名称主体＋一个空格＋一位或多位十进制数字＋可选扩展名”的名称视为同步/复制污染，不得将该形态用于正常仓库文件或目录。仓库 SHALL 提供一个 fail-closed 的工作树批量清理入口；它只删除匹配普通文件或符号链接本身，不跟随符号链接，不通过 ignore、source exclusion 或兼容读取掩盖污染。

#### Scenario: 全仓数字副本被批量删除

- **WHEN** 工作树或 ignored build 输出中存在 `spec 2.md`、`classes 3.jar` 或匹配名称的符号链接
- **THEN** 运行唯一清理入口删除这些路径，并保留不匹配的原文件

#### Scenario: 多段扩展名仍属于数字副本

- **WHEN** 文件名为 `archive 2.tar.gz`
- **THEN** 清理入口将其视为匹配项，而不是因多段扩展名漏过

#### Scenario: 符号链接不扩大删除范围

- **WHEN** 一个匹配名称的符号链接指向清理边界外的路径
- **THEN** 清理入口只删除链接本身，不访问或删除其目标

#### Scenario: 匹配目录阻断而不递归删除

- **WHEN** 工作树中出现名称为 `directory 4` 的真实目录
- **THEN** 清理入口报告该目录并以失败退出，不进入或删除目录及其后代

#### Scenario: 删除失败阻断清理任务

- **WHEN** 任一已匹配路径无法删除
- **THEN** 清理入口以失败退出并报告该路径，不把部分清理宣称为成功

### Requirement: 第三方依赖和 Git metadata 不由清理入口解释

清理入口 MUST 跳过 `node_modules` dependency tree 和整个 `.git`；这些 owner 不受工作树清理任务管理。Git metadata 出现同类非法名称时 MUST fail-closed 并由无活动 Git writer 下的一次性定点 repair 处理，不得由通用工作树清理任务直接删除。

#### Scenario: 受保护目录不被遍历

- **WHEN** `node_modules` 或任意 Git metadata 目录内部存在一个碰巧匹配的名称
- **THEN** 清理入口不遍历或删除该路径
