[English](kse-caller-parity-plan.md) | [简体中文](kse-caller-parity-plan_ZH.md)

# GhostLock 调用者与 KSE 对拍计划（2026-12-04）

> L 级。用户已于 2026-12-04 批准范围受限的测试侧 B 批。此批准不授权生产集成、发布或设备支持结论。

## 现状与基线

- 基线为远端 `origin/main` 提交 `9b51c391f4637efc148543b6175d2895d5b23f36`，位于独立工作树。另一份本地 checkout 是尚未完成且结构不同的重构，不作为本调用者基线。`settings.gradle.kts` 包含 `:app` 与 `:profile-core`。
- App 拥有内置 HOCON profile、`BuiltinProfileCatalog`、`AndroidProfileConfigController` 和 `LegacyProfileConverter`。`app/src/test/kotlin/org/lsposed/lsprivilege/data/` 已测目录、转换、profile 往返及 native document 投影。`:profile-core` 拥有纯合并、解析和导出规则。此基线尚无 KSE 调用者或 KSE Gradle 依赖。
- `tools/extract_rs` 是历史 Rust CLI，可从 boot image 输出 `--format json|conf`。既有 profile 含人工选择的策略值，也可能缺少提取值。仅有 profile 文件不足以证明 exact-image Rust 预期，更不能证明真机结果。
- KSE 是独立仓库，其 `AGENTS.md` 规定 GhostLock 只能消费**已发布的固定 Maven 版本**；首次不可变发布和 GhostLock 集成门仍开放。其隔离 Maven staging consumer 和 A301SO 镜像对拍属于库证据，不是 App 调用者证据。
- 首批 exact-image 候选为 `/Users/nickji/Downloads/A301SO_SoftBank_JP_67.2.A.3.178/img/boot.img`（SHA-256 `5f250c28ecee017fb956180a93a1fc6a22dedb6ecaaad7a6c0f513d3dc202027`，内嵌 `5.15.189-android13-8-00016-g51bba4309aac-ab14546557`）与 local recovered image `/Users/nickji/Downloads/ghostlock-kse-caller-parity-fixtures/issue-798/boot.img`（TB520FU，SHA-256 `754a0703491e2a58417db60d8d96d00f4d90305a13cbef66d37d73c886c4af52`，`6.1.138-android14-11-g2ecae636cf9b-ab14676408`）。两个 release 都列于本基线支持设备表。测试与 inventory 通过 `GHOSTLOCK_CALLER_PARITY_FIXTURES` 环境变量读取这些外置 fixture（默认 `/Users/nickji/Downloads/ghostlock-kse-caller-parity-fixtures`）；本批测试在每次 run 开始时冻结并校验 expected SHA，KSE 调用前后通过同一个打开的文件描述符流式复核；任何不符都 fail closed。Rust oracle、#798 boot 与 archive 均在仓外且不受 Gradle `clean` 影响。KSE 的 `issue-301/boot.img` 是另一份 5.10 输入，绝不能冒充 A301SO。#798 有 Rust BTF 与 Symbol oracle；真实 KSE Symbol 已对两个必需符号返回 `NO_CANDIDATE`，这是仍打开的实测 parity failure。本批不请求 #798 `InitializedObject` 或 StaticData，因此没有 #798 StaticData 终态或对象字节对拍结果；这些对象字段维持 `NOT_RUN`/`NOT_GOLDEN`，等待另行限定请求及独立字段 oracle。

## 目标与约束

1. 在 `app/src/test/kotlin/org/lsposed/lsprivilege/data/` 建立**唯一的测试范围 GhostLock 调用者模拟器** `GhostLockKseCallerSimulator`。同一实现负责查询选择、来源身份、真实 KSE 阻塞调用、报告到 profile 投影、校验与失败封闭。fake 报告驱动失败分支，exact 镜像驱动同一调用者走真实 KSE。它模拟未来调用者，不是生产调用者。
2. Rust 输出只作差分预期，不再作未来生产权威。逐项区分计算出的数值与人工提供的 route、物理装载、cred、模板及 execution 策略值。保持缺失与显式零、来源相对地址与运行时地址的区别。
3. 只有类型化 KSE 终态完整、符合所选策略且可消费，才接纳字段。保留冲突候选和诊断；不得静默选异值 winner、从相邻内核填缺口或发布部分验证的活跃 profile。

非目标：修改 KSE API/engine、Rust 提取器、native 攻击代码、PRIV1/HOCON 格式、内置支持 profile 或 legacy v1 转换；声称旧 Rust 全功能等价、攻击成功或设备支持。尚无实现的物理几何、route 推导及 Code recipe 标 `NOT_IMPLEMENTED`，不可记 PASS。仅来自 profile/人工的策略值标 `POLICY`，不是提取对拍。

## 实施前待裁定

- **已批准的未发布测试依赖例外（2026-12-04）。** 用户知情批准仅在 `:app:testDebugUnitTest` 通过 KSE 明确的本地 staging 目录解析固定 `io.github.nickji2019` `0.1.0-SNAPSHOT` API、engine、Android 三坐标。这是对 KSE `AGENTS.md` 已发布固定版本消费者规则的窄范围、临时例外。不授权 `implementation`、`runtimeOnly`、instrumentation、release/运行时打包、源码替换、入库制品或仓库回退。代价是该 host 测试依赖本机 staging 产物；没有完全相同的本地制品时无法复现，且 snapshot 不是不可变 release。获批不可变 KSE release 可供此测试消费后，移除该例外和 staging 仓库。批准仅限本测试侧批次；生产调用者仍需另行设计、批准。
- 下述具体 API 调用序列与首批字段组按当前 KSE 源码冻结为本测试设计基线；仍在变化的 KSE 工作树不会因此成为生产合同。生产调用者/owner 与依赖另需获批设计和不可变 release。
- 历史 Rust CLI 已对两份固定镜像实跑。六条自动 JSON/conf/analysis 命令及六条镜像/route 强制 CONF 命令均 exit 0，均冻结在下文 inventory；只有无法建立独立预期的字段才标 `NOT_GOLDEN`，不得悄悄缩减请求。

## 文件边界与批次

| 批次／拟改文件 | 改动 | 原因与门禁 |
|---|---|---|
| A — 本计划及 `_ZH.md` | 固定基线、调用者合同、oracle 命令、例外裁定和验证矩阵 | 代码前完成 L 级独立设计审查与用户批准 |
| B — `app/src/test/kotlin/org/lsposed/lsprivilege/data/GhostLockKseCallerSimulator.kt` 及测试类 | 唯一测试侧调用者：请求→KSE→投影→现有 HOCON/parser/native document 校验。fake 终态与 A301SO/#798 真镜像驱动**同一实现** | 不新增生产调用者、不复制投影逻辑；镜像留仓外 |
| B — `app/build.gradle.kts`，仅确有必要时触及 `settings.gradle.kts` | **例外获批后**才在 `testImplementation` 引入固定 staging API、engine、Android 三坐标；显式路径和身份检查，缺件即失败 | 未发布 KSE 不进 production/release 闭包 |
| 后继 — 固定发布版集成 | 针对不可变 Maven 坐标另行设计和实现真实生产调用者，然后直接测试它 | 独立产品门；B 不证明生产调用者存在 |

测试依赖例外和 L 级设计门已于 2026-12-04 经用户知情批准关闭。`GhostLockKseCallerSimulator` 是唯一测试实现，不能称作已经落地的生产调用者。不得形成第二套 profile 权威。

## 数据流与控制流

```mermaid
flowchart LR
    I[精确 boot 镜像与身份核验] --> A[测试侧 GhostLockKseCallerSimulator]
    A --> Q[类型化请求与来源输入]
    Q --> K[KSE 公共阻塞调用]
    K --> R[终态报告与证据]
    R --> P[GhostLock 字段投影与校验]
    P --> H[现有 HOCON/native document owner]
    I --> O[固定主线 Rust CLI]
    O --> C[逐字段差分对拍]
    P --> C
```

当前模拟器将一个保留的只读文件描述符包装为 `ArtifactSource`，在分析前后校验固定 SHA-256，并让 KSE 在同一 source 上按需打开、关闭 positional-read lease。它把同样有序的 caller 请求构造为 `FactQuery`（A301SO 28 项，含 `InitializedObject`；#798 9 项，不含该查询），随后调用 `KernelExtractors.analyzer().analyze(request, listOf(KernelInput.androidBoot(source, BtfTarget.AARCH64_LE, UInt64.fromBits(0))), emptyList())`。这一次阻塞式公共 API 调用会在内部协调 boot-image BTF 与符号提取；当前路径不再单独调用 `KernelBtfConversions`、BTF/Symbol `ProviderCall` 或 StaticData。由于 `FactQuery` 不再携带 caller key，模拟器在每项 query 旁单独保留 key。只接纳 `ExtractionOutcome.Completed` 且可消费、唯一的事实，投影后进入 App 现有 HOCON/parser/native-document 路径。Rust 独立读取同一镜像。地址先记录坐标并按需用 `_text` 归一化。失败、不完整、冲突或不匹配值拒绝测试候选；两侧输出都不改内置目录。

### 首批冻结字段与终态矩阵

