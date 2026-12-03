# 仓库目录归位

## Why

APK 打包、共享产品逻辑和插件作者工具是三种不同的用途。现有目录把 SDK、宿主、内部测试与内置插件混在一起，也让产品日志实现与产品平级；开发导航还会先命中退役资料。

## What Changes

按[完整目标树与迁移判据](design.md#layout-target)整理：根级 `:androidApp` 唯一出产品 APK，依赖真正的 KMP 库 `:shared`；`plugin-devel/` 替代 `plugin/` 作为插件作者入口。随附插件独立产包、内部夹具限定测试；共享模块接收模型、适用的宿主实现和日志，保留现有平台与批准边界。继续原有文档导航整理。此项是设计变更，不是源码移动或发布。

## Capabilities

无用户行为或公共 API 增量，使用 `skip_specs: true`。实施时取代[内置插件原设计](../builtin-diagnose-plugin/design.md)的旧物理分组，保留其打包隔离、所有权与验收；不替代[日志](../logging-runtime/design.md)、[插件 SDK](../plugin-sdk-v2-exact-design/design.md)及[宿主](../host-v2-integration-exact-design/design.md)的业务批准或设备门禁。

## Impact

Beads 母任务 `gl-877`；现有三个子任务沿用，各批设计与验收见 [design.md](design.md)，状态和证据回到原任务，不新增计划。
