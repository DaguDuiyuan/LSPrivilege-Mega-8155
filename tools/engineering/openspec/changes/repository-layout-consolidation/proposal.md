# 仓库目录归位

## Why

现在根目录的 `plugin/` 把插件作者直接使用的工具与 App 消费的包模型、加载器、验收夹具和内置插件混在一起；App 的日志实现又与 App 在根目录平级。开发者搜索当前架构时，还可能先命中已归档的“唯一权威”图。要解决的是找错位置和物理路径耦合，不是重做产品架构。

## What Changes

在 [同一设计](design.md#layout-target) 内把 `plugin/` 限定为插件作者入口；将 `app/` 改为纯产品分组，参照 JetBrains KotlinConf 的实际模块布局，将 APK 入口放在 `app/androidApp/`；模型、宿主和日志库直接与其并列，各有自己的源码集，不再为宿主库外套一层目录。另保留原定的日志模块与文档导航整理。保留公开类型、构建入口和原验证边界；不重新实现插件或日志，不重排全库，不把本计划当作实施授权。

## Capabilities

无产品行为或公共合同增量，使用 `skip_specs: true`。拟取代[内置插件原设计](../builtin-diagnose-plugin/design.md)中“模块统一位于 plugin/ 子树”的物理布局约定；获准前原约定仍有效。其打包、隔离、源码归属与原门禁均保留。本变更不取代[日志运行时](../logging-runtime/design.md)、[插件 SDK](../plugin-sdk-v2-exact-design/design.md)及[Host](../host-v2-integration-exact-design/design.md)的原有设计和批准。

## Impact

Beads 母任务 `gl-877`。目录使用者、映射、批次依赖、退役条件和验收见 [design.md](design.md)；各批证据归对应 Beads 子任务，不另建 Markdown 进度表。
