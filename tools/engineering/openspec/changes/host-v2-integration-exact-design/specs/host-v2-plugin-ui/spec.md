## ADDED Requirements

### Requirement: Attack UI is provided by the plugin or explicitly selects a Host template

AttackDefinition MAY contribute one or more selectable UI profiles. It MAY explicitly select the minimal Host terminal template when no dedicated profile is needed. Host MUST NOT silently substitute a profile or impose a new decision/control-flow contract. Host owns the outer attack selection page and unified Run entry while the AttackSession/core owns preparation and execution semantics.

#### Scenario: graphical 与 terminal profile 共存

- **WHEN** 一个 Attack 提供 graphical 与 terminal 两个 UI profile
- **THEN** 用户可切换 profile
- **AND** core AttackSession preparation 不随 UI-local state 一起丢失

### Requirement: Attack UI embeds ResourceSelectors and Provider UI on demand

An Attack UI MAY embed zero or more ResourceSelectors according to its own inputs. Each selector MAY expose existing indexed resources, import, and applicable Provider contributions. Provider UI is invoked only after the user chooses that Provider; a Provider MAY provide its own Compose input UI and only publishes T. ResourceLibrary persistence and selection SHALL be handled by the selector/Host managed library.

#### Scenario: Extractor 需要分析选项

- **WHEN** 用户选择 Extractor Provider
- **THEN** Selector 嵌入其文件选择与分析选项 UI
- **AND** Provider 发布 T 后由 Selector 自动保存

### Requirement: 标准 Compose Multiplatform 环境

Host MUST 为插件 UI 提供 Compose Multiplatform、标准 AndroidX owners、theme/window/locale 与资源访问环境。Fluent MUST 是推荐且可直接使用的 i18n 方案，但不得成为插件强制依赖。

#### Scenario: 插件使用其他 i18n 库

- **WHEN** 插件不调用 Fluent SDK
- **THEN** Host 仍加载其标准 Compose UI 与资源

### Requirement: Runtime overlay separates decision, logs and final result

Host MUST allow the selected AttackUiProfile to present a final result only from a delivered OperationOutcome; any later decision/log component remains distinct from R. RunInfrastructureFailure MUST be surfaced separately through the current AttackUiScope and MUST NOT invoke onResult. Decision and log components are not required for the first Diagnose loop.

#### Scenario: Later Diagnose decision increment waits for Continue

- **WHEN** Diagnose local preflight publishes its Continue/Stop state
- **THEN** the overlay shows that state and scoped logs without a final report
- **AND** only Continue starts the bound Container
