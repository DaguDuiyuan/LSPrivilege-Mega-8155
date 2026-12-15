English | [简体中文](rust-extractor-line-audit_ZH.md)

# Rust extractor 最终源码逐行账本

本索引与 [逐行 JSONL 账本](rust-extractor-line-ledger.jsonl) 固定描述 GhostLock 历史 Rust extractor 在提交 [`91bda87a70672d65abe0fcecb1ce983a63688df3`](https://github.com/LSPosed/LSPrivilege/tree/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src) 中的最终 17 个 `tools/extract_rs/src/*.rs` 文件。账本覆盖 **10,198/10,198 个物理源代码行**，包括空行、注释、属性、导入、分隔符和代码。它不把目录删除后的状态误写成该提交前的实现，也不把历史上曾出现、但最终树不含的功能算入 Rust 最终行为。

## 怎么读账本

JSONL 每行对应一个且仅一个物理源码行。`commit` 与 `blob_id` 固定来源身份；`path` 和 `physical_line` 定位源码；`text` 保留原行。`syntactic_role` 是 parser 的语法层分类。只有 `semantic_review_status` 为 `HUMAN_SEMANTIC` 时，`role_in_unit` 和 `semantic_contribution` 才是针对该行撰写的人工用途说明；其他状态分别表示只有函数摘要上下文或只有 AST 语法归属。纯 `);`、`}`、`});` 行只表示终止/分隔，不表示发起调用。`semantic_unit_summary` 保存已审阅函数的整段职责摘要。

逐行审阅状态如下：

| 状态 | 行数 | 含义 |
|---|---:|---|
| `HUMAN_SEMANTIC` | 2,078 | 人工针对这一物理源码行写明用途。 |
| `FUNCTION_SUMMARY_ONLY` | 4,625 | 所属函数有人工摘要，但这一行没有独立的人工用途说明。 |
| `AST_ONLY` | 0 | 不再有只靠 AST 语法分类的非平凡行。 |
| `MECHANICAL_ONLY` | 3,495 | 空行、注释、导入、属性或分隔符，采用机械说明。 |

账本对 313 个函数语法节点均提供了人工整段摘要，并对 2,078 行提供逐行人工用途说明；其中包括三批冻结补注（1,103 + 192 + 359 行）以及经过复核的数据类型、字段、变体和常量映射项。审计仍不是每行独立的语义复述：4,625 行代码只有函数职责上下文，另有 3,495 行为空行、注释、导入、属性或分隔符等机械说明。因此，物理行覆盖完整不能解释为每行均经过独立人工语义审查。

源码 parser 使用 Rust `syn` 2.0.119（启用 `full`、`visit`、`extra-traits`），从固定提交的 Git object 读取源码。生成命令为 `cargo run --offline --manifest-path /tmp/rust-line-audit-parser/Cargo.toml -- <checkout-root> 91bda87a70672d65abe0fcecb1ce983a63688df3`；此次仅保留分析文档，临时 parser crate 未纳入仓库，因此重跑前需要重新创建该临时 crate。三份人工语义补注输入已冻结，其 SHA-256 分别为 `c3bb592c33b633d87ac057ab90ff35c08ff91de97ff5d7d55ad553c74cd0c67f`、`c090003fc870ad979887206beb01093dadfe234a7beffd43bd13b6406c491c7f` 和 `a22a25cd66281909685d09357c33490b91b568f81ebe8f67d59f7b98f9259ab5`。第三批使用该已复核的最终摘要；此前曾报告过一个过期 hash。

复核物理行覆盖时，按 `(path, physical_line)` 分组，确认每个文件的行号从 1 连续到末行且没有重复，再核对 commit 与 blob ID。机械核验结果为 17 个文件、10,198 行、10,198 个唯一行标识，指定提交中的文件全部成功解析。语义复核仍是部分完成，覆盖边界见上表。跨文件数据路径与 KSE 双向对照见[最终 Rust 与当前 KSE 行为对照](rust-extractor-history_ZH.md#当前-kse-行为对照)。KSE 快照为 `HEAD b5b0c31a8404d8d6f8dfdeccff11547df51b41d9` 加上其含 API 迁移的 dirty worktree；不代表已发布版本。
## 文件导航

源文件链接固定到上面的提交；每个文件的全部物理行均可在 JSONL 中按 `path` 检索。行数为该提交的文件行数。

| 文件 | 行数 | 语义单元导航 |
|---|---:|---|
| [analysis.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/analysis.rs) | 510 | [分析与 route 建议](#analysisrs) |
| [boot.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/boot.rs) | 439 | [Android boot 与内核镜像](#bootrs) |
| [btf.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs) | 381 | [BTF 读取与布局查询](#btfrs) |
| [derive.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs) | 1,028 | [符号、代码派生、凭据与几何](#derivers) |
| [disasm.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/disasm.rs) | 251 | [AArch64 反汇编与指令判读](#disasmrs) |
| [error.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/error.rs) | 57 | [错误分类与转换](#errorrs) |
| [fdt.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/fdt.rs) | 324 | [XBL/FDT 与 UEFI 物理地址来源](#fdtrs) |
| [iomem.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/iomem.rs) | 144 | [`/proc/iomem` 解析与来源回退](#iomemrs) |
| [kallsyms.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms.rs) | 125 | [文本符号表与符号查找](#kallsymsrs) |
| [kallsyms_finder.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs) | 591 | [镜像内压缩 kallsyms 恢复](#kallsymsfinderrs) |
| [lib.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/lib.rs) | 15 | [crate 模块公开入口](#librs) |
| [main.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/main.rs) | 1,142 | [CLI、输入编排与报告交付](#mainrs) |
| [payload.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/payload.rs) | 147 | [payload.bin 分区读取](#payloadrs) |
| [plugin.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/plugin.rs) | 1,336 | [plugin 描述、校验与值解析](#pluginrs) |
| [report.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/report.rs) | 2,103 | [JSON/CONF 投影、route 字段与序列化](#reportrs) |
| [spec.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/spec.rs) | 1,362 | [数据驱动代码扫描 spec](#specrs) |
| [symbols.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/symbols.rs) | 243 | [必需符号、BTF 字段与 release 映射](#symbolsrs) |

## 重点函数人工语义摘要

### `analysis.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`probe_paths` (L120–L178)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/analysis.rs#L120) | 收集镜像与 BTF probe 得到的 route 候选及可行性证据。 |
| [`suggest_route` (L180–L195)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/analysis.rs#L180) | 按 release 和候选条件产生带置信度的 route 建议。 |
| [`build` (L197–L268)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/analysis.rs#L197) | 合并 release、BTF、符号/code probe 与原语状态生成分析对象。 |
| [`render` (L349–L442)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/analysis.rs#L349) | 输出置信度、候选、waiter 几何和 pselect 状态的人类可读报告。 |

### `boot.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`load` (L211–L229)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/boot.rs#L211) | 读取 Android boot image 并解析 header/压缩内容，产生 kernel 与分区切片。 |
| [`from_android_boot` (L231–L270)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/boot.rs#L231) | 校验 Android boot header 并构造 BootImage 视图。 |
| [`embedded_btf_at` (L276–L358)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/boot.rs#L276) | 扫描 kernel 镜像中的 BTF 候选并返回选定区间和数据。 |
| [`extract_release` (L366–L388)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/boot.rs#L366) | 从 kernel 字节中找 release banner 并校验格式。 |

### `btf.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`new` (L57–L86)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L57) | 校验 BTF magic、header 与分区边界，初始化类型和字符串区。 |
| [`parse` (L102–L219)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L102) | 遍历 BTF type records，解析类型名称、大小、成员和 enum 元数据。 |
| [`resolve` (L235–L249)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L235) | 穿过 typedef/qualifier 包装并返回底层 BTF 类型。 |
| [`find_member` (L251–L282)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L251) | 在 struct/union 中查找指定成员，包括支持的匿名聚合。 |
| [`field` (L284–L287)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L284) | 返回已知结构成员的 BTF 字节偏移。 |
| [`enum_value` (L293–L316)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L293) | 从 BTF 枚举中解析指定成员值。 |

### `derive.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`ensure_rtmutex_43499_unpatched` (L64–L88)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L64) | 分析 remove_waiter 反汇编；发现已修补实现时拒绝继续。 |
| [`tcp_zerocopy_receive_inlined` (L97–L120)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L97) | 检查目标 tcp_zerocopy_receive 是否内联在选定调用者中。 |
| [`multicast_waiter_off` (L194–L232)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L194) | 从调用链栈几何推导 waiter 位置，并区分显式 fallback。 |
| [`derive_pselect_layout` (L380–L652)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L380) | 扫描 pselect 反汇编/dataflow，推导 waiter layout 和 route shift。 |
| [`derive_nf_logger_registration` (L671–L822)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L671) | 结合 BTF enum 与指令/dataflow 推导 NF logger 注册槽。 |
| [`select_cred_caps` (L848–L877)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L848) | 从观测 slot 选择连续非零 capability 段，并拒绝不支持形状。 |
| [`select_cred_refs` (L885–L897)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L885) | 按 offset 顺序仅保留非零 kernel VA 的 credential 引用。 |
| [`derive_cred_5x` (L899–L974)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L899) | 使用 BTF 和 init_cred 附近字节构造 5.x credential 值与引用。 |

### `disasm.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`disassemble_range` (L18–L65)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/disasm.rs#L18) | 反汇编指定边界内的 kernel 代码并返回规范化指令行。 |
| [`validate_frame_live_at` (L124–L168)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/disasm.rs#L124) | 校验指定 anchor 处栈帧仍然存活且符合预期规则。 |

### `fdt.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`recover_kernel_phys_load` (L26–L233)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/fdt.rs#L26) | 搜索 XBL/FDT 中的 kernel physical-load 线索并校验候选结构。 |
| [`recover_kernel_phys_load_from_uefi` (L260–L268)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/fdt.rs#L260) | 读取 UEFI memory map 并推导 kernel load base。 |
| [`find_kernel_memory_map_entry` (L270–L297)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/fdt.rs#L270) | 校验 UEFI metadata 并定位目标 memory-map descriptor。 |

### `iomem.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`parse` (L25–L79)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/iomem.rs#L25) | 解析 iomem 范围，求最低 DRAM base，并按对齐与范围条件下调 reserved carveout。 |
| [`load` (L81–L111)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/iomem.rs#L81) | 读取显式 iomem 文件，或依次尝试 live 与缓存路径。 |

### `kallsyms.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`parse` (L15–L38)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms.rs#L15) | 将文本 symbol rows 解析为 name→address 集合并保留重复地址歧义。 |
| [`unique_or_err` (L49–L58)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms.rs#L49) | 要求目标符号只有一个地址，并将缺失或歧义转为错误。 |

### `kallsyms_finder.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`parse_token_table_at` (L79–L140)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L79) | 校验指定镜像偏移处的 token 字符串和 index table 并返回 spans。 |
| [`read_markers` (L168–L204)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L168) | 读取 marker 偏移并检查当前 marker-to-token 边界规则。 |
| [`decode_names` (L262–L300)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L262) | 使用恢复出的 token table 展开压缩 kallsyms 名称。 |
| [`find_name_tables` (L305–L374)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L305) | 搜索与指定 token table 对应的 name 起点和 marker 候选。 |
| [`decode_addresses` (L380–L473)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L380) | 按绝对或相对地址格式重建符号地址。 |
| [`recover` (L494–L591)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L494) | 协调 token/name/address 候选发现、验证，并生成 kallsyms map。 |

### `main.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`obtain_kallsyms` (L149–L169)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/main.rs#L149) | 在镜像恢复前选择显式文件或 host kallsyms 文本来源。 |
| [`resolve_kallsyms` (L178–L203)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/main.rs#L178) | 解析可用文本符号源；缺失时回退到镜像内恢复。 |
| [`run` (L205–L822)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/main.rs#L205) | 编排 CLI 输入、提取、兼容门、字段派生、route 分析和 JSON/CONF 输出。 |
| [`apply_plugin_descriptors` (L824–L939)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/main.rs#L824) | 使用收集到的符号/BTF/code 输入解析 plugin descriptor 行。 |

### `payload.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`extract_partitions` (L81–L117)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/payload.rs#L81) | 按名称从 payload metadata 选取分区并提取内容。 |
| [`extract_analysis_inputs` (L119–L147)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/payload.rs#L119) | 选择分析所需 payload 分区并接入统一输入模型。 |

### `plugin.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`parse_probe_tsv` (L298–L479)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/plugin.rs#L298) | 解析 plugin TSV descriptor，校验固定 schema 并构造 typed fields/hooks。 |
| [`validate_descriptors` (L493–L526)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/plugin.rs#L493) | 检查 descriptor ID 唯一性和跨行/schema 一致性。 |
| [`resolve_extract` (L795–L822)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/plugin.rs#L795) | 在现有上下文中执行一条 extraction 声明并返回 typed resolution。 |
| [`resolve_descriptor` (L832–L856)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/plugin.rs#L832) | 解析 descriptor 全部行，并汇总 required/optional 结果。 |

### `report.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`build_report` (L25–L75)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/report.rs#L25) | 收集提取事实、派生字段、诊断与 metadata，构造 report model。 |
| [`render_conf` (L491–L711)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/report.rs#L491) | 将 report、route 和 credential 配置投影为 canonical flattened HOCON/CONF。 |
| [`flatten_conf_values` (L734–L783)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/report.rs#L734) | 将 CONF 文本解析为规范化键路径和值的 map。 |
| [`require_fields` (L909–L925)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/report.rs#L909) | 校验必需输出字段；区分 absent 和 invalid。 |

### `spec.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`parse_spec_row` (L190–L236)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/spec.rs#L190) | 将一行受限 TSV scan spec 校验并解析为 typed ExtractSpec。 |
| [`resolve_spec` (L744–L802)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/spec.rs#L744) | 按配置的 extraction method ladder 运行，返回首个可接受结果或 miss。 |
| [`resolve_disasm` (L922–L1068)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/spec.rs#L922) | 扫描受限指令窗口、匹配 pattern，并生成 captures/diagnostics。 |
| [`match_insn` (L1117–L1228)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/spec.rs#L1117) | 将一条解码指令与 opcode/operand predicates 对照并提取 captures。 |

### `symbols.rs`

| 函数与范围 | 人工摘要 |
|---|---|
| [`resolve_symbols` (L98–L111)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/symbols.rs#L98) | 构造 required/optional symbol map，并将缺失保持为空。 |
| [`resolve_structs` (L164–L215)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/symbols.rs#L164) | 将声明的 struct members 投影为 BTF offsets 或明确缺失项。 |

## 各文件职责与关键语义单元

### analysis.rs

将 release、BTF 字段和 code-probe 结果组合成分析记录。`probe_paths` 收集 route 候选；`suggest_route` 与内部 `suggest` 按候选和置信度给出建议；`build` 组织 waiter 几何、原语状态和候选；`render` 输出人可读分析。`route_depends_on_pselect_layout` 标记依赖 pselect waiter layout 的 route。分析建议是提取器输出，不等价于 device support。

### boot.rs

定义 Android boot magic、页大小与压缩边界；解析 boot image 的 header/sections、从 kernel 提取 release，并处理旧 LZ4 block 与 gzip 数据。`BootImage` 汇集 kernel、ramdisk、vendor ramdisk、DTB 等输入切片；`find_subslice*` 提供有边界的字节搜索。此文件的常量和字段是解析规则，不代表对应物理地址推断都可靠。

### btf.rs

读取 BTF header、类型记录与字符串表，按 BTF kind 建立 `BtfType`，并通过 `Btf` 查询类型、成员 offset、类型大小与相关结构信息。`KIND_*` 常量对齐 Linux BTF kind 编码；`BtfMember` 保存位偏移/位宽所需信息。无类型或无成员时由查询结果表达缺失，不凭空补 offset。

### derive.rs

汇集从符号和镜像推导 exploit 相关字段的逻辑：符号相对地址、唯一性校验、`remove_waiter` 补丁检查、TCP inline 检查、multicast waiter 调用链/stack geometry、pselect layout、NF logger 注册槽以及 credential 结构与引用。`MULTICAST_5X_*` 和 `CRED_5X_USAGE_VALUE` 是显式常量/模板输入，应与镜像派生值及 profile policy 区分。

### disasm.rs

调用反汇编器并规范化指令行；识别 stack frame、direct call、stack 指针调节、返回、物化地址、立即数和 branch-and-link 目标。derive/spec 依赖这些辅助判断构造 code-layout 证据；字符串匹配与解码成功不单独证明设备运行结果。

### error.rs

`ExtractError` 区分普通消息、pselect 不可行、缺少必需 offsets、漏洞已修复与 kallsyms recovery 失败。`#[error]` 定义显示文本；辅助构造函数构造对应变体；`Result<T>` 统一返回类型；I/O 与 UTF-8 解码错误转为 `Message`。

### fdt.rs

解析 flattened device tree 结构 token 与节点/属性，查找 XBL 携带的 kernel physical load 线索；另解析 UEFI memory-map 数据获取 kernel 物理加载地址。FDT magic 和节点 token 常量驱动边界检查。此路径产出的 firmware/load evidence 与 `_text`、runtime mapping 是不同事实。

### iomem.rs

将 `/proc/iomem` 文本行解为范围和标签；最低 `System RAM` 推为 DRAM base，并允许受 1 GiB/64 MiB 约束的低位 reserved carveout 下调 base；首个 `Kernel code` 起点作为物理代码起始。`load` 对显式路径 fail with error；未给路径时按 `/proc/iomem`、`$GHOSTLOCK_HOME/.ghostlock_iomem`、`/data/local/tmp/.ghostlock_iomem` 顺序读取，只有找到 DRAM base 才返回缓存结果。

### kallsyms.rs

解析文本 symbol map 为 name→address 集合，并提供唯一地址、唯一必需地址、可选相对 offset、数据符号和函数符号查找。重复名称地址不会被悄悄当成唯一事实；调用者据错误/可选结果处理缺失。

### kallsyms_finder.rs

从 arm64 kernel image 搜索压缩 kallsyms 的 token table、marker table、name spans 和 addresses；解码名字/地址候选，结合可选 BTF 区域作候选校验，最后经 `recover` 返回符号集合。该文件是直接镜像扫描，不是外部 System.map reader。固定 Android common 6.1 generator 在 markers 与 tokens 间放置每 symbol 三字节的 `kallsyms_seqs_of_names`；报告的 Houji/#798 gap 长度与 `align8(3*N)` 数值吻合。这强力支持 KSE 兼容缺口假设，因为其局部 marker probe 要求相邻，但不能证明观察镜像的 producer/tag、sequence 字节内容或端到端因果，详见矩阵 kallsyms 行。

### lib.rs

公开注册 analysis、boot、btf、derive、disasm、error、fdt、iomem、kallsyms、kallsyms_finder、payload、plugin、report、spec、symbols 模块。该文件本身不编排 extraction 流程。

### main.rs

定义 CLI 参数及主要控制流：解析输入/整数/尺寸；下载或打开 boot/OTA source；选择 kallsyms 来源与恢复路径；调用 boot、BTF、FDT、iomem、derive、analysis 和 report 模块；写出 JSON/CONF 与诊断；处理 plugin descriptor 参数。普通 profile 输出路径会在适用场景检查 CVE-2026-43499 修复状态；`--analysis` 允许记录 warning 继续分析。CLI 选择、来源顺序和失败退出码属于旧 extractor caller 行为。

### payload.rs

识别 Android payload magic，打开 payload metadata，根据分区名解析 partition slices，并抽取 boot/XBL/其他分析所需分区输入。它提供 OTA 容器边界适配；不是内核事实模型或 profile owner。

### plugin.rs

解析 TSV plugin probe descriptor、字段声明和 hook rows；验证列数、owner、stage availability、默认值、hash/token 与 ID 安全性；把受限 literal/spec 解析成 typed `ExtractValue`，并返回 resolved/unresolved 及诊断。descriptor/schema 仅表示工具扩展元数据；已退役的 CLI plugin 执行不列为 KSE 缺失能力。

### report.rs

将已解析输入、BTF fields、symbols、code-derived values 与 policy/template 值投影为 JSON 或 canonical flattened HOCON/CONF；定义输出字段和 wire paths、route token 组合、credential templates、plugin block 和字段必需性校验。profile/route recommendation、默认 fallback 和 template 值需同数据来源分开审视；KSE 的通用 fact report 不承担这些 GhostLock 输出职责。

### spec.rs

解析受限 TSV spec：声明 scope、anchor、base、instruction pattern、operand predicate、capture 和扫描边界；验证 spec；对内核代码解码窗口并按 ARM64 指令结构匹配，再提取寄存器/立即数/内存位移/PC-relative 值。`resolve_spec` 管理 ladder 和结果；它提供数据驱动扫描机制，不自带每个 GhostLock 字段的可信业务 recipe。

### symbols.rs

声明必需/可选 kallsyms 名称、BTF struct field 清单和 release 到 kernel layout 的映射；`resolve_symbols` 将缺失符号显式保留为空；`kernel_layout_verified` 与 `kernel_device_geometry_verified` 记录 release-specific 已验证范围；`resolve_structs` 从 BTF 获取结构 offset。release 清单/验证标记是受控表，不是任意相邻 release 自动继承。
