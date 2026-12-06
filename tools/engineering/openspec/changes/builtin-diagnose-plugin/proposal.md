## Deprecated current authority

2026-12-06 用户裁定：BXP3-B1 的 diagnostic-v1 APK/Host JNA 隔离设计与门禁是待删除遗留，不是 v2 兼容目标。其要求 APK DEX/runtimeClasspath/`lib/` 不含 JNA 的验收已退役；不得用它约束 SDK Maven 传递 JNA、Android Host `jnidispatch` packaging 或 trusted plugin 的 JNA/JNI/FFI 使用。本文后续内容只保留原 v1 设计和运行记录；后续架构以 `plugin-architecture`、`plugin-sdk-v2-exact-design` 与 `host-v2-integration-exact-design` 为准。生产当前仍 `diagnostic-v1` 是实现事实，不会把该 v1 边界续成目标。

## Why

BXP3-B1 builtin Diagnose vertical 的原批准设计与验收沿革。本文不再是当前有效目标或 production gate；既有结果只按原 Beads 历史记录解释。

## What Changes

此 change 的原批准范围、任务依赖与门禁仅作为 v1 历史保存，不继承为 v2 产品限制；后继有效合同见当前 Plugin architecture/SDK/Host authorities。

## Capabilities

### Modified Capabilities

- runhost-wire：B1 v1 archive-PFD wire 与 semantic content root 是 deprecated residue/to-remove，不是 v2 wire compatibility target。

## Impact

- `gl-dek`：P-BACKEND-X-002：BXP3-B1 剩余 source implementation；状态、依赖、批准与实际证据由Beads唯一维护。
- `gl-3ki`：P-BACKEND-X-002：BXP3-B1 普通与包边界验证；状态、依赖、批准与实际证据由Beads唯一维护。
- `gl-bvj`：P-BACKEND-X-002：BXP3-B1 AVD 双域与进程死亡验证；状态、依赖、批准与实际证据由Beads唯一维护。
- `gl-xme`：P-BACKEND-X-002：BXP3-B1 ARM64 真机验证；状态、依赖、批准与实际证据由Beads唯一维护。