| 镜像 | 精确查询字段 | 预期来源与必要结果 |
|---|---|---|
| A301SO | `task_struct.{prio,normal_prio,sched_task_group,pi_lock,pi_waiters,pi_top_task,pi_blocked_on,pid,tgid,atomic_flags,real_cred,cred,comm,tasks,seccomp}`、`route.multicast_waiter.{task_offset,lock_offset}`、`cred.copy_size` | BTF 成员/类型结果须 Completed、逐字段可消费且唯一；逐值比 remote-main 对应 `.conf` 与固定 Rust 数值输出 |
| A301SO | `offset.{init_task,init_cred,empty_zero_page,root_task_group,selinux_enforcing,selinux_blob_sizes,security_hook_heads,slide_nfulnl_logger,slide_boot_id}` | `TEXT_RELATIVE` SymbolLookup 须 Completed/可消费/唯一。Rust JSON `symbols.off_*` 数值需明确坐标归一化；`empty_zero_page` 使用明确归因的 Rust `.conf` 值：由唯一 kallsyms 查询生成的 `47529984`，并要求 KSE SymbolLookup 匹配。不可仅因 JSON 缺键就将此字段标为 `NOT_GOLDEN` |
| A301SO | `cred.initialized`，随后派生 `cred.{caps_offset,caps_count,caps_value,ref0_offset,ref1_offset,ref2_offset,ref3_offset,ref0_image,ref1_image,ref2_image,ref3_image,ref_count}` | StaticData 对象和调用者派生须 Completed/可消费/唯一；逐字段对拍 A301SO Rust `.conf` 中由 BTF 和 `init_cred` 经 `derive_cred_5x` 生成的值。任何必需成员失败都拒绝候选；此来源归因不意味着任意 `.conf` 常量都是 oracle |
| #798 | `task_struct.{prio,normal_prio,real_cred,cred,pid,tgid}` | Rust JSON 提供直接 BTF 数值 oracle（如 `task_prio=132`、`task_cred=2104`、`task_pid=1584`）；真实 KSE BTF 每个必需字段须 Completed/可消费/唯一且投影后相等。缺项是字段失败，不用 profile 补齐 |
| #798 | KSE `TypeSize(cred)` 观察与 Rust/profile `cred.copy_size` | KSE BTF 报告 `sizeof(cred)=176`；GhostLock 旧版 6.x credential payload 合同拷贝 136 字节。仓库初始提交 [`0f7b867`](https://github.com/LSPosed/LSPrivilege/blob/0f7b8676c0085eabedd7d17e69ec24a8479d1d46/src/core/util.c#L312-L321) 已包含 `fill_init_cred_copy`：清零 136 字节、usage 写 1，并在 48/56/64/72/80 写五个 `U64_MAX` capability words。[PR #54](https://github.com/LSPosed/LSPrivilege/pull/54) 后续移植 6.1 时保留此 helper（commit `2b8cd597d122b84c780b07037eabe202e8d4f9fa`）。HOCON 迁移 commit `8d320fad` 将重复值抽成共享 6.x 模板，Rust `conf_cred_6x()` 于 `f424f159` 将其内联。这是旧实现 payload 构造长度/布局，不是目标 `sizeof(cred)`，也不是逐镜像测量。profile 文档明确新设备须用同一目标镜像复核；历史 5.10 本机记录还给出不同的 `copy_size=168`、`caps_offset=40`、`caps_count=5`（[记录](../archive/20261104-2030-43499-5.10-attack-path-adaptation-plan.md#L20-L28)）。Rust JSON 对 #798 没有直接 `cred.copy_size` oracle。因此 #798 分记 176 为 `BTF`、136 为 `POLICY`，不作等值断言，也不把 BTF 尺寸投影为 6.x payload 字段 |
| #798 | `offset.{init_task,init_cred}` | Rust JSON 已给 Symbol oracle `init_task=33486336`、`init_cred=33561192`；真实 KSE 两次都返回 `NO_CANDIDATE`、`complete=false`、零候选且无值。模拟器拒绝该候选，不输出 HOCON/native document；保留此真实 parity failure。本批不请求 initialized `cred` 或 KSE StaticData；对象字段没有终态报告，维持 `NOT_RUN`/`NOT_GOLDEN`，直到另行请求并具备独立字段 oracle |
| 两者 | 物理装载/偏移、所选 route 与 Code 派生 recipe；人工模板/execution 值 | KSE 物理/route/Code 推导仍 `NOT_IMPLEMENTED`，人工值为 `POLICY`。#798 Rust XBL FDT 得 `kernel_phys_load=0xa8000000`，remote-main profile 为 `null`；不可将此 null 当数值预期 |

任一请求字段外层 Failed/Cancelled、不可用/非法/冲突或不匹配，都要观察到拒绝。仅 profile 比较不能把 `NOT_GOLDEN` 变 `MATCH`。

## Rust oracle 与输入记录

历史 CLI 二进制 SHA-256 为 `1ff09810971bb3ce73f45a1b0f9ddcfd0950e1cd13ef4ac09939ee45374f4be7`。冻结运行 manifest 将该二进制哈希与六次 JSON/conf/analysis 运行绑定，全部 exit 0，stdout/stderr 在同目录；但它没有证明二进制由所称源码提交 `9b51c391f4637efc148543b6175d2895d5b23f36` 构建。诊断显示 A301SO 与 #798 分别从嵌入式 pre-6.4 kallsyms 恢复 159,332 和 101,743 个符号。原始证据中保留实际命令/环境、镜像哈希、所用 `--kallsyms`、`--xbl-config`、`--uefi`、`--vendor-boot`、`--phys` 输入/参数。CLI 也可能探测宿主 `/proc/kallsyms`，后续重跑须核同一来源。`--allow-missing` 所填值不算成功提取；`--no-disasm` 会改变范围。先比 JSON 数值事实，再分别看 conf 与 analysis。原始输出保存在 `/Users/nickji/Downloads/ghostlock-kse-caller-parity-fixtures`，位于 Gradle `build/` 外；镜像不提交。

逐字段账本列为：`镜像 SHA`、`字段/路径`、`Rust 来源/值/终态`、`KSE provider/值/终态/证据`、`模拟器投影值/校验`、`结论`。结论用 `MATCH`、`MISMATCH`、`NOT_IMPLEMENTED`、`NOT_GOLDEN`、`POLICY`、`NOT_RUN`。Rust JSON 是其实际输出的直接数值事实 oracle。只有源码可将特定 Rust `.conf` 字段归因到提取或推导路径时，才把该字段作为 oracle：A301SO `empty_zero_page=47529984` 来自唯一 kallsyms 查询；列出的 5.x cred 值由 BTF 与 `init_cred` 经 `derive_cred_5x` 推导。对 #798，`conf_cred_6x()` 将 `cred.copy_size=136` 固定为 6.x 策略；它不是 Rust JSON 直接事实，也不是 KSE BTF `sizeof(cred)=176` 的 oracle。分别记为 `POLICY` 和 `BTF`，不作相等比较。不得推广至所有 `.conf`：固定模板常量及人工选择的 route、physical、cred、template 或 execution 策略值都不是提取 oracle。匹配的 remote-main `.conf` 单独用于 profile 比较。A301SO Rust JSON 给 `struct_mm_struct=992`，但 Rust conf 与 remote-main profile 的 `kernelsnitch.mm_struct_sz=1024`；后者是 profile/配置值，**不是**提取的结构大小。A301SO Rust JSON 无 `pselect_waiter_shift`（推导失败），不能从 profile 推断。Rust analysis 分别建议 A301SO `multicast_waiter (medium)`、#798 `select_stack (high)`；route 选择属 GhostLock 策略，KSE 尚无对应推导。既有 profile 值不自动等同 Rust 计算结果。

### `mm_struct_sz` 的责任边界与真机候选实验

`kernelsnitch.mm_struct_sz` 表示目标内核 `mm_struct` SLUB cache 的实际对象步长，不等同于 BTF 的 `sizeof(struct mm_struct)`。KSE 可以按通用 BTF 能力报告类型大小，供调用者生成候选；**KSE 不负责提取、推导或承诺 `kernelsnitch.mm_struct_sz`**。该值受运行时 cache 构造、附加 `cpumask`、对齐和内核配置影响，属于 GhostLock 的设备运行时准备策略。GhostLock 在有权限时可直接读取 `/sys/kernel/slab/mm_struct/slab_size`；没有可靠值时，由 GhostLock 从结构大小附近生成 64 字节对齐候选，并通过现有准备阶段逐个验证。候选选择、重试、清理和最终 profile 策略均由 GhostLock 负责，不能把 KSE `TypeSize(mm_struct)` 直接投影成 `mm_struct_sz`。

2026-12-04 在 Mondrian、精确内核 `5.10.252-gki-gabcbe4b2bc10` 上做了一次只到准备阶段的隔离实验。设备 sysfs 实测 `object_size=960`、`slab_size=960`、`align=64`、`order=3`、`objs_per_slab=34`。临时 C++ 探针在独立子进程中依次令 `mm_struct_sz` 为 `768`、`832`、`896`、`960`，每项只调用一次 `prepare_kernel_page()`，随后关闭 reclaim socket、memfd 并清空 heap session；未调用 PI route，也未进入 W1/W2/W3：

| 候选 | 推算的 order-3 slab 对象数 | 碰撞发现 | `mm_struct` 扫描与准备终态 |
|---:|---:|---|---|
| 768 | 42 | 成功 | `0xffffffffffffffff`，准备失败 |
| 832 | 39 | 成功 | `0xffffffffffffffff`，准备失败 |
| 896 | 36 | 成功 | `0xffffffffffffffff`，准备失败 |
| 960 | 34 | 成功 | `0xffffff892e3df800`，payload page `0xffffff892e3d8000` 准备成功 |

实验后设备仍为 SELinux `Enforcing`，无探针/LSPrivilege 子进程遗留。该单轮证据证明在这个精确设备状态下，完整准备阶段能够拒绝三个邻近错误步长并接纳 960；它不证明所有内核都可用同一候选范围，也不关闭随机失败率、重复性或设备支持门。未来正式回退逻辑必须把“所有候选失败”报告为无法确定，而不能由 KSE 或调用者静态猜一个值。

### 在线 exact 镜像取证门

