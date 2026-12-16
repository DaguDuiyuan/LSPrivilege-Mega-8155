## ADDED Requirements

### Requirement: Android plugin package 门验证全部当前 bundled package

普通 Android plugin package 构建门 MUST 同时执行 Diagnose 与 Diagnose Plan Provider 当前 `androidArm64` target 的 package verification task。任一 package 生成或自验证失败时，整道门 SHALL 失败。

#### Scenario: 两个当前 v2 package 均通过

- **WHEN** 依次请求 `:bundled-plugins:diagnose:verifyAndroidArm64GlPluginPackage` 与 `:bundled-plugins:diagnose-plan-provider:verifyAndroidArm64GlPluginPackage`
- **THEN** 两个 package task 都实际完成并自验证各自 `.glplugin.zip`，整道门才通过

#### Scenario: 任一 package 失败

- **WHEN** Diagnose 或 Diagnose Plan Provider 的 package task 失败
- **THEN** Gradle 命令以失败退出，不用另一包成功或历史 `nativeBuildAndroid` 结果代替

#### Scenario: 仓库默认 configuration cache 下重复运行

- **WHEN** 在仓库默认启用 configuration cache 的条件下连续两次运行正式 package gate
- **THEN** 第一次成功生成并存储 task graph，第二次成功复用缓存，KSP 参数对象图不捕获 Gradle `Project`

### Requirement: 退役 v1 aggregate 不恢复

工程 MUST NOT 恢复已随 v1 Diagnose 删除的 `nativeBuildAndroid` 任务或兼容 alias。package verification 只证明当前静态 package producer 和 archive 自验证，不证明 RunHost 加载、进程行为、设备执行或攻击成功。

#### Scenario: 调用正式门禁

- **WHEN** 开发者按现行工程规范验证 Android plugin package
- **THEN** 规范直接列出两个当前 v2 verification task，不要求或暗示已退役的 aggregate
