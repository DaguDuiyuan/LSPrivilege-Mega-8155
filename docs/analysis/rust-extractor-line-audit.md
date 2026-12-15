English | [简体中文](rust-extractor-line-audit_ZH.md)

# Final Rust extractor source line ledger

This index and the [JSONL line ledger](rust-extractor-line-ledger.jsonl) cover the final 17 `tools/extract_rs/src/*.rs` files in GhostLock commit [`91bda87a70672d65abe0fcecb1ce983a63688df3`](https://github.com/LSPosed/LSPrivilege/tree/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src). The ledger has **10,198 rows for 10,198 physical source lines**, including blanks, comments, attributes, imports, delimiters, and code. It describes that exact pre-deletion source tree. Experiments that had been removed by this commit are not counted as final Rust behavior.

## Reading the ledger

Each JSONL record represents one physical source line. `commit` and `blob_id` identify its Git source; `path` and `physical_line` locate it; `text` preserves the exact line. `syntactic_role` is the parser’s syntax-level classification. `role_in_unit` and `semantic_contribution` contain a human-authored line purpose only when `semantic_review_status` is `HUMAN_SEMANTIC`; otherwise they retain either a function-level summary or a syntax-level role. Pure `);`, `}`, and `});` lines are terminators/delimiters, never call initiators. `semantic_unit_summary` records reviewed whole-function context.

The per-line status is explicit:

| Status | Rows | Meaning |
|---|---:|---|
| `HUMAN_SEMANTIC` | 2,078 | A reviewer wrote a purpose tied to that exact source line. |
| `FUNCTION_SUMMARY_ONLY` | 4,625 | The containing function has a human summary, but this specific line has no human-authored purpose. |
| `AST_ONLY` | 0 | No nontrivial row is left with only AST classification. |
| `MECHANICAL_ONLY` | 3,495 | Blank/comment/import/attribute/delimiter row with a mechanical description. |

The ledger has human summaries for all 313 function syntax nodes and 2,078 line-specific human purposes. The line-specific set includes the three frozen semantic-note batches (1,103 + 192 + 359 rows), reviewed type/field/variant declarations, and constant-table entries. The audit is not a complete line-by-line paraphrase: 4,625 code rows have function context without a separate line explanation, and 3,495 blank, comment, import, attribute, and delimiter rows use mechanical descriptions. Exact physical-line coverage must not be read as proof that every line received an independent human semantic review. The 10,198/10,198 total is exact physical-line identity coverage, not a claim that every line has been human-reviewed.

The source parser used Rust `syn` 2.0.119 with `full`, `visit`, and `extra-traits`, reading Git objects at the pinned commit. It was run as a temporary tool with `cargo run --offline --manifest-path /tmp/rust-line-audit-parser/Cargo.toml -- <checkout-root> 91bda87a70672d65abe0fcecb1ce983a63688df3`; the parser crate was intentionally not retained in this documentation-only change, so the command requires recreating that temporary crate before it can be rerun. The three human-note inputs were frozen and SHA-256 identified as `c3bb592c33b633d87ac057ab90ff35c08ff91de97ff5d7d55ad553c74cd0c67f`, `c090003fc870ad979887206beb01093dadfe234a7beffd43bd13b6406c491c7f`, and `a22a25cd66281909685d09357c33490b91b568f81ebe8f67d59f7b98f9259ab5`. The third digest is the verified final file hash; an earlier reported digest was stale.

Coverage can be checked by grouping on `(path, physical_line)` and confirming each file has a unique contiguous sequence from line 1 to its final line, then checking the commit and blob ID. The mechanical check verified 17 files, 10,198 rows, 10,198 unique line IDs, and successful parsing of every source file. Semantic review remains partial, as the status counts above show. The cross-file data path and bidirectional KSE comparison are in [final Rust vs current KSE behavior](rust-extractor-history.md#current-kse-behavior-comparison). The KSE snapshot is `HEAD b5b0c31a8404d8d6f8dfdeccff11547df51b41d9` plus its dirty API migration worktree; it is not a released-version claim.
## File navigation

The source links are pinned to the historical commit. Find all line records by filtering the JSONL `path` field.

| File | Lines | Semantic units |
|---|---:|---|
| [analysis.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/analysis.rs) | 510 | [Analysis and route suggestions](#analysisrs) |
| [boot.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/boot.rs) | 439 | [Android boot and kernel images](#bootrs) |
| [btf.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs) | 381 | [BTF parsing and layout queries](#btfrs) |
| [derive.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs) | 1,028 | [Symbols, code derivation, credentials, geometry](#derivers) |
| [disasm.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/disasm.rs) | 251 | [AArch64 disassembly](#disasmrs) |
| [error.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/error.rs) | 57 | [Error classification](#errorrs) |
| [fdt.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/fdt.rs) | 324 | [XBL/FDT and UEFI physical sources](#fdtrs) |
| [iomem.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/iomem.rs) | 144 | [`/proc/iomem` parsing and fallback](#iomemrs) |
| [kallsyms.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms.rs) | 125 | [Text symbol maps](#kallsymsrs) |
| [kallsyms_finder.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs) | 591 | [Embedded compressed kallsyms](#kallsymsfinderrs) |
| [lib.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/lib.rs) | 15 | [Crate module exports](#librs) |
| [main.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/main.rs) | 1,142 | [CLI orchestration and reports](#mainrs) |
| [payload.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/payload.rs) | 147 | [Payload partition access](#payloadrs) |
| [plugin.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/plugin.rs) | 1,336 | [Plugin descriptors and values](#pluginrs) |
| [report.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/report.rs) | 2,103 | [JSON/CONF projection](#reportrs) |
| [spec.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/spec.rs) | 1,362 | [Data-driven code scan specs](#specrs) |
| [symbols.rs](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/symbols.rs) | 243 | [Symbols, BTF fields, release maps](#symbolsrs) |

## Manual semantic summaries for key functions

### `analysis.rs`

| Function and source lines | Manual summary |
|---|---|
| [`probe_paths` (L120–L178)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/analysis.rs#L120) | Collects route candidates from image/BTF probes and their feasibility evidence. |
| [`suggest_route` (L180–L195)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/analysis.rs#L180) | Applies release-sensitive route rules and returns a confidence-qualified recommendation. |
| [`build` (L197–L268)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/analysis.rs#L197) | Combines release, BTF geometry, symbol/code probes, and primitive status into the analysis result. |
| [`render` (L349–L442)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/analysis.rs#L349) | Renders confidence, candidates, waiter geometry, and pselect derivation status. |

### `boot.rs`

| Function and source lines | Manual summary |
|---|---|
| [`load` (L211–L229)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/boot.rs#L211) | Reads Android boot input and parses its header/compression into kernel and partition slices. |
| [`from_android_boot` (L231–L270)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/boot.rs#L231) | Validates Android boot header fields and constructs BootImage. |
| [`embedded_btf_at` (L276–L358)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/boot.rs#L276) | Finds embedded BTF candidates and returns selected range/data. |
| [`extract_release` (L366–L388)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/boot.rs#L366) | Searches kernel bytes for a release banner and validates its shape. |

### `btf.rs`

| Function and source lines | Manual summary |
|---|---|
| [`new` (L57–L86)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L57) | Validates BTF magic/header/sections and initializes type/string data. |
| [`parse` (L102–L219)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L102) | Walks BTF records and stores type names, sizes, members, and enum metadata. |
| [`resolve` (L235–L249)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L235) | Follows typedef/qualifier wrappers to the underlying BTF type. |
| [`find_member` (L251–L282)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L251) | Finds a named struct/union member through supported anonymous aggregates. |
| [`field` (L284–L287)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L284) | Returns a named structure member offset when present. |
| [`enum_value` (L293–L316)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/btf.rs#L293) | Resolves a named BTF enumerator value. |

### `derive.rs`

| Function and source lines | Manual summary |
|---|---|
| [`ensure_rtmutex_43499_unpatched` (L64–L88)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L64) | Examines remove_waiter code and rejects a kernel containing the relevant fix. |
| [`tcp_zerocopy_receive_inlined` (L97–L120)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L97) | Checks whether tcp_zerocopy_receive is inlined into the selected caller. |
| [`multicast_waiter_off` (L194–L232)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L194) | Derives multicast waiter placement from call-chain stack geometry, retaining explicit fallback behavior. |
| [`derive_pselect_layout` (L380–L652)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L380) | Scans pselect code/dataflow to derive waiter layout and route shift. |
| [`derive_nf_logger_registration` (L671–L822)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L671) | Combines BTF enum facts and code/dataflow to derive the NF logger slot. |
| [`select_cred_caps` (L848–L877)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L848) | Selects a contiguous nonzero capability run and rejects unsupported shapes. |
| [`select_cred_refs` (L885–L897)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L885) | Filters reference slots to nonzero kernel VAs in offset order. |
| [`derive_cred_5x` (L899–L974)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/derive.rs#L899) | Uses BTF and kernel bytes near init_cred to build 5.x credential values/references. |

### `disasm.rs`

| Function and source lines | Manual summary |
|---|---|
| [`disassemble_range` (L18–L65)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/disasm.rs#L18) | Disassembles a bounded kernel interval into normalized instruction lines. |
| [`validate_frame_live_at` (L124–L168)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/disasm.rs#L124) | Checks whether the stack frame remains live at an anchor instruction. |

### `fdt.rs`

| Function and source lines | Manual summary |
|---|---|
| [`recover_kernel_phys_load` (L26–L233)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/fdt.rs#L26) | Finds and validates a physical-load candidate in XBL/FDT data. |
| [`recover_kernel_phys_load_from_uefi` (L260–L268)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/fdt.rs#L260) | Reads UEFI memory map metadata and derives a kernel load base. |
| [`find_kernel_memory_map_entry` (L270–L297)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/fdt.rs#L270) | Validates and locates the target UEFI memory-map descriptor. |

### `iomem.rs`

| Function and source lines | Manual summary |
|---|---|
| [`parse` (L25–L79)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/iomem.rs#L25) | Parses iomem ranges, derives lowest DRAM base, and lowers it through bounded aligned reserved carveouts. |
| [`load` (L81–L111)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/iomem.rs#L81) | Reads an explicit iomem file or tries live/cached sources in order. |

### `kallsyms.rs`

| Function and source lines | Manual summary |
|---|---|
| [`parse` (L15–L38)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms.rs#L15) | Parses symbol rows into name/address sets while retaining duplicate ambiguity. |
| [`unique_or_err` (L49–L58)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms.rs#L49) | Requires one address for a symbol and errors on absence or ambiguity. |

### `kallsyms_finder.rs`

| Function and source lines | Manual summary |
|---|---|
| [`parse_token_table_at` (L79–L140)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L79) | Validates token strings/index data at an image offset and returns spans. |
| [`read_markers` (L168–L204)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L168) | Reads marker offsets and enforces the parser’s marker-to-token boundary rule. |
| [`decode_names` (L262–L300)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L262) | Expands compressed symbol names using the recovered token table. |
| [`find_name_tables` (L305–L374)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L305) | Searches names/markers candidates associated with a token table. |
| [`decode_addresses` (L380–L473)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L380) | Reconstructs symbol addresses from absolute/relative encodings. |
| [`recover` (L494–L591)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/kallsyms_finder.rs#L494) | Coordinates token/name/address discovery, validation, and map construction. |

### `main.rs`

| Function and source lines | Manual summary |
|---|---|
| [`obtain_kallsyms` (L149–L169)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/main.rs#L149) | Selects explicit or host kallsyms text before embedded-image recovery. |
| [`resolve_kallsyms` (L178–L203)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/main.rs#L178) | Parses usable text symbols or falls through to image recovery. |
| [`run` (L205–L822)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/main.rs#L205) | Orchestrates CLI inputs, extraction, gates, derivations, route analysis, and JSON/CONF output. |
| [`apply_plugin_descriptors` (L824–L939)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/main.rs#L824) | Resolves plugin rows against collected symbol/BTF/code inputs. |

### `payload.rs`

| Function and source lines | Manual summary |
|---|---|
| [`extract_partitions` (L81–L117)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/payload.rs#L81) | Extracts requested partition contents from payload metadata. |
| [`extract_analysis_inputs` (L119–L147)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/payload.rs#L119) | Selects payload partitions required by analysis and maps them to common inputs. |

### `plugin.rs`

| Function and source lines | Manual summary |
|---|---|
| [`parse_probe_tsv` (L298–L479)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/plugin.rs#L298) | Parses a plugin TSV descriptor and validates its fixed schema. |
| [`validate_descriptors` (L493–L526)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/plugin.rs#L493) | Checks descriptor identity uniqueness and schema consistency. |
| [`resolve_extract` (L795–L822)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/plugin.rs#L795) | Evaluates one extraction declaration against context and returns typed resolution. |
| [`resolve_descriptor` (L832–L856)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/plugin.rs#L832) | Resolves descriptor rows and aggregates required/optional availability. |

### `report.rs`

| Function and source lines | Manual summary |
|---|---|
| [`build_report` (L25–L75)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/report.rs#L25) | Collects extraction facts, derived values, diagnostics, and metadata into a report. |
| [`render_conf` (L491–L711)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/report.rs#L491) | Projects report/route/credential configuration into canonical flattened HOCON/CONF. |
| [`flatten_conf_values` (L734–L783)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/report.rs#L734) | Parses rendered CONF into normalized key-path/value pairs. |
| [`require_fields` (L909–L925)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/report.rs#L909) | Rejects absent required output fields and distinguishes invalid values. |

### `spec.rs`

| Function and source lines | Manual summary |
|---|---|
| [`parse_spec_row` (L190–L236)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/spec.rs#L190) | Parses and validates one constrained TSV scan-spec row. |
| [`resolve_spec` (L744–L802)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/spec.rs#L744) | Runs the configured extraction-method ladder and returns a result or miss. |
| [`resolve_disasm` (L922–L1068)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/spec.rs#L922) | Scans bounded instructions, matches patterns, and constructs captures/diagnostics. |
| [`match_insn` (L1117–L1228)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/spec.rs#L1117) | Compares a decoded instruction against opcode/operand predicates. |

### `symbols.rs`

| Function and source lines | Manual summary |
|---|---|
| [`resolve_symbols` (L98–L111)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/symbols.rs#L98) | Builds required/optional symbol outputs while keeping missing symbols absent. |
| [`resolve_structs` (L164–L215)](https://github.com/LSPosed/LSPrivilege/blob/91bda87a70672d65abe0fcecb1ce983a63688df3/tools/extract_rs/src/symbols.rs#L164) | Projects declared structure members to BTF offsets or explicit missing values. |

## File responsibilities and key semantic units

### analysis.rs

Combines release, BTF fields, and code-probe outcomes into an analysis record. `probe_paths` gathers route candidates; `suggest_route` and `suggest` produce a recommendation with confidence; `build` organizes waiter geometry, primitive status, and candidates; `render` emits a human-readable report. `route_depends_on_pselect_layout` marks routes that require that layout. A recommendation is extractor output, not device support.

### boot.rs

Defines Android boot magic, page size, and compressed-image bounds; parses boot headers and sections, extracts the kernel release, and handles legacy LZ4 blocks and gzip data. `BootImage` groups kernel, ramdisk, vendor ramdisk, and DTB slices. `find_subslice*` performs bounded byte searches. Parser constants and fields do not prove that all physical-address deductions are reliable.

### btf.rs

Reads BTF headers, type records, and the string table; builds `BtfType` records by BTF kind; and lets `Btf` query types, member offsets, sizes, and structure details. `KIND_*` values follow Linux BTF kind encodings. Missing types or members remain missing rather than receiving invented offsets.

### derive.rs

Collects exploit-relevant derivations from symbols and images: relative symbol addresses, uniqueness checks, the `remove_waiter` patch check, TCP inline check, multicast waiter stack geometry, pselect layout, NF logger registration slot, and credential fields/references. `MULTICAST_5X_*` and `CRED_5X_USAGE_VALUE` are explicit constants or template inputs and should be distinguished from image-derived values and profile policy.

### disasm.rs

Invokes the disassembler and normalizes instruction lines. It recognizes stack frames, direct calls, stack-pointer adjustments, returns, materialized addresses, immediates, and branch-and-link targets. `derive` and `spec` use these helpers as code-layout evidence; successful decoding or a string match alone does not establish device behavior.

### error.rs

`ExtractError` separates generic messages, infeasible pselect layouts, missing required offsets, already-fixed vulnerabilities, and kallsyms recovery failures. `#[error]` defines display text; constructor helpers create variants; `Result<T>` standardizes returns; I/O and UTF-8 failures convert to `Message`.

### fdt.rs

Parses flattened-device-tree structure tokens and node properties, then searches XBL-carried FDT data for kernel physical-load clues. It also parses UEFI memory-map data for a physical kernel load. These firmware/load facts differ from `_text` and runtime mapping.

### iomem.rs

Parses `/proc/iomem` ranges and labels. The lowest `System RAM` start is the DRAM base, optionally lowered through an aligned reserved carveout under the 1 GiB / 64 MiB constraints; the first `Kernel code` start is retained. `load` reports an explicit-path read error. Without a path it tries `/proc/iomem`, `$GHOSTLOCK_HOME/.ghostlock_iomem`, then `/data/local/tmp/.ghostlock_iomem`, and only returns a cached result if a DRAM base was found.

### kallsyms.rs

Parses a text symbol map into name-to-address sets and provides unique address, required unique address, optional relative offset, data symbol, and function lookup. Duplicate addresses are not silently treated as a unique fact; callers handle the missing/error result.

### kallsyms_finder.rs

Searches arm64 kernel images for compressed kallsyms token tables, markers, name spans, and addresses; decodes names and address candidates; optionally checks candidates against a BTF region; and returns a recovered symbol set. This is image scanning, separate from the external System.map reader. The pinned Android common 6.1 generator places a three-byte-per-symbol `kallsyms_seqs_of_names` table between markers and tokens; reported Houji/#798 gap lengths numerically match `align8(3*N)`. This strongly supports a KSE compatibility-gap hypothesis because its local marker probe requires adjacency, but does not prove the observed images’ producer/tag, sequence bytes, or end-to-end cause. See the kallsyms row in the comparison matrix.

### lib.rs

Publicly registers the analysis, boot, BTF, derivation, disassembly, error, FDT, iomem, kallsyms, payload, plugin, report, spec, and symbol modules. It does not orchestrate extraction itself.

### main.rs

Defines CLI arguments and the main control flow: parse inputs, integers, and sizes; open or download boot/OTA sources; select kallsyms sources and recovery; call boot, BTF, FDT, iomem, derivation, analysis, and report modules; write JSON/CONF and diagnostics; and handle plugin descriptor options. Normal profile output checks the CVE-2026-43499 patch state where applicable; `--analysis` records a warning and continues. CLI source order and exit behavior belong to this retired extractor caller.

### payload.rs

Recognizes Android payload magic, opens payload metadata, resolves partition names to slices, and extracts boot/XBL inputs needed for analysis. It adapts the OTA container; it is not the owner of kernel facts or profiles.

### plugin.rs

Parses TSV plugin probe descriptors, field declarations, and hook rows; validates columns, owners, stage availability, defaults, hashes/tokens, and safe IDs; parses constrained literals/specs into typed `ExtractValue`; and returns resolved/unresolved results with diagnostics. The descriptor schema is extension metadata; the retired CLI plugin execution path is not a KSE feature gap.

### report.rs

Projects parsed inputs, BTF fields, symbols, code-derived values, and policy/template values to JSON or canonical flattened HOCON/CONF. It defines output fields and wire paths, route-token combinations, credential templates, plugin blocks, and required-field checks. Profile/route recommendations, fallbacks, and template values must remain distinct from facts; generic KSE fact reports do not own GhostLock's output schema.

### spec.rs

Parses a constrained TSV scan spec: scope, anchor, base, instruction pattern, operand predicates, captures, and scan bounds. It validates specs, decodes kernel code windows, matches ARM64 instruction structure, and extracts register/immediate/memory-displacement/PC-relative values. `resolve_spec` handles the method ladder and result. The data-driven scanner does not itself provide a trusted recipe for every GhostLock field.

### symbols.rs

Declares required/optional kallsyms names, BTF structure fields, and release-to-layout mappings. `resolve_symbols` preserves absent symbols as absent; release-verification functions constrain supported mappings; `resolve_structs` reads field offsets from BTF. These release tables do not automatically inherit facts from neighboring releases.