每个候选记录 issue/厂商 URL、下载字节数、archive 与 image SHA-256、镜像 release/banner、对应 supported-profile 条目、辅件身份、输入使用权与实际 oracle/提取终态。[#798 issue](https://github.com/LSPosed/LSPrivilege/issues/798) 给出 [boot/UEFI/XBL 附件](https://github.com/user-attachments/files/34453694/boot.and.other.files.zip)；KSE 记录 ZIP 16,834,101 字节、SHA-256 `77a949b7efd8de0bfa0c698a7cf2d917b98e5112c8fa2cd3e2778e0e5b36e156`，boot SHA 见上文。[Redmi K80 #921](https://github.com/LSPosed/LSPrivilege/issues/921) 报告当前 `6.1.157-android14-11-g2de7246565ac-mi` OTA 和先前受支持的 `6.1.138-android14-11-g965475777129-mi`；所报 OTA **同设备但非 exact 受支持内核**。尚无经核验的旧构建 boot URL/hash：记 `NOT_RUN` 且排除。Pixel 与 Sony 其它候选也须各自取得 exact build 文件和哈希；仅机型或内核家族相同不够。只查合法的 issue/厂商来源；exact 身份及 oracle 门通过后才加入矩阵。

## 兼容与失败恢复

本计划不改 profile 或 wire 格式。未来调用者遇输入指纹、来源同核、KSE 终态、约束或 App 校验失败，不发布任何结果；候选仅供现有 profile 处理，不自动列入 supported。不可变版本投入使用后移除可选 staging 测试例外。不增加旧 Rust fallback 或 rollback 副本；批次失败时修正根因并重跑该批门禁。

## 验证矩阵

| 门禁 | 计划命令／观察 | 必达结果及边界 |
|---|---|---|
| 设计 A | 审两份计划、基线 SHA、路径与例外说明；作者自检、非作者 L 级审查 | 已关闭：设计审查与该测试范围的用户知情批准均已记录 |
| App 模拟器 B | `./gradlew :app:testDebugUnitTest` 与 JUnit XML | 调用者测试类 4/4 通过，覆盖 fake 失败、冻结镜像身份拒绝和两份 exact 镜像。完整 App host 套件运行 96 项、3 项失败；主线未改动基线复验同三项失败且信息一致，分别为 exporter bytes、冻结 native-document SHA、profile migration fixture 覆盖数。不可宣称全套通过；结果仅证明 host |
| KSE 制品 B | KSE `verifyIsolatedConsumers verifyPublicationMetadata`、固定版本及 App 测试依赖图 | 初次发现 numbered filesystem conflict copies 位于 `api/build`、`engine/build`、`android/build`；只清理并重建这三处模块 build 后，metadata 与隔离 Java/Android consumer 均 PASS。GhostLock release runtime 无 KSE；debug unit-test runtime 解析三个 staging 坐标 |
| 真实镜像 B | 固定 Rust CLI 证据与真实 KSE 公共入口运行 A301SO、#798 精确镜像 | caller 类已运行两份冻结镜像。A301SO 逐字段对拍通过；#798 直接 BTF 字段及 176 size observation 与各自来源事实匹配，136 payload policy 单独记录。KSE Symbol 对 `init_task`、`init_cred` 均返回 `NO_CANDIDATE`，不匹配 Rust exact 值；保留失败，候选被拒绝。#798 StaticData 本批不请求，因此没有实际终态报告；对象字段维持 `NOT_RUN`/`NOT_GOLDEN`，直到另行请求且具备独立字段 oracle |
| 在线候选 | issue/厂商 URL、archive/image 大小和 SHA、exact release 与 supported 条目 | #798 可纳入；#921 当前 OTA 因非 exact 排除；其它候选在 exact 证据前 `NOT_RUN` |
| 设备支持 | 既有具名冷机真机门、精确 kernel 身份、生效 profile/wire、重复运行和日志归档 | 仅未来声称支持时必需；本计划不运行也不关闭该门 |

纯设计变更不触发产品、NDK、反汇编或真机门。后续实现若触及攻击资源准备或 native/profile wire，按其改动面升级门禁。在线新候选只有取得精确 boot 镜像、可核指纹/release、输入使用权与独立 oracle 后才可加入矩阵；单独版本字符串或 profile 不够。

## 明确保留

`tools/extract_rs` 仅作不改动的历史 oracle；保留 `LegacyProfileConverter` v1 行为、`:profile-core` 合并/导出合同、内置 profile/index、native 攻击代码及 route 表、PRIV1 形状和设备支持状态。KSE 继续独立拥有 API、engine 与发布；不把其源码或二进制收入 GhostLock 仓库。

## 进度

- [x] 读取固定主线模块、旧 CLI、现有测试、设计思想及相关 KSE 约束。
- [x] 在隔离工作树起草双语 L 级设计。
- [x] 在本设计中固定测试侧 KSE 公共 API 调用序列。
- [x] 记录用户对未发布测试依赖窄例外、代价与移除时机的知情批准。
- [x] 完成独立设计审查并获得所选批次的用户批准。
- [x] 实施唯一测试侧模拟器并通过调用者类：4 tests、0 failures/errors/skips。精确输入：A301SO SHA-256 `5f250c28ecee017fb956180a93a1fc6a22dedb6ecaaad7a6c0f513d3dc202027`；#798 SHA-256 `754a0703491e2a58417db60d8d96d00f4d90305a13cbef66d37d73c886c4af52`。
- [x] 每次 run 保持同一只读文件描述符，KSE leases 使用 positional read；KSE 前后流式校验冻结 SHA，wrong-hash 用例验证转换前拒绝。
- [x] 分开观察 #798 BTF `sizeof(cred)=176` 与 GhostLock 6.x payload policy `copy_size=136`。历史依据为 PR #54 commit `2b8cd597...` 的 136-byte 初始化缓冲区与五个全 1 capability words；不声称该值是 #798 的逐镜像实测。#798 `init_task`/`init_cred` KSE 仍为 `NO_CANDIDATE`，对 Rust `33486336`/`33561192` 不匹配，候选拒绝，差异仍打开。
- [x] KSE `verifyPublicationMetadata` 和隔离 Java/Android consumer PASS；先前编号冲突只通过 `:api:clean :engine:clean :android:clean` 清理子模块输出，KSE 根 `build/test-input` 未清理。staging 重发后 GhostLock identity test 复核三个 `0.1.0-SNAPSHOT` 坐标仍解析为同一身份（`sourceCommit=74b0f3cfe958f7d4377196604926b33e8b4d0015`，`sourceTreeState=DIRTY`）。
- [ ] 完整 `:app:testDebugUnitTest` 仍非全绿：96 项中 3 项失败，主线未改动基线复验出相同三项。分别为 `ExporterAgreementTest` bytes 差异、`NativeDocumentEquivalenceTest` frozen SHA 差异、`ProfileMigrationEquivalenceTest` fixture 缺少当前 builtin release；本批未改这些既有测试。

### 测试专用 KSE 双制品 API 适配（2026-12-06）

当前本地 staging 仓库已不再发布独立的 `kernel-symbol-extractor-engine`；其 API 与实现并入 `kernel-symbol-extractor`，另保留独立的 `kernel-symbol-extractor-android` AAR。因此已批准的 `testImplementation` 声明和仓库内容 allowlist 仅指向这两个固定 `0.1.0-SNAPSHOT` 坐标。模拟器将原来的 BTF material 与 Android boot 符号输入映射为一次 `KernelInput.androidBoot(source, AARCH64_LE, 0)` 调用当前阻塞式 `KernelAnalyzer`，由引擎内部完成协调。仍保持完全相同且有序的 A301SO 28 项与 #798 9 项 `FactQuery` 请求、路径和独立 Rust 对比。由于当前 `FactQuery` 不再保存 caller key，测试请求记录单独保留稳定 key。staged identity 门检查两个唯一制品资源、当前 source commit `b5b0c31a8404d8d6f8dfdeccff11547df51b41d9` 和 `DIRTY` 状态。未改生产依赖、profile 值、镜像哈希、字段 oracle 或 acceptance 断言。

## 已授权测试扩围：三条 route 与旧 Rust 全部运行值（2026-12-06）

用户明确将**测试范围**扩至 `select_stack`、`tcp_zerocopy`、`multicast_waiter` 的全部参数，以及旧 Rust 本次运行所有可观察值，包括 `init_task`、`init_cred`、`waiter_off`、`buffer_size`、`compact_waiter`。本节取代上文首批窄字段验收目标与旧的 **39/49** 覆盖简写；原观察仍作为历史证据保留。39 和 49 都不是扩围后的分母。本次只改设计文档；本授权不涉及生产调用者、profile、Rust 提取器、KSE 库或 native 代码。

### 基线样本与分层分母

| 样本 | 身份及实际 active route | 能证明的范围 |
|---|---|---|
| A301SO | 精确 5.15 boot SHA-256 `5f250c28ecee017fb956180a93a1fc6a22dedb6ecaaad7a6c0f513d3dc202027`；内置 active route 为 `multicast_waiter`，无 fallback | 真实 multicast 调用者与活跃 profile 合同。Rust 自动 `--format conf` 同样选 multicast；五个 route 字段为 `waiter_off=96`、`buffer_size=264`、`task_offset=48`、`lock_offset=56`、`compact_waiter=1`。 |
| 另一份本地 A301SO 镜像 | 同一精确 release `5.15.189-android13-8-00016-g51bba4309aac-ab14546557`，但 boot SHA 以 `7c9e` 开头（使用前须冻结完整哈希及路径）；active route 仍为 `multicast_waiter` | 镜像身份独立，但仍属 multicast 路径；不能充当 select 或 TCP active-route 证据，也不能替代 `5f250...` 的 Rust oracle 或模拟器输入。 |
| #798 | 精确 6.1 boot SHA-256 `754a0703491e2a58417db60d8d96d00f4d90305a13cbef66d37d73c886c4af52`；已恢复本地镜像 `/Users/nickji/Downloads/ghostlock-kse-caller-parity-fixtures/issue-798/boot.img`（100663296 字节）；源 archive SHA-256 `77a949b7efd8de0bfa0c698a7cf2d917b98e5112c8fa2cd3e2778e0e5b36e156`；内置 active 为 `tcp_zerocopy`，fallback 为 `select_stack` | 已知 `init_task`/`init_cred` KSE 失败解决后，才能证明内置 TCP/fallback 活跃分支合同。Rust 自动 `--format conf` 选的是 `select_stack`，`waiter_shift=1`，应作为另一份候选。Rust 强制 `--route tcp_zerocopy` 只能佐证 TCP 分支序列化/几何值，不能证明 Rust 自动选路、生产 TCP 成功或设备支持。 |
| 后续精确镜像 | Xiaomi 15 精确 select-primary 镜像及 caller parity 见下文；另一个 TCP-primary 来源候选见最新来源搜索记录 | Xiaomi 15 提供精确 select-primary 的 host caller 证据。Sony Xperia 5 IV 5.10.236 目标仍未取得；Xiaomi Pad 7 Pro 仍为 `NOT_RUN`，等待取得可访问的精确 build boot 镜像并运行 parity。 |

5.10.236 的 `select_stack` profile 属于 Xperia 5 IV；两份 A301SO 镜像都不是该 select 样本。#798 的 Rust select 结果是独立的精确镜像观察，但其生产 profile 以 TCP 为主。后续 Xiaomi 15 条目记录了精确 select-primary profile 和 host caller 运行；它不替代 Xperia 目标。已恢复镜像和 archive 身份见上表及后续条目；不得把 #798 的 select fallback 当作 select-primary 证据。

**先冻结分母，再调用 KSE。** Rust 输出分母冻结在 [`caller-parity-oracle-inventory.jsonl`](caller-parity-oracle-inventory.jsonl)，由 [`caller-parity-oracle-inventory.py`](caller-parity-oracle-inventory.py) 生成并自检。它包含最初六条自动运行的输出对，以及 `/Users/nickji/Downloads/ghostlock-kse-caller-parity-fixtures/caller-parity-oracle-expanded/` 中六条镜像/route 强制 CONF 运行；保留命令文本、输出和 stdout/stderr 精确 hash。共 42 个来源文件，包含 194 行 JSON 路径记录、487 行 CONF 路径记录（七个 route 字段不活跃时显式 `OMITTED`）、144 行 analysis/stderr 原始物理行（1-based 行号、原文、行 SHA-256，可解析 label/value 时一并保存）及 10 行命令记录，共 835 行，不含 header。JSON 行显式记录 `NULL`、`ZERO` 和每镜像 `OMITTED`。强制 route 结果仅代表 extractor 分支序列化，不代表生产调用者选路或设备证据。观测到的强制分支值：A301SO select shift `NULL`、TCP compact waiter `NULL`、multicast `96/264/48/56/1`；#798 select shift `1`、TCP compact waiter `1`、multicast 字段 `NULL`。自动 analysis 对 A301SO 推荐 multicast，对 #798 推荐 select。运行 `python3 docs/analysis/caller-parity-oracle-inventory.py` 重建；缺失输入会失败，审查时生成文件与来源 hash 必须吻合。Rust 未记录的瞬态变量不声称已观察，另由分支结果测试覆盖。测试分母还须从精确 resolver 输入枚举 active/fallback 全 route 字段、公共/分 route execution overlay、KSE 请求事实以及最终 HOCON/PRIV1 所需派生、固定策略和 runtime 输入；不得静默缩小冻结 inventory。route 字段全集为 `select_stack.waiter_shift`、`tcp_zerocopy.compact_waiter`、`multicast_waiter.{waiter_off,buffer_size,task_offset,lock_offset,compact_waiter}`；选为 fallback 时另计 select waiter_shift 投影。

每行记录原始值与归一化值、来源坐标及必要时的 `_text` 基址、presence（`VALUE`、显式 `NULL`、`OMITTED` 或显式数值 `ZERO`）、KSE 外层/字段终态、候选数量与证据、调用者规则与投影值、最终 HOCON/PRIV1 位置和结论。每个值只归一类：**Rust 镜像事实**、**KSE 原始事实**、**GhostLock 调用者派生**、**GhostLock/Rust 固定策略**、**设备运行时输入**或**不可用/不支持**。Rust CONF 常量不自动成为镜像事实。`init_task`/`init_cred` 是镜像相对符号偏移；multicast `waiter_off` 是 Rust 静态反汇编派生，但有注明的常量回退；`buffer_size=264` 与 `compact_waiter=1` 是固定 5.x 策略；6.x `cred.copy_size=136` 是 payload 策略，不等于 BTF `sizeof(cred)=176`；`mm_struct_sz` 是运行时 SLUB 步长，不等于 BTF 类型大小。发生常量回退时单记决策，不记为成功镜像派生。不可用字段与 #798 既有 `NO_CANDIDATE` 仍在分母内。

按镜像、route、层及责任类别报告 `expected`、`observed`、`matched`、`mismatched`、`failed`、`unsupported`、`not_run`、`not_applicable`。`not_applicable` 必须预登记理由，且只从所在层的适用分母排除；`unsupported` 和 `not_run` 必须可见，均不计匹配。Rust 输出覆盖、KSE 事实对拍、调用者投影与最终 profile 相等性分别计数。39/49 之类总数不能替代分层结果，也不能将固定策略算作 KSE 提取覆盖。

### 分阶段测试、失败终态与合同

```mermaid
flowchart LR
    I[精确 boot 与辅件身份] --> O[冻结 Rust JSON CONF analysis stderr 账本]
    I --> K[唯一测试调用者与阻塞 KSE analyzer]
    O --> D[按来源分类对拍]
    K --> D
    D --> R[显式 route 与调用者策略]
    R --> H[现有 resolver 与生效 HOCON]
    H --> B[PRIV1 编解码与 section 对拍]
    D --> F[拒绝候选并保留账本]
    H --> F
    B --> F
```

1. **输入与 Rust oracle。** 检查镜像和辅件哈希、内嵌 release、精确匹配的内置 profile、CLI 源码提交/二进制身份、参数、环境、退出码、stdout/stderr 和宿主 `/proc/kallsyms` 是否参与。捕获自动 JSON/CONF/analysis；有用的强制 route 运行单独标记。先从这些产物和 profile schema 生成完整分母，再调用 KSE。辅件缺失、哈希变化、CLI 意外新增输出或非零退出是输入/oracle 失败，不是缩小分母的理由。
2. **识别与路径选择。** 记录 Rust 三条路径探针、pselect 派生状态和推荐；KSE 仅在当前公共 API 支持时请求对应事实或 Code 证据，否则记 `NOT_IMPLEMENTED`。当前独立的 select-shift 与 multicast waiter-offset Code 调用者派生为 `NOT_IMPLEMENTED`；保留 Rust 值仅作 oracle 观察，不当作 KSE 派生结果。测试调用者 route 由内置/导入 profile 显式给出，并与 `RouteKind`/component catalog 核对。将其与 Rust 推荐比较并记录决策；分歧本身不是 KSE 事实不匹配。不得从内核主版本、符号出现或 Rust 强制参数推断 route。
3. **KSE 事实与调用者规则。** 使用同一只读 source、调用前后 SHA 校验及真实 `KernelExtractors.analyzer().analyze(AnalysisRequest(...), listOf(KernelInput.androidBoot(source, AARCH64_LE, 0)), emptyList())`。KSE 支持的事实请求从冻结分母扩展；保留 `Completed`、`Failed`、`Cancelled`、`NO_CANDIDATE`、`CONFLICT`、不完整、不可消费和多候选状态，不压成 null。逐项比较直接 BTF 成员/尺寸和符号偏移，再测试单独实现的 5.x 初始化凭据派生；独立的 select-shift 与 multicast waiter-offset Code 调用者派生当前均为 `NOT_IMPLEMENTED`，Rust 值只作为 oracle 观察。固定 `buffer_size`、`compact_waiter`、凭据模板、KernelSnitch 和 execution 值只做策略断言与来源归因，不虚构 KSE 查询。纯运行时的物理/CPU/SLUB 值需各自证据，否则保持不可用。
4. **最终生效 profile。** 把已接纳候选送入 App 现有 loader/resolver，纳入共享 include、内置/导入优先级、公共与分 route execution preset、稀疏 override，以及适用时强制的 selected CPUs。用独立构造的预期树比较生效 HOCON 的 release、schema、active/fallback route、全部类型化值及 `NULL`/`OMITTED`/`ZERO`。再通过现有 `Profile.fromValueMap`/`toBinary` 和二进制 parser 对拍 PRIV1 版本、section 与字段 presence、按位保留的 `u64` 值和往返字节；包含 fallback 字段。仅哈希相等或仅数字 flatten 不足为证。必需值、责任决策、校验、序列化或往返任一失败都不发布活跃 profile。
5. **失败探针。** 同一调用者边界注入假报告，覆盖错误镜像/辅件身份、读取期间镜像改变、事实缺失/冲突/不完整、符号坐标冲突、外层失败/取消、非法 route 或分支数量、缺少必需 route 字段、越界/溢出、null 与零混淆、HOCON/PRIV1 不一致。每项断言明确终态且无 HOCON/PRIV1 发布。#798 已知真实 symbol 失败仍记为失败字段并拒绝候选，不能通过排除它让整组测试虚假通过。

### 文件闭包、级别与验收

拟实施批次只能改 `GhostLockKseCallerSimulator.kt`、`GhostLockKseCallerSimulatorTest.kt`，必要时在 `app/src/test/` 增测试专用证据/manifest helper。固定 Rust 原始输出及 #798 boot/archive 留在 `/Users/nickji/Downloads/ghostlock-kse-caller-parity-fixtures`（测试与 inventory 可用 `GHOSTLOCK_CALLER_PARITY_FIXTURES` 覆盖该默认路径），位于仓外且不受 Gradle `clean` 影响。当前不计划修改 Gradle 依赖；若 staged 公共 API 坐标变化，须另行设计依赖闭包及 L 级 build-system 门。不得改 `tools/extract_rs`、`LegacyProfileConverter.kt`、`:profile-core` 规则、内置 assets/index、KSE、native 或生产依赖。旧 `39/49`、28/9 query、4/4 类测试和 96/3 全套结果仍是历史 B 证据，不是扩围结果。

后续如仅在现有公共合同下扩展**测试侧**、不改产品行为，属 M 级：记录动机、受影响测试文件、测试行为差异和验证计划；实施时跑仓库规定的 host/NDK/lint 门及精确镜像聚焦测试，另行注明既有全套基线失败。本双语增补先记录扩围设计。若改生产 route 识别/选择、调用者所有权、运行时策略、公共结构、HOCON/PRIV1 合同或 Gradle 依赖拓扑，则属 L 级，写独立计划并获用户批准后方可编码；若触及攻击路径，还需反汇编与真机门。本测试自身不关闭设备支持门。

| 扩围验收门 | 必需证据 | 通过结论 |
|---|---|---|
| 分母与 oracle | 每镜像冻结 JSON/CONF/analysis/stderr 键和值/决策、完整 route/fallback/execution 字段、哈希、命令及来源的 manifest | 每个预期行有来源分类和终态；没有静默遗漏输出键 |
| route 覆盖 | A301SO 真实 multicast、#798 精确内置 TCP-primary 与 select fallback、Rust 自动 select 及明确标记的强制 TCP 分支；另取 select-primary 精确镜像，#798 若仍不能接纳活跃候选则再取 TCP 镜像 | 分支序列化与自动选路、设备支持明确区分；select-primary 与尚未解决的 TCP 接纳缺口保持开放 |
| 事实与失败对拍 | 同一真实 KSE 公共调用者、类型化字段账本、假报告失败用例与保留的 #798 `NO_CANDIDATE` | 各类别计数与分母一致；必需字段失败时带诊断拒绝 |
| 生效 profile | 完整 resolver HOCON 树、解析后的 PRIV1 section/field/字节比较，包含 presence 语义 | 仅完整校验候选可产生文档；不以仅数字 flatten 或仅哈希断言替代 |
| 范围及门禁 | diff 限于测试闭包；实施时聚焦测试及规定的 host/NDK/lint 结果 | 不声称产品、Rust、KSE、native 或设备支持变更 |

### 已实现的 Rust/KSE/route 账本批次（2026-12-06）

聚焦测试校验冻结的 42 个 Rust 源文件哈希、835 条 inventory 行及稳定行数分解（194 JSON、487 CONF、144 analysis/stderr 原文行、10 条命令）。Inventory source class 仅表示 presence/value 归属状态；此处 `matched` **不代表 KSE parity**。analysis/stderr 与命令行对 KSE fact parity 属 `not_applicable`，只按冻结源记录精确校验。测试分别报告 oracle integrity、KSE fact 计数及 caller/profile route 断言。真实 caller 保留 A301SO 28 条、#798 9 条 query；A301SO 有 27 条可用标量事实，#798 有 7/9 条可用标量事实，并将相对 Rust 值的 `init_task`、`init_cred` 两个 `NO_CANDIDATE` 保留为失败。

测试覆盖六组 image × forced-route CONF 输出的七字段 route 全集，包括 omitted/null 字段。这些断言仅描述 Rust extractor 分支序列化。自动 analysis 推荐（A301SO 为 `multicast_waiter`、#798 为 `select_stack`）、内置 active/fallback 选择、精确符号值及 A301SO multicast 几何分别断言。精确 select-primary 镜像仍为 `NOT_RUN`。

### 生效 route profile 测试切片（2026-12-06）

后续测试只使用生产 `AssetConfigLoader`、`ProfileMerger`、`ProfileResolver`、`Profile.fromValueMap` 与 v2 二进制编解码，对三类显式配置形状进行检查：A301SO 精确 multicast profile；#798 精确内置 TCP 主 route 加 select fallback；以及 Xperia 5 IV 5.10.236 select 主 route。最后一项只测静态 profile/config，镜像提取为 `NOT_RUN`，没有精确镜像 oracle。#798 已有 KSE symbol `NO_CANDIDATE` 结果保持不变；本切片只检查当前基线配置，绝不把它当作已接纳候选。

测试独立手写 route 预期：multicast 五项、TCP 的 compact waiter、Xperia select 的 `waiter_shift=-2`；#798 fallback select 保持 `waiter_shift=1`。测试断言 `execution-tuning.conf` 的全部 22 个数值键（recommended CPU 2 项、heap 3 项、race 4 项、stage 8 项、handoff 5 项）、select/TCP preset 的全部 7 项，以及会话强制的两个 selected CPU。它逐键对比完整数值 execution map、active route 分支存在性、release、fallback 枚举、显式零、遗漏分支、HOCON render/parse 等价性，并检查 active-route schema 可表达字段的 typed `Profile`/PRIV1 编解码往返。明确有一项未对齐：#798 fallback select `waiter_shift=1` 存在于 effective HOCON，却不在 TCP-primary PRIV1 文档中（`WIRE_UNSUPPORTED/NOT_IMPLEMENTED`）。生产 controller 只构造一个 native 文档；`NativeProfileDocument` 仅携带单个 active-route config union，并只序列化该 route section。没有调用路径会切到 fallback route 后重建第二份文档，因此该缺口不计匹配。独立 HOCON probe 验证字符串、布尔值、显式 null、零和遗漏键；这些类型不属于 numeric PRIV1 字段 schema。A301SO 与 #798 profile 源文本包含 `kernel_phys_load = null`，但 Typesafe Config 规范化后的解析 map 会省略 null 值键；测试记录这一解析行为，不声称有效 map 保留了 null。按现有生产路径，null 不能作为有效 map 或 PRIV1 中存在的字段对拍。

这仍是有限测试切片。未对 select-primary 样本执行提取，也未解决 #798 KSE 失败，更不声称设备支持。此处独立对拍了 route 与 execution 配置的全部字段；route 以外的 profile 几何经生产 loader 和 typed wire round trip 保留，而没有再为每个 offset 手写一份重复 oracle。

### 全量 Rust 输出事实分类与扩展 KSE 查询账本（2026-12-06）

测试专用模拟器现已请求每个镜像 Rust JSON 输出的全部数值型 BTF struct 字段（每镜像 33 项），以及九个 Rust JSON symbol 输出所需的所有原始符号。另以 `STATIC_VIRTUAL` 查询 `_text`，对拍 JSON 的 `kimage_text_base`。测试 caller 记录 `unique(loggers) + 0x10` heuristic fallback，并相对 `_text` 归一化；这并不总是 Rust 最终采用的 recipe。启用 BTF 和反汇编时，Rust 会用 `derive_nf_logger_registration` 覆盖初始 heuristic：解析 `nf_logger.type` / `NF_LOG_TYPE_ULOG`，验证 `nf_log_register` dataflow，再计算 `loggers + ulog_value*8`。Rust 只在无 BTF、指定 `--no-disasm` 或代码派生失败时使用 `+0x10`。它不是名为 `loggers_0_1` 的虚构原始 symbol。测试也单独请求仅 CONF 输出的 `empty_zero_page` 符号，该项不在 Rust JSON symbols 对象内。原有 A301SO 28 项和 #798 9 项仍作为基线请求子集分别断言；扩展真实调用分别包含 46 项和 45 项 KSE API 事实，其中另含 `cred` type-size 查询及 A301SO 初始化 credential object 查询。新增 Rust 字段与 symbol 查询不改变候选接纳或 HOCON 投影。

精确镜像上的直接事实结果：

| 镜像 | Rust JSON struct 行 | KSE 匹配 | KSE 缺失 | Rust 显式 NULL | Rust JSON 原始 symbol 输出 | KSE 匹配 / 缺失 |
|---|---:|---:|---:|---:|---:|---:|
| A301SO | 33 | 32 | 0 | 1（`struct_slab_cache`；KSE 也为 `NO_CANDIDATE`） | 8 项直接输出，另有 caller 派生 logger slot | 8 / 0 |
| #798 | 33 | 33 | 0 | 0 | 8 项直接输出，另有 caller 派生 logger slot | 0 / 8（均为 `NO_CANDIDATE`，包括此前已知 `init_task` 和 `init_cred`） |

A301SO 测试 caller 的 `+0x10` logger fallback 为可观察值：KSE `TEXT_RELATIVE(loggers)=45096272`，caller fallback 得到 `45096288`；Rust 的 BTF+disassembly 派生 `off_slide_loggers_0_1=45096280`。二者相差 8 字节，但属于不同 recipe，不是同一算法的数值 mismatch；它表明 caller 缺少 Rust 的 code-derived recipe。账本保留两值及各自 derivation provenance。#798 原始 logger 查询为 `NO_CANDIDATE`，派生 slot 因此缺失。额外的 CONF-only `empty_zero_page` 查询匹配 A301SO 的 `47529984`；在 #798 上为 `NO_CANDIDATE`，Rust CONF 值为 `35454976`。KSE `_text` 的 `STATIC_VIRTUAL` 查询与 A301SO JSON `kimage_text_base` 按位匹配；#798 针对同一 Rust base 的查询为 `NO_CANDIDATE`。KSE BTF `sizeof(cred)=176` 与 Rust JSON `btf_size`（原始 BTF 字节数）及 6.x `cred.copy_size=136` 固定 payload policy 是三件不同的事实。#798 XBL physical load 为 `0xa8000000`，它属于 boot 物理几何，不是 `kimage_text_base` 或 symbol offset。

冻结账本每行现有且仅有一种明确分类：`KSE_QUERY`、`CALLER_DERIVED`、`FIXED_POLICY`、`RUNTIME_REQUIRED`、`DIAGNOSTIC`、`NOT_IMPLEMENTED`、`UNAVAILABLE` 或 `NOT_APPLICABLE`。835 行对应数量依次为 366、60、88、14、154、8、73、72。这些数字是归属/来源分类，不是匹配率。194 条 JSON、487 条 CONF、144 条诊断物理行和 10 条命令继续冻结并校验哈希。所有 analysis/stderr 原文行都以 `DIAGNOSTIC` 保留精确文本、行号和哈希；原文哈希完整性不计入 KSE parity。

测试分别输出 KSE 事实分母。A301SO 的 33 条 struct 均已查询：30 条数值匹配、两个 waiter tree offset 缺失、一个 Rust 显式 null slab member。八个直接 JSON symbol 输出匹配；`_text` `STATIC_VIRTUAL` 与 Rust base 匹配；测试 caller 的 `+0x10` logger fallback 与 Rust code-derived slot 相差 8 bytes；两者 recipe 不同，不是同一算法的数值 mismatch。#798 的 33 条 struct 全部匹配；八个直接 JSON symbol 输出和 `_text` 均缺失，包括此前已知的两个必需 symbol 失败。`btf_size`、XBL physical load、pselect shift、route geometry、credential 和 runtime/profile 决策分别分类；不会将原始 BTF 字节数等同于 type size。KSE caller 尚无 `waiter_off` 与 pselect shift 的 Code recipe，记为 `NOT_IMPLEMENTED`。KSE API 虽声明 `KernelPhysicalLoad`/`KernelPhysicalOffset`，当前 `KernelAnalyzer` 对两者按实现直接返回 `NO_CANDIDATE / physical_layout.value_not_observed`；只有 `PhysicalRegion` 有产值路径，且四镜像未运行 physical query。固定 `buffer_size`/`compact_waiter` 与 credential template 记为 policy；BTF `task_offset`/`lock_offset` 是直接事实；`mm_struct_sz` 需 runtime/device 证据。

2026-12-06 定向命令 `ANDROID_HOME=/Users/nickji/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest` 通过，包含真实镜像、冻结账本分类、forced-route 矩阵和已有调用者失败探针；确认 42 个来源哈希与 835 行分类。未运行全量 app suite，既有基线失败仍按上文保留。

### 新增精确镜像与修正后的账本解析（2026-12-07）

此前的 `835 行 / 487 CONF / 144 条诊断行` 已被本节结果取代。inventory 生成器曾把 expanded `analysis.stdout` 误送入 CONF parser，造成 19 条 analysis 行成为伪 CONF 字段，同时漏记实际 33 条诊断行。现在 expanded analysis stdout 会逐行归档为 `DIAGNOSTIC`。A301SO/#798 原账本仍为 42 个来源文件，但修正后分母是 **849 行**：194 个 JSON field、468 个 CONF field、177 条 analysis/stderr 行和 10 条命令。来源分类数量为：366 `KSE_QUERY`、60 `CALLER_DERIVED`、83 `FIXED_POLICY`、14 `RUNTIME_REQUIRED`、187 `DIAGNOSTIC`、8 `NOT_IMPLEMENTED`、73 `UNAVAILABLE`、58 `NOT_APPLICABLE`。

Mondrian 与 Houji 使用独立的 [`caller-parity-additional-oracle-inventory.jsonl`](caller-parity-additional-oracle-inventory.jsonl)，由同一脚本生成，且不并入 legacy 849 行分母。该文件冻结 31 个来源哈希、564 行：446 条 JSON/CONF field、113 条诊断行和 5 条有 manifest 支持的 Houji 命令。Mondrian `_b` boot SHA-256 为 `9448f9d78460a07a2be3abb71786c75178c2c78a7fb394e3beb8d91fe26a1713`，release 为 `5.10.252-gki-gabcbe4b2bc10`。Rust JSON 的 33 个 struct field 因镜像没有 embedded BTF 全为显式 null；KSE 未返回数值 struct 值，也未虚构 offset。KSE 匹配八个直接 Rust symbol 输出、`_text` base 和 Rust `+0x10` logger fallback（该镜像无 BTF，因此不是 BTF+disassembly code-derived 分支）。仓内没有精确 5.10.252 profile，因此 active-profile 测试为 `NOT_APPLICABLE`。Rust analysis 中等置信推荐 multicast。Forced route CONF 只证明序列化值：select shift null、TCP compact waiter null、multicast fallback `waiter_off=96`、`buffer_size=264`，task/lock offset 为 null；这不代表 profile 支持或真机门禁。

Houji OS3.0.6.0-WNCMIXM SHA-256 为 `ede90c1b2335ea78b9e046a65464d7d5f86364749e6c8c9c80409ee56c16b961`，精确 release `6.1.118-android14-11-gca0ef6d17716-ab13624819` 与内置 profile/index 匹配。扩展调用对拍全部 33 个 struct field，33 项匹配。另保留 10 个缺失的 symbol/base 事实：`init_task`、`init_cred`、`root_task_group`、SELinux enforcing/blob、security hook heads、nfulnl logger、boot ID、`_text` base 和派生 logger slot；数值差异为 0。这与只请求七个 BTF 成员的 KSE smoke 范围不同。KSE `sizeof(cred)=176` 与 Rust 原始 `btf_size=5629622` 分开；6.x `cred.copy_size=136` 仍是固定 payload policy。精确 profile 为 TCP 主 route + select fallback，Rust analysis 高置信推荐 select；测试把两种决策分开断言，不断言 route 支持。Rust 的 pselect shift=1，但当前 KSE API 不能查询代码布局派生，记为 `NOT_IMPLEMENTED`。forced route CONF 单独归档，仍只算分支序列化证据。

真实镜像调用者测试命令为 `ANDROID_HOME=/Users/nickji/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest`，四份镜像下 11 项测试通过，覆盖 route、oracle 哈希和行分类。`python3 docs/analysis/caller-parity-oracle-inventory.py` 已从仓外 fixtures 重建两份 ledger；`git diff --check` 通过。本次未运行全量 app suite。

### 测试专用负向探针与 parity 分母（2026-12-11）

模拟器测试分别断言 Rust source inventory 完整性/分类、KSE 对 Rust 的 struct 与 symbol 事实数量、候选接纳结果，以及最终 HOCON/PRIV1 发布结果。当前精确镜像 parity 计数均为硬断言：A301SO 有 32 个 struct 匹配、0 个缺失、1 个 Rust null，以及 8 个 symbol 匹配；#798 有 33 个 struct 匹配、0 个缺失、0 个 null，以及 8 个缺失的 symbol 事实。#798 的 `NO_CANDIDATE` 仍会拒绝候选，且不产生 HOCON 或 native 文档；打印诊断本身不算通过。

新增 caller 边界探针验证：typed `Cancelled` 结果不产生字段或文档；分析期间镜像被改写时返回 `INPUT_IDENTITY_MISMATCH`，且不产生候选或文档。通过 KSE 公开构造器生成 API 校验通过的合成 `Completed` report，分别包含两个不同候选与单候选但 incomplete 两种事实结果；两者都保留 typed fact terminal/count，并拒绝 HOCON 与 PRIV1。完整合成报告还验证 invalid route 拒绝，并在 HOCON 投影与 PRIV1 往返校验之间注入字节变更；两者均拒绝发布。移除 TCP `compact_waiter` 后仍接纳且保持缺失，证明该项对该 route map 是 optional，并非 required-field rejection。原有 analyzer Failed 和调用前镜像身份不匹配探针继续保留。

定向命令 `ANDROID_HOME=/Users/nickji/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest` 通过。XML 结果：16 项测试，0 跳过、0 失败、0 错误。`git diff --check` 通过。这是四镜像 caller/profile 证据及负向探针，不代表 select/TCP/multicast caller 完整 parity 或真机支持。

通过该模拟器验证 range/overflow 拒绝仍为 `NOT_RUN`：当前模拟器调用 `Profile.fromValueMap`，其数值投影执行 unsigned 转换/默认值处理；range 校验归 `AndroidProfileConfigController` 所有，而模拟器未运行该 controller 路径。App 现有 controller 测试独立覆盖越界值。精确 select-primary 镜像提取仍为 `NOT_RUN`。本地 KSE 暂存身份报告了预期 commit 和 `DIRTY`，但未对 dirty 源码内容做指纹，因此无法确认它与当前 KSE dirty worktree 完全对应。未重建或发布暂存 artifacts。

### 本地 KSE 暂存 artifacts 字节对比（2026-12-11）

父任务只读对比发现，当前 KSE engine 输出 `engine/build/libs/engine-0.1.0-SNAPSHOT.jar` 的 SHA-256 为 `27a14e59a95c8b6ab5fc34cfca1b16e0b310c0185b74d95c670ad1066517ee76`，与 staged `kernel-symbol-extractor-0.1.0-20261212.003321-1.jar` 完全相同。当前 `android/build/outputs/aar/android-release.aar` 的 SHA-256 为 `54627b0885911721d4334b8ca85059e58e4ceebf7dd030f27be771c0ee445c7b`，与对应的 staged Android AAR 完全相同。这证明这些 staged artifacts 与当前本地 build 输出逐字节相等；但没有 build-input fingerprint 将 build 输出追溯到当前 dirty KSE worktree，因此不能确认它们由当前 dirty 源码生成。这些仍是本地 SNAPSHOT 暂存 artifacts，并非不可变的已发布版本。

### Select-primary 精确镜像来源搜索（2026-12-11）

目标完整 release 为 `5.10.236-android12-9-00014-gb97c62c4e7d1-ab13436420`。只读搜索了完整/短格式/后缀，以及 Sony、Docomo、XperiFirm 和 AndroidFileHost 来源，未找到精确 boot 镜像或哈希。[PR #578](https://github.com/LSPosed/LSPrivilege/pull/578) 确认设备与精确 release，并报告作者对 stock boot 做过 offset 对比；但未提供 firmware 版本、镜像 URL 或 digest。[Docomo SO-54C 更新页](https://www.docomo.ne.jp/support/product_update/so54c/) 列有 firmware 版本，却没有将其映射到该内核。[XperiRom 的 SO-54C 目录](https://xperirom.com/devices/SO-54C/SO-54C_NTT_DoCoMo_JP) 同样列出 firmware，但没有内核映射。[KernelSU issue #2953](https://github.com/tiann/KernelSU/issues/2953) 报告的是近似版本（`...gb97c62c4e7b1...`），并非目标精确 release。Sony 服务器上的 `XperiFirm` 流程可能取得 `boot.sin`/`boot.img`，但目前没有证据证明某个具体 firmware 版本匹配。因此 select-primary extraction 仍为 `NOT_RUN`：不把 `.256` 或 `.268` firmware 当作匹配版本，精确 release 与镜像哈希门槛仍未满足。本次未下载 firmware。

### Xiaomi 15 select 主 route 精确镜像调用者 parity（2026-12-11）

本次获批范围仅增加一个测试用精确镜像 case。fixture 为 `dada-os3.0.307.0-WOCCNXM/boot.img`，SHA-256 `ab2d0d00da11e2796a912699f9d83e231b51800e7888d97e01e179bba8eee9bd`。它是 Android boot v4，包含 raw ARM64 Image，镜像中的精确 release 为 `6.6.118-android15-8-gc44b714366cc-abogki519650608-4k`。仓内该 release 的 bundled profile 以 `select_stack` 为主 route，且没有 fallback。该 fixture 是托管来源的独立 `boot.img`；尚未验证其字节与官方 OTA 中 boot 分区等同。

在清理前快照中找到了保存的 Rust CLI。其 SHA-256 `1ff09810971bb3ce73f45a1b0f9ddcfd0950e1cd13ef4ac09939ee45374f4be7` 与此前 `caller-parity-oracle-expanded/manifest.txt` 记录一致。CLI 自报名称为 `lsprivilege-extract`；可用 git 历史将 `91bda87a70672d65abe0fcecb1ce983a63688df3` 识别为删除前最后有效的 Rust 源码树，但没有可复现构建或签名的 binary-to-source 证明，因此不能独立证明此 binary 确由该源码提交生成。JSON、analysis、强制 `select_stack` CONF 均使用精确镜像并以 exit 0 结束；没有使用 `--allow-missing`，也没有显式传入 host/device symbols 或物理地址输入。stderr 报告从镜像恢复了 110,240 个 kallsyms，记录 pselect 调用链和 `shift=-2`；analysis 高置信度推荐 select，同时明确 profile 仍是 unverified candidate。完整 stdout/stderr 与命令保存在 fixture 目录。

现有 simulator 测试使用未改动的本地 staged KSE SNAPSHOT artifacts 处理同一精确文件。测试对照全部 44 个 Rust 数值输出行（struct、symbols、text base 与仅 CONF 输出的 symbol）：41 项与独立 KSE 事实匹配；两个 waiter-tree 事实不可由 KSE 获得（`rt_mutex_waiter.pi_tree`：Rust BTF 值 40；`tree`：Rust BTF 值 0；KSE 两项均为 `NO_CANDIDATE`，complete=true 且 candidate 数为 0）；logger slot 则单独标为不同 recipe。40 与 0 来自 Rust `resolve_structs` 对 BTF member 的解析（包含按 release 选用 `pi_tree`/`tree` 成员名），不来自 Code 派生或固定 policy 常量。测试不会把 KSE 缺项伪造成数值，也不会因此拒绝候选，因为这些额外 facts 不在 active select profile 投影中。

Logger 来源单独检查。KSE 原始 `TEXT_RELATIVE(loggers)` 值为 `34808256`，与 Rust stderr 的 raw logger base 一致。Rust JSON `off_slide_loggers_0_1=34808264` 来自 `derive_nf_logger_registration`：BTF 加 disassembly 确认 `NF_LOG_TYPE_ULOG`（`ulog=1`），再将 raw base 加 8 得到数组项地址。simulator 现有 `+0x10` fallback 得到 `34808272`；它明确不计作 raw parity，也不冒充 Rust 的 code-derived recipe。只有 caller 有独立 ULOG index 证据时，`+8` 才有依据；本测试没有替换 simulator 的 caller policy。

Rust 原始 BTF 字节数（`btf_size=6123650`）、KSE `sizeof(cred)`、6.x 固定 `cred.copy_size=136`、Rust code 派生的 `pselect_waiter_shift=-2`、bundled select route 的 `waiter_shift=-2`，以及任何 runtime/device 几何仍分属不同类别。精确 profile 调用者接纳了一个完整候选，生成的 HOCON 含 active `select_stack` section，且没有合成 fallback section，并通过现有 PRIV1 v2 往返校验。这仅证明 host caller/profile 行为；Rust CLI 自身标记 candidate 未验证，且本次没有运行真机门禁。

定向命令 `:app:testDebugUnitTest --tests org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest` 通过 17 项测试（跳过 0、失败 0、错误 0）。XML：`build/app/test-results/testDebugUnitTest/TEST-org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest.xml`。未重建或覆盖 KSE staged jars。文档更新后 `git diff --check` 通过；没有修改 production caller、KSE 源码、Rust 源码、profile 或 native 代码。

### 测试调用者独立查询 waiter 成员别名（2026-12-11）

调用者不再让 `includeInitializedCred` 决定 waiter 成员名。每个 Rust parity 字段都会对所有镜像分别查询 `rt_mutex_waiter.pi_tree` 与 `pi_tree_entry`，以及 `tree` 与 `tree_entry`。四条原始查询行分别保留 KSE state、complete 标志、candidate 数量、值和 attempt 证据。规范化的 `rust.struct_fields.waiter_pi_tree` / `waiter_tree` parity 行只从 complete 且唯一的结果中选择：仅一个别名可用时选它；两个别名值一致时选其中之一；两个 complete 唯一值不同时保留 `CONFLICT` 规范行并拒绝发布。不使用 kernel-version heuristic，也没有修改 KSE、production、profile 或 Rust 代码。Rust parity 分母仍为 33 条规范 struct 行；每个镜像的 API fact 请求比原来增加两条，A301SO 共 48 条、#798 共 47 条。

真实精确镜像调用的规范 waiter 值与独立 Rust JSON oracle 一致：A301SO `pi_tree=24`、`tree=0`；#798 `pi_tree=24`、`tree=0`；Xiaomi 15 `pi_tree=40`、`tree=0`。这解决了先前 A301SO 两条 waiter 缺项和 Xiaomi 两条缺项。#798 仍因 `init_task`、`init_cred` symbol 查询均为 `NO_CANDIDATE` 而拒绝；Xiaomi 仍被接纳并通过现有 HOCON/PRIV1 检查。合成测试令 complete 值出现 `pi_tree=8` 与 `pi_tree_entry=16` 冲突，保留两条原始记录、将规范结果标记为 `CONFLICT`，并且不生成候选文档。既有 synthetic incomplete-report probe 继续运行。Logger `+0x10` fallback 以及 raw 与 derived 的区分均未改变。

定向命令 `ANDROID_HOME=/Users/nickji/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest` 通过 18 项测试（跳过 0、失败 0、错误 0）。XML：`build/app/test-results/testDebugUnitTest/TEST-org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest.xml`。编译报告既有 test-source Kotlin warnings，测试任务成功。未重建或覆盖 KSE staged artifacts；没有修改 production caller、KSE 源码、Rust 源码、profile 或 native 代码。

### 第二个 TCP 主 route 来源搜索（2026-12-11）

只读搜索发现 Xiaomi Pad 7 Pro（`muyu`）是另一个 TCP 主 route 候选：release 为 `6.1.138-android14-11-g7b9e94e37cfa-mi`，OS build 为 `OS3.0.302.0.WOYCNXM`。上游来源为 [PR #857](https://github.com/LSPosed/LSPrivilege/pull/857)。仓内主 profile 选择 `tcp_zerocopy`，fallback 为 `none`。

该搜索结束时，[small-parts archive](https://download.memeosupdates.com/parts/OS3.0.302.0.WOYCNXM.zip) 的 HEAD/range 请求返回 HTTP 403，也没有找到该精确 build 的独立 boot image，因此 parity 当时为 **NOT_RUN**。[官方 OTA URL](https://bkt-sgp-miui-ota-update-alisgp.oss-ap-southeast-1.aliyuncs.com/OS3.0.302.0.WOYCNXM/muyu-ota_full-OS3.0.302.0.WOYCNXM-user-16.0-a315e1d427.zip) 返回 HTTP 200，报告大小为 8,701,474,072 字节。[FW Atlas](https://fwatlas.com/xiaomi/xiaomi-pad-7-pro/os3-0-302-0-woycnxm-recovery) 独立列出 MD5 `a315e1d42728dc88ac7462be51f97aed`；该列表和 OTA 响应 ETag 均未验证 OTA archive 字节。

#### 后续 boot 恢复及 Rust extraction

之后通过 range read 从官方 OTA 重建精确 boot fixture。OTA manifest 列出 48 个目标为 `boot` 的操作；HTTP range 请求返回 206，响应 body 总计传输 11.8 MB。重建得到 100,663,296 字节的 Android boot v4 镜像，SHA-256 为 `d29ebf6a8cc851895238893200d578f439641db2dce7e9d69cb8d8bde56035c6`，与 OTA manifest 记录的 boot digest 一致。没有下载或验证完整 OTA：未检查完整 archive 的 SHA-256 或 CRC。boot 分区 digest 匹配不代表完整 OTA 已通过完整性验证。

归档 Rust CLI（`lsprivilege-extract`，SHA-256 `1ff09810971bb3ce73f45a1b0f9ddcfd0950e1cd13ef4ac09939ee45374f4be7`）在该精确镜像上运行 JSON、analysis、自动 CONF 和强制 `tcp_zerocopy` CONF；四条命令均 exit 0，未使用 `--allow-missing`，也未传入辅助 symbol/physical 输入。完整 stdout/stderr、命令参数和输出 hash 保存在仓库外：`/Users/nickji/Downloads/ghostlock-kse-caller-parity-fixtures/muyu-os3.0.302.0-WOYCNXM/rust-extractor-oracle/`。JSON 有 33 个数值 struct facts 和 9 个数值 symbol facts。报告 `btf_size=5649430`、`struct_mm_struct=960`、`mm_struct_sz=1024`、`pselect_waiter_shift=1`、`compact_waiter=1`；这些值仍分别属于原始大小、类型大小、runtime policy、recipe 和 route policy。analysis 高置信度建议 `select_stack`，并说明支持仍由固定 CPU 的真机 gate 决定。自动 CONF 选择 `select_stack` 且 `waiter_shift=1`；强制 TCP CONF 序列化 `tcp_zerocopy.compact_waiter=1`。自动建议、强制分支序列化与内置 TCP 主 route 是三个不同决策。

测试专用 caller 通过 KSE public analyzer 处理同一 fixture，并加载内置的 `tcp_zerocopy` 主 route / `none` fallback profile。33 个 Rust struct 数值事实全部匹配。KSE 对 9 个被查询的 profile symbol facts 返回 `NO_CANDIDATE`：`init_task`、`init_cred`、`empty_zero_page`、`root_task_group`、`selinux_enforcing`、`selinux_blob_sizes`、`security_hook_heads`、`nfulnl_logger` 和 `sysctl_bootid`；`_text` 与 raw `loggers` base 也没有候选。Rust logger registration slot 为 raw `loggers + 8`；因 KSE 没有 raw 输入，simulator 的 `+0x10` 派生也没有结果。这些必需 symbol 缺项使 simulator 拒绝 candidate，不输出 HOCON 或 PRIV1。断言清单覆盖 44 条数值行：33 条匹配、11 条不可用；recipe-only 结果不计作匹配。JSON stdout 保留所有 JSON 数值事实，两份 CONF 输出保留各自序列化字段，analysis 输出另行归档。

这是已记录的 KSE symbol parity 失败和 host caller 拒绝结果，不是 TCP 支持证据。本次未修改 profile、production App、Native、KSE 或 Rust 源码。

### 调用者 parity 断言补全与 inventory 扩展（2026-12-11）

Inventory 的七字段 route universe 现使用规范的 `route.*` 路径。先前 A301SO/#798 的 849 行包含错误的无前缀 route 行，并漏掉规范路径下缺失的 key。修正后该 ledger 共 829 行：194 条 JSON field、448 条 CONF field、177 条 diagnostic 行和 10 条命令。Supplemental ledger 同样移除了无前缀行，现共 1,100 行，来自 58 个 source hash：864 条 JSON/CONF field、220 条 diagnostic 行和 16 条命令。每个强制 CONF 的 route 矩阵均有且仅有七条规范 route 行，包含 `OMITTED` 行。

Supplemental inventory 冻结 Mondrian、Houji、Xiaomi 15 Dada、Xiaomi Pad 7 Pro Muyu 四个样本的三条 forced-route CONF 输出。Dada 的 TCP、multicast 以及 Muyu 的 select、multicast 均使用归档 Rust CLI 运行；四条命令 exit 0，运行前后 exact boot image hash 未变化。Dada 与 Muyu manifest 保留新增命令与输出文件名。

调用者测试现在会断言每个关键结果。Mondrian 的 8 个 Rust JSON symbol 与 `_text` 均要求 KSE 结果 complete、唯一且数值完全匹配；logger slot 单独断言。Houji 断言 33 项数值匹配、精确的 11 个 KSE 不可用路径、0 项 mismatch，并要求拒绝候选且不生成 HOCON 或 PRIV1。原始和补充 ledger 中的十八个 image × forced-route 组合均断言七个规范 `route.*` 字段，覆盖 `VALUE`、`NULL`、`ZERO` 和 `OMITTED`。Houji 强制 multicast 明确断言 `buffer_size = null`。测试还会拒绝任一 ledger 中无前缀的 route field。

测试会为两份 ledger 的每一条字段行重新读取对应冻结 JSON 或 CONF 来源，并重新构建 key、value、presence。源 key 不存在时必须得到 `OMITTED`；显式 null、zero、数值和字符串分别比较。KSE 与 caller 所有的字段在 inventory 检查中以 `SOURCE_ROW_REPLAY_ONLY` 结束，这不是 KSE equality claim；policy、runtime、unavailable、unimplemented 与 diagnostic 字段以 `NO_EQUALITY_CLAIM` 结束。独立 caller 测试只对实际发起查询的事实声明 equality。Keyed ownership/parity matrix 将 A301SO、Houji、Dada、Muyu 的代表性字段映射到 `KSE_QUERY`、`CALLER_DERIVED`、`FIXED_POLICY`、`RUNTIME_REQUIRED`、`UNAVAILABLE` 或 `NOT_IMPLEMENTED`，并保持 recipe 比较与数值事实比较分离。

对于通过验证的 A301SO 与 Xiaomi 15 候选，测试将 active-route HOCON 的键和值与对应独立 Rust CONF 对照；随后解码候选的真实 PRIV1 字节，检查 route identity 及每个可编码 active-route 字段是否等于同一独立预期值。测试专用 caller 在编码前把 HOCON route 路径映射为现有 `Profile.fromValueMap` alias。这只是测试 harness adapter，没有改变 production caller 或 profile 格式。必需 symbol 缺失的 #798、Houji、Muyu 仍会拒绝，且不生成 HOCON 或 PRIV1。

规范 route 路径最终生成后，定向命令 `ANDROID_HOME=/Users/nickji/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest` 通过 19 项测试（跳过 0、失败 0、错误 0）。XML：`build/app/test-results/testDebugUnitTest/TEST-org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest.xml`。测试校验所有 source hash、逐行重放每条字段来源，并检查十八个七字段 forced-route 矩阵。运行测试前 inventory 的 SHA-256 分别为 `d9d50d2f7b2f6c094b03754f69de289437718459e04aa5294421323f7b842407`（base）和 `60788b47860a81a24425d8a56a974dee098c2701e55bf0f87d526b792447fe8b`（supplemental）；测试后两个 hash 及两个文件的修改时间均未变化，测试后没有重新生成 inventory。`git diff --check` 通过。这仍是 host-only caller coverage；没有新增 production caller、修改 KSE/Rust 源码、声明 profile supported 或声称通过真机支持门禁。

### C 后六镜像 caller parity（2026-12-12）

KSE C parser 修复后的本地无签名 `0.1.0-SNAPSHOT` 主 JAR 与 Android AAR 已用于 GhostLock 测试。六个 exact-image simulator 都经过相同的 blocking KSE public analyzer 与 caller projection。命令：`ANDROID_HOME=/Users/nickji/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest --no-daemon --console=plain`。结果：19 项测试，失败 0、错误 0、跳过 0。XML：`build/app/test-results/testDebugUnitTest/TEST-org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest.xml`。staged identity 与预期 group/version/distribution/source commit 相同（`b5b0c31a8404d8d6f8dfdeccff11547df51b41d9`、`DIRTY`）；这只是一项测试 caller 证据。

| 精确镜像 | Rust/KSE 数值覆盖 | Caller 终态与剩余差异 |
|---|---|---|
| A301SO | 33 条 canonical Rust struct 行中 32 条非 null 数值匹配，另 1 条为 Rust 显式 null；direct JSON symbol 8/8；可用 scalar fact 27/27 | 接受 candidate，生成 HOCON 和 PRIV1。Caller 派生 logger slot：KSE `45096288`，Rust recipe `45096280`，相差 +8。 |
| Issue #798 | struct 33/33；direct JSON symbol 8/8；`init_task=33486336`、`init_cred=33561192` 均为唯一 KSE 值并匹配 Rust；可用 scalar fact 9/9 | 接受 candidate，生成 HOCON 和 PRIV1。logger slot：KSE `33433888`，Rust `33433880`，相差 +8。 |
| Mondrian 5.10.252 | 无 BTF：33 条 struct 行显式 unavailable/null；Rust JSON symbol 8/8 及 `_text`；logger slot `39389480` 匹配 | 无精确 production profile；route 结果不适用，forced-route 输出仅表示序列化。没有支持性结论。 |
| Muyu | 43 条 Rust 数值行匹配，unavailable 0；raw KSE logger base `34482464` 与 Rust raw base 相同 | 接受 candidate，生成 HOCON 和 PRIV1。KSE caller 派生 slot `34482480`，Rust recipe `34482472`，相差 +8。 |
| Houji | 43/44 数值行匹配，unavailable 0；唯一差异为 logger slot | 接受 candidate，生成 HOCON 和 PRIV1。KSE `33368352`，Rust `33368344`，相差 +8。 |
| Xiaomi 15 Dada | 43/44 数值行匹配，unavailable 0 | 接受 candidate，HOCON/PRIV1 检查通过。raw KSE logger base `34808256`；KSE caller 派生 `34808272`，Rust-derived `34808264`，相差 +8。 |

这些 logger 差值是派生 recipe 的差异，不是 raw KSE base 缺失。Muyu 的 raw base 与 Rust 一致，Dada 的 raw base 也单独取得。Simulator 的 `+0x10` 派生和 Rust 基于 BTF/disassembly 的 `+8` slot 不视为同一算法；测试保留差值诊断，不静默改变 production projection policy。

Physical load 仍为 `NOT_IMPLEMENTED`（#798 的 Rust XBL FDT 声明 `0xa8000000`，bundled profile 为 null）。Route 选择、execution 数值、credential template 与 runtime geometry 仍属于 profile/device policy。`waiter_off`、pselect waiter shift 和相关 Code recipe 仍未实现或由 caller 派生。本次只证明 host 侧 KSE facts 与测试 caller 的 HOCON/PRIV1 行为；production KSE integration、设备支持、runtime 地址、exploit 成功和真机门仍未验证。

### Sony Xperia 5 IV profile oracle caller comparison（2026-12-12）

从 SO-54C 固件包 `64.2.C.2.268` 获取的 boot 镜像大小为 48,246,784 字节，SHA-256 为 `18003a5b5a371c7fdeab3a578f7240149139a62461cdd83f264894d2330d57d1`，内部 release 为 `5.10.236-android12-9-00014-gb97c62c4e7d1-ab13436420`。获取来源和哈希见外部 fixture 的 `ACQUISITION.md`。这只能确认镜像内的 release 字符串。[PR #578](https://github.com/LSPosed/LSPrivilege/pull/578) 未提供 stock boot 镜像哈希，因此不声称此镜像就是生成 PR profile 时使用的固件镜像。

正式 expected-value oracle 是合并进 [PR #578](https://github.com/LSPosed/LSPrivilege/pull/578) 的 Sony 数值 profile，合并 commit `2407e61a`（PR 中创建 profile 的 commit `ac3a740`）。PR 说明 `offset.*` 数值来自设备 `/proc/kallsyms`，并与 stock boot image 逐字节交叉核对。测试将 caller 暴露的十条数值 symbol fact 与 PR profile 对应数值逐项比较：`init_task`、`init_cred`、`empty_zero_page`、`root_task_group`、`selinux_enforcing`、`selinux_blob_sizes`、`security_hook_heads`、`slide_nfulnl_logger`、`slide_loggers_0_1`、`slide_boot_id`。PR #578 的 `task_struct`/`cred` 数值由匹配 kernel source 推导并经设备确认；当前镜像不含 embedded BTF，因此不把它们当作 caller 提取比较行。

真实 GhostLock caller 使用当前获取的镜像运行 KSE analyzer 和 simulator projection。Sony-only simulator logger delta 设为 `+8` 后，十条数值 symbol fact 全部匹配 PR #578 profile 正式 oracle。upstream `main` commit `ca9ff828009997a5454f426820ade5e201e01433` 的 locked Rust 构建（源码 archive SHA-256 `cb1f7e3e7b85f85926ed3665d867c3d1880192fccba8e11c126cccf9ee631a37`，extractor SHA-256 `ff6b2b6849509feeb4ff5052708032eb9065bb48551a1bced966e5003dcfb02c`）仅作为 automation coverage 和数值差异诊断，不作为 expected-value 基线。它覆盖 10/10 条 profile 数值，但 logger 输出 `41489008`，比 PR #578 的 `41489000` 高 8。其 JSON、analysis、自动 CONF 和三条 forced-route CONF 命令均 exit 0。原始输出和逐字段 presence/value ledger 位于仓库外的 `sony-so54c-64.2.C.2.268/rust-remote-main-oracle-ca9ff828/`；早期 `rust-extractor-oracle/` 输出标记为 version-unbound。

logger 比较拆分 raw KSE base 与 caller 派生 slot：raw base 为 `41488992`；PR #578 profile slot 为 `41489000`（`raw + 8`）；Sony simulator slot 为 `41489000`（`raw + 8`）。通用 test-caller 默认值仍为 `+0x10`，它来自历史 Rust extractor heuristic：commit `14fdd008` 中的 `unique(symbols, "loggers").map(|value| value + 0x10)`。独立的 draft [PR #721](https://github.com/LSPosed/LSPrivilege/pull/721) 修改了 5.10 extractor 的 logger 处理。其 Sony forced-select 输出与 PR #578 profile 的逐字段比较归档在外部 fixture `sony-so54c-64.2.C.2.268/rust-pr721-7f07ca5742ffd7b6428b7957b2fc2890076ce107/`：41 个共同字段值相同，9 个不同，另有一个仅 extractor 输出的字段。此 extractor 使用与本测试相同 SHA-256 的 boot 镜像并输出 `slide_loggers_0_1=41489000`；其 no-BTF 路径将固定 `NF_LOG_TYPE_ULOG` index 标为 `loggers + 8`。fixture 也记录 current-main 为 `41489008`。PR #721 在另一张 Xiaomi 12S Pro 镜像上说明修正后的 `loggers + 8` index，并称 main 的 `+0x10` fallback 对该镜像有误。这些结果只支持 Sony test-caller 修正，不能证明 `.268` 镜像就是 PR #578 使用的镜像。PR #721 的 `mm_struct_sz=960` 和不同 credential 值仍是独立诊断，不替代 PR #578 profile 数值。

34 条 BTF 查询行在 KSE 中均不可用，Rust struct oracle 也没有数值；没有伪造任何 BTF 数值。Rust 报告镜像不含 embedded BTF、缺少 `rt_mutex_waiter` BTF type，也没有推导 select waiter chain。KSE 尚不实现 physical-load 提取，Rust 的 `kernel_phys_load=null`；这些记录为 `NOT_IMPLEMENTED`/不可用，不算匹配。Simulator 因必需 facts 缺失而拒绝候选，不产生候选 HOCON 或 PRIV1。

Route 证据与 extractor parity 分开。Rust 自动 analysis 建议 `multicast_waiter (medium)`；自动 CONF 序列化 multicast 值 `waiter_off=336`、`buffer_size=264`、`task_offset=null`、`lock_offset=null`、`compact_waiter=1`。强制 select CONF 的 `waiter_shift=null`；强制 TCP CONF 的 `compact_waiter=null`。这些 forced 输出仅作为 Rust 序列化证据检查。Sony 生产 profile 仍以 `select_stack` 为主 route，`waiter_shift=-2`，无 fallback；其 HOCON parse/render 与 active-route PRIV1 往返作为静态 profile-policy 检查通过。Rust 建议和 host caller 测试都不证明 route 或设备受支持。

focused simulator 测试类命令 `ANDROID_HOME=/Users/nickji/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest` 通过 20 项测试：跳过 0、失败 0、错误 0；XML suite 时间为 18.849 秒（`build/app/test-results/testDebugUnitTest/TEST-org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest.xml`）。Sony 用例比较 10 条 profile-oracle 数值：10 条匹配；旧 Rust remote/main 覆盖 10/10 条，但有一条 logger 差异（`41489008` 对 `41489000`）。其余六个镜像用例保留通用 caller 默认值。没有修改 production caller、profile、Native、KSE 源码或 Rust 源码。

### Sony profile oracle 与 accepted TCP PRIV1 断言（2026-12-13）

Sony 测试现已先将 PR #578 的十条 symbol oracle 显式映射到加载的 bundled profile，再比较 KSE 输出；caller 派生的 logger 行映射到 profile key `offset.slide_loggers_0_1`。测试保留原有 caveat：PR #578 未发布 boot 镜像哈希，因此 release 字符串相同不能证明固件镜像身份相同。

#798 与 Muyu 的 accepted TCP candidate 现会将 active-route HOCON 和解码后的 candidate PRIV1 字节，与各自 forced Rust TCP CONF 比较。预期 `compact_waiter` 分类为序列化的 route policy，与 KSE 提取的 facts 分开。首次定向测试在两个 TCP 用例中都失败：HOCON 为 `route.tcp_zerocopy.compact_waiter=1`，但解码后的 PRIV1 shared `compactWaiter=0`。差异来自 test-only simulator adapter：它将 multicast 和 select 的 compact-waiter 字段映射到 `Profile.fromValueMap` 消费的 shared `compact_waiter`，但缺少对应的 TCP 映射。生产 `ProfileResolver.nativeValue` 会把该 shared key 映射到所选 route 的 `compact_waiter`，`BuiltinProfileCatalog` 也使用相同 canonical shared key。现已让测试 adapter 复现此既有映射；没有修改 oracle、production profile 或 production code。

修复后的 focused 命令 `ANDROID_HOME=/Users/nickji/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest --no-daemon --console=plain` 通过：20 项测试，跳过 0、失败 0、错误 0。XML suite 时间为 17.826 秒，路径为 `build/app/test-results/testDebugUnitTest/TEST-org.lsposed.lsprivilege.data.GhostLockKseCallerSimulatorTest.xml`。断言确认两个 TCP candidate bytes 解码后均为 `compactWaiter=1`；这些仍只是 host 侧 caller/profile 证据，不代表设备支持。
