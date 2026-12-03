# 仓库目录归位

## Why

插件作者、Host 维护者和测试作者现在从同一层九个目录猜入口；App 的日志实现又与 App 在根目录平级。开发者搜索当前架构时，还可能先命中已归档的“唯一权威”图。要解决的是找错位置和物理路径耦合，不是重做产品架构。

## What Changes

在 [同一设计](design.md#layout-target) 内整理插件物理布局、App 所有的日志模块，以及现行/历史文档导航。保留公开类型、构建入口和原验证边界；不重新实现插件或日志，不重排全库，不把本计划当作实施授权。

## Capabilities

无产品行为或公共合同增量，使用 `skip_specs: true`。本变更不取代[日志运行时](../logging-runtime/design.md)、[插件 SDK](../plugin-sdk-v2-exact-design/design.md)及[Host](../host-v2-integration-exact-design/design.md)的原有设计和批准。

## Impact

Beads 母任务 `gl-877`。目录使用者、映射、批次依赖、退役条件和验收见 [design.md](design.md)；各批证据归对应 Beads 子任务，不另建 Markdown 进度表。
