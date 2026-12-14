## ADDED Requirements

### Requirement: 零内置插件是合法产品状态

Host MUST 在没有 bundled plugin 时完成启动并展示空的攻击目录；它 MUST NOT 把已删除的 diagnostic-v1 模块、seed archive、专用 loader 或 Gradle/CMake 直接装配当成 v2 兼容要求。

#### Scenario: 当前构建不含内置后端

- **WHEN** APK 中没有任何 bundled plugin archive
- **THEN** Host 进入可用状态且 Attack 列表为空
- **AND** Host 不尝试调用 diagnostic-v1 特殊路径

### Requirement: 内置与外置使用同一路径

未来新增的 builtin plugin MUST 先生成标准插件包，再由与外置包相同的 installer、Registry、activation、classloader 与 runtime 路径消费。

#### Scenario: 首次安装含内置插件

- **WHEN** APK assets 中提供一个标准 v2 plugin package
- **THEN** Host 通过统一 installer 安装它
- **AND** 后续运行不区分其最初来自 APK 还是用户导入

### Requirement: Diagnose v2 是真实首个 bundled Attack

Host MUST 从真正 `bundled-plugins/diagnose` product package 加载 API-v2 Attack contribution。它 MUST NOT 用 host fixture、legacy BackendCatalogProjection、diagnostic-v1 entry、special RunHost loader 或 compatibility facade 代替。

#### Scenario: Product opens Diagnose preparation

- **WHEN** bundled Diagnose v2 已经由统一 installer 安装且 exact domain binding 有效
- **THEN** Host 从普通 Attack contribution 列表打开其 AttackSession/UI
- **AND** 不调用 diagnostic-v1 production path
