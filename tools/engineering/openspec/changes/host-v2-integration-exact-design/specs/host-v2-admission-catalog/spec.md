## ADDED Requirements

### Requirement: 安装目录是权威，Registry 是缓存

Host MUST 将每个插件组内的每个插件版本安装到隔离目录；安装目录 MUST 是已安装事实的权威，Registry MUST 是可持久化且可重建的索引缓存。

#### Scenario: Registry 丢失

- **WHEN** Registry 缓存不存在或损坏
- **THEN** Host 通过扫描各 plugin.conf 重建索引
- **AND** 不要求重新导入插件包

### Requirement: HOCON manifest 与按使用验证

Host MUST 解析每插件一份 plugin.conf；files[].usage MUST 决定文件用途。sha256 缺省或为空时 MUST 跳过摘要检查，非空时 MUST 在文件实际使用前验证。

#### Scenario: 开发者修改未锁定文件

- **WHEN** files 条目的 sha256 为空且开发者修改已安装文件
- **THEN** Host 仍可加载该文件

### Requirement: 多版本与调用域绑定

Host MUST 允许同一 pluginId 多版本并存，并分开保存 global enabled 与 isolation-domain enabled。每个 caller/domain/Operation contract MUST 绑定一个实现；SINGLE EP MUST 绑定一个 contribution，MULTIPLE EP MUST 保留有效列表。

#### Scenario: 两个 Extractor 版本同时安装

- **WHEN** 两个版本都全局启用但一个 domain 只把 Operation 绑定给 43499 caller
- **THEN** 43499 typed proxy 调用 versionCode 2 implementation
- **AND** 其他 domain 可以绑定 versionCode 1 implementation

### Requirement: 产品 UI 持久化 exact enable 与 binding

首闭环 MUST 以最终store持久化单一bundled Diagnose exact Attack/default domain record，而不要求完整管理中心。后续多版本增量中，Host MUST 在真实产品管理/绑定 UI 中展示每个 exact installation 的 global/domain enabled 状态及需消歧的 Operation/Extension/Resource contribution binding，并写回同一store、重启后继续生效。fixture-only state MUST NOT 满足本要求。

#### Scenario: Diagnose 两版本跨重启

- **WHEN** 两个 Diagnose installation 被不同 domain 绑定且 Host 重启
- **THEN** 新 session 继续使用各 domain 保存的 exact version
- **AND** bundled update 不覆盖用户选择
