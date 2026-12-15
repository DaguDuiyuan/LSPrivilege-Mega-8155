# 外部插件 SDK 评审存档（2026-12-04）

> 本文保存外部评审及其后续裁定，供追溯；不是插件 API、生产成熟度或验收合同的权威来源。当前设计与合同仍以 [plugin-architecture](../../tools/engineering/openspec/changes/plugin-architecture/design.md)、[plugin-sdk-exact-design](../../tools/engineering/openspec/changes/plugin-sdk-exact-design/design.md) 和 [host-integration-exact-design](../../tools/engineering/openspec/changes/host-integration-exact-design/design.md) 为准。本文不改变其批准状态、任务范围、实现状态或 ABI。

## 来源与评审基准

- 来源：用户提供的附件 `/Users/nickji/.codex/attachments/ad0ad577-dfba-459b-9a7d-a968d7dffc22/已粘贴的文本.txt`，标题“插件系统评分”。本存档提炼评审要点，不复制整份附件。
- 评审口径：评审者说明只从 API 角度评价合理性、调用体验、优雅性和易上手程度；依据其所称的“第一份文档”和类清单，未读源码。
- 评审时点及版本错位：附件未标注评审日期、文档提交或精确版本。其引用旧版章节号（如 §2.1–§2.5、§3.1/§3.2、§5.1/§5.3、§6.2、§11.3、§12、§18、§21.2）和旧词汇 `Backend`，并以“没有生产消费者”为当前交付评分理由。当前 SDK/Host 权威已将旧 `Backend` 等业务合同替换为 Tool/Middleware/Consumer、source slot 与 Provider source UI、唯一 typed root request `Q`、生成式 binder/ref collector、以及 Host 的 Load Configuration / Run 分界。因而附件的章节映射和成熟度快照不应被当作当前合同描述；只可作为当时对旧文档快照的观点。
- 外部比较分数使用 VS Code=100、权重需求35%、稳定性30%、易用性20%、优雅性15%。参考项目的分数与陈述属于评审者判断，附件未提供可追溯的测量方法或来源；此处仅记录原评审数值，不作独立验证。

## 评审原分数

| 口径 | 需求实现 | 稳定性 | 易用性 | 优雅性 | 综合 | 评审者解释 |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| 设计潜力 | 100 | 95 | 65 | 95 | 90.8% | 假定按评审所读设计实现 |
| 当前交付 | 40 | 50 | 55 | 90 | 53.5% | 以其判断的未发布、无确认生产消费者为主要折扣 |

评审者将设计潜力放在 Figma（94.0）与 Vite（88.8）之间；将当前交付低分解释为成熟度差距，而非设计方向薄弱。上述数据不代表项目批准的质量门槛、评分基线、生产状态或验收结果。

## 可接受的观察

以下观点与当前设计方向相容，可作为首个真实插件和 ABI 冻结前的开发者体验观察项；本段不新增设计合同或实现承诺：

1. 以类型、domain 和输出种类匹配 Provider 与 Consumer request slot，有利于把错误连接挡在运行前；当前设计保留 Host 按 generated slot 和 exact PluginSet 筛选 source 的方向。
2. 能力组合比互斥插件类别更能表达一个插件同时提供多种贡献的需要；当前架构保留 Plugin/Module 上的多种 contribution。
3. 单一 typed root `Q` 与 KSP 生成的 binder、client、dispatcher 和 ref collector，若能让插件作者主要编写普通类型和业务方法，可减少接线样板。
4. 受限且受强制的插件 ABI、文件 bytes 作为内容权威、无需所有插件强制采用同一种 serializer，以及 Operation 返回成功不等于产品成功，均与现行边界相容。
5. 开发者体验需用真实插件验证，而不能只从设计文档推断。建议在首个真实插件实际编写时观察：最小 Consumer 的必要代码量和概念数；request/value/type 与 Operation identity 的生成代码是否对作者透明；类型/source/Operation 的发现和导航是否足够；Provider 产出到 Host 校验提交的常用路径是否易用。

## 受旧状态或旧表述影响的意见

- “Consumer 门槛约十项”“没有 minimal hello-world”引用的是旧章节说明和当时文档样貌。当前的 Consumer bean、单一 `Q`、生成 slot/binder、Host source flow 与 options session 已重新定义职责。因此它适合作为开发者体验风险假设，不构成当前设计缺陷或生产阻断；通过首个真实插件观察入口摩擦后再决定是否需要样例或简化。
- `PluginValue`、`OperationValues`、`OperationTypes` 和“手工 custom type descriptor”在评审引用的旧表述中出现，但这些符号未出现在当前 SDK/架构权威正文的对应合同中。对“是否需要手工装拆/注册”的担忧应先按实际作者调用路径核实，不据此恢复旧模型或更改 ABI。
- “OperationIdentity 约十个字段需要手填”是基于旧 §5.1 的评审假设。当前设计要求核对实际生成与公开 API；在没有具体当前作者调用例前，不把它记为已证实问题。
- 评审提出的 `Configuration Source` / `Provider`、`Consumer` / `backend` 混名，混淆了旧术语与当前角色。现行设计已采用 Tool/Middleware/Consumer 角色和 Host-owned `configurationSource` point；Provider 是 source contribution 的提供者，并非第二套 Consumer/backend 类别。仍可在示例和 API 名称中检查描述是否清楚。
- 将 `InteractiveConfigurationSource<T>` 同时持有界面状态与 `produce()` 称为潜在职责过宽，是对当前单次 Host source session 的设计取舍意见。它不构成要求拆分 factory/session 或新增同步对象；仅在真实插件暴露维护或复用困难时再评估。
- 附件所述“无生产消费者”是其旧成熟度评分前提，不能直接代表本次裁定时状态。设计评分与交付评分需保持分开，不把 90.8/53.5 转成项目的当前成熟度声明。

## 后续裁定

2026-12-04 用户裁定：**外部评审不阻断继续将 v2 插件系统与 SDK 接入 production；但必须在首个真实 v2 插件完成、并冻结 ABI 之前，验收开发者体验。** 这里的“v2”是当时的用语，当前仅有一套现行设计，不表示存在并行的 v2 代际。当前工作项表述为继续将插件系统与 SDK 接入 production，并在首个真实插件完成、冻结 ABI 之前验收开发者体验。该裁定不改变当前批准设计、SDK 的任务范围或现有阶段门；不等同于宣布已完成开发者体验验收，也不代替实现、集成、设备或生产门禁。

## 权威记录位置

- 设计权威：上述三份 OpenSpec 设计。此存档只作外部评审沿革与用户后续裁定的索引。
- 执行/批准证据：`gl-p2y`（SDK exact design）与 `gl-sbg`（Host production integration）的原 Beads notes；本次同步仅追加存档引用和裁定，不修改任务状态、验收标准、spec_id 或设计批准状态。
