# W2 cred 写入与私有模板的证据审阅（2026-12-04）

本文记录 `W2` 写入值与私有 `cred.*` 模板之间的静态消费链审阅。它是当前证据说明，不是删除字段或改动行为的批准。

## 当前实现事实

- Native 后端将 W2 目标地址设为 `child_task + task_cred_off()`，并以阶段名 `W2: cred` 调用 Credential 模式写入（[`cve_2026_43499_backend.cpp:219-224`](../../src/core/session/backend/cve_2026_43499_backend.cpp#L219-L224)）。该模式的 payload layout 将 `init_cred_alias` 放入 `right`，并标记需要构造 credential copy（[`payload_builder.cpp:56-75`](../../src/core/memory/payload_builder.cpp#L56-L75)）。`task_cred_off()` 来自 profile 的 `task_struct.cred` 字段。
- 私有 credential 模板仍是实际配置数据：Native profile 模型有 `CredTemplate`，PRIV1 字段表序列化/反序列化 `cred.copy_size`、`caps_offset` 等字段（[`model.h:95-102`](../../src/core/profile/model.h#L95-L102)、[`binary.cpp:81-97`](../../src/core/profile/binary.cpp#L81-L97)）。Android 配置控制器会读取并校验这些值，例如缺少或为零的 `copy_size`、缺失的 `caps_count` 会进入 `invalid`，相关边界也会校验（[`AndroidProfileConfigController.kt:111-139`](../../app/src/main/kotlin/org/lsposed/lsprivilege/data/AndroidProfileConfigController.kt#L111-L139)）。因此字段缺失或不合法仍可能在准备阶段使 profile 无效、阻断执行。
- Native helper 会读取 `cred.*` 模板字段，校验范围，在喷射 payload 的 credential copy 区域清零并填充 usage、capability 和配置的引用（[`util.cpp:191-228`](../../src/core/support/util.cpp#L191-L228)）；payload 准备路径在 `needs_credential_copy` 时调用该 helper（[`util.cpp:465-467`](../../src/core/support/util.cpp#L465-L467)）。所以模板的读取、校验和 payload 填充均有静态证据。
- 静态代码可见 W2 payload layout 的 `right` 指向 `init_cred_alias`，也可见独立的 private copy 写入喷射 payload；但本次审阅没有找到该 private copy 的地址/字节如何决定 `task->cred` 所写入的值、或证明二者在当前 W2 中连接的证据。因此 private template 对提权结果的必要性仍**未证实**，它可能是历史遗留，不能据此断言完全无用。

## #798 数值的不同含义

GitHub [Issue #798](https://github.com/LSPosed/LSPrivilege/issues/798) 的 KSE BTF 观察报告 `struct cred` 大小为 176 字节、capability 首字段偏移为 40。当前共享 6.x 模板则配置 `copy_size = 136`、`caps_offset = 48`（[`credential-6x.conf:4-10`](../../app/src/main/assets/kernel_profiles/credential-6x.conf#L4-L10)）。二者分别是 BTF 类型布局观察与历史 payload 模板策略值，不应视作同一个测量值。

若把 6.x 模板当作当前 `struct cred` 的直接字节布局来解释，capability 起点会错开 8 字节；但这项布局差异本身不能证明当前 W2 覆写了私有模板，也不能证明 private copy 的字节是 W2 写入 `task->cred` 的值。当前静态 payload layout 显示 `right` 采用 `init_cred_alias`；这仍不足以证明 private copy 字节决定 W2 写入值。对 #798 而言，现有调用记录里 `init_cred` 符号候选未命中；该 profile parity 结果及其限制见 [`kse-caller-parity-plan_ZH.md`](kse-caller-parity-plan_ZH.md)。

## 历史线索与证据等级

| 线索 | 可确认内容 | 证据边界 |
|---|---|---|
| 初始实现与 #54 | 初始仓库提交 [`0f7b867`](https://github.com/LSPosed/LSPrivilege/commit/0f7b8676c0085eabedd7d17e69ec24a8479d1d46) 的 `fill_init_cred_copy` 清零 136 字节、写入 usage=1，并在偏移 48、56、64、72、80 写五个全 1 capability words（[`src/core/util.c:312-321`](https://github.com/LSPosed/LSPrivilege/blob/0f7b8676c0085eabedd7d17e69ec24a8479d1d46/src/core/util.c#L312-L321)）。[PR #54](https://github.com/LSPosed/LSPrivilege/pull/54) 移植 6.1 时仍保留此 helper，commit [`2b8cd597`](https://github.com/LSPosed/LSPrivilege/commit/2b8cd597d122b84c780b07037eabe202e8d4f9fa)。 | 证明历史代码曾同时存在 `init_cred` 与私有 payload 构造，不单独证明当前 W2 使用模板。 |
| Xperia V9/V13 私有 copy 实验 | Xperia 历史记录称 V9 将 W2 指向 pinned payload 内的最小私有 credential copy；设备在首次 uid report 前重启，记录把缺少 live SELinux security pointer 列为原因。V13 构造并引入该设备完整 176 字节私有 `cred` 模板（只提高 usage），再让 W2 指向私有副本；随后仍在 uid probe 前重启，记录称 compact erase 覆写了私有 cred 的 `+8`。V14 又增加私有 `+8` 修复（[`c9759455370787d42388a0c6237705678898135f`](https://github.com/LSPosed/LSPrivilege/commit/c9759455370787d42388a0c6237705678898135f)、[`8b6bf415afd4ccda1e9dca29f20f3e8a9ca5c221`](https://github.com/LSPosed/LSPrivilege/commit/8b6bf415afd4ccda1e9dca29f20f3e8a9ca5c221)；历史说明位于 `repro/xperia-first-success/README.md`）。 | 这些记录说明当时的 route/payload 实验确实把私有 copy 用作 W2 目标，但其具体 Xperia 5.15 实验路径不同于当前实现。它们不能单独证明当前 Native W2 的写入值由当前 `cred.*` 配置决定，也不能代表 Issue #798 设备结论。 |
| HOCON 模板迁移 | commit [`8d320fad`](https://github.com/LSPosed/LSPrivilege/commit/8d320fad1aab) 将重复的 6.x cred 值抽为共享模板；extractor commit [`f424f159`](https://github.com/LSPosed/LSPrivilege/commit/f424f159) 输出对应配置。 | 配置被保留、序列化并校验是当前事实；这不能替代对 Native 写入消费者的证明。 |
| 当前 `origin/main` | 当前工作树 `HEAD` [`9b51c391f4637efc148543b6175d2895d5b23f36`](https://github.com/LSPosed/LSPrivilege/commit/9b51c391f4637efc148543b6175d2895d5b23f36)（2026-12-04 审阅时）保留 `W2: cred` 的 `task->cred` 目标；现行 victim 逻辑注释称该 task 持有 raw `init_cred`，root worker 则持有 fresh cred copy（[`victim_process.cpp:174-176`](../../src/core/session/victim_process.cpp#L174-L176)）。 | 注释与目标地址调用是代码事实；它们仍未说明 W2 写入值如何由私有模板决定。注释不能作为单独的运行时字节证据。 |

## 推断与未决项

- **有依据的推断：** 私有模板可能是早期私有 credential copy/repair 路径留下的配置合同；当前 W2 写入路径看起来不消费它，因此它可能是历史遗留。此判断是静态调用链推断，尚非删除安全性的证明。
- **未证实：** 模板是否在 profile 准备、其他 route 或未被本次静态范围覆盖的路径中具有必要作用；#798 实际 W2 写入的 8 字节值；以及模板字段对提权结果是否必要。
- **决策状态：** 暂不删除 `cred.*` 字段或校验，也不宣告它完全无用。现有 profile 缺失/错误仍可能经 Android 校验拒绝。下一步仅做只读调用链审计与可控测试，分别观察 profile 准备门槛、payload/写入值的来源及 W2 写入后结果；取得证据后再决定是否删除字段和校验。任何行为改动仍须走相应设计认可与验证门槛。

## 后续验证建议

1. 只读追踪 `CredTemplate` 从 HOCON/PRIV1 解析、profile 发布到所有 Native 读取点，并记录完整消费者；不以“字段能解析”推断“W2 消费”。
2. 在明确受控的 host 或设备测试中，为 `task->cred` 写入构造来源证据，区分地址、请求值、实际送入 payload 的字节与验证结果；将 W2 原始写入值和模板字段逐项关联。测试结果应标明测试构建、目标 profile 和适用范围。
3. 单独验证缺少或非法模板字段是否在准备阶段拒绝 profile。只有确认无其他消费者且该拒绝行为不再是产品要求，才讨论移除对应字段与校验。

本审阅未改动代码、profile、计划或既有文档；未进行构建或设备验证。
