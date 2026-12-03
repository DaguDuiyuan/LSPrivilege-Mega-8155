## Why

日志v3、LogConnector与自动导出验收。完整迁入的有效设计/范围与验收正文；不是新增实施批。原批准/历史结果按原Beads记录，工具工件齐备不代表实现或门禁通过。

2026-11-28用户纠正未来插件化日志不得继续升级自研LogHub。2026-12-02用户认可自上而下的[Log4j2应用日志系统设计](design.md#logging-library-migration-draft)并授权开始实施：Log4j2是已定框架，最终完全删除LogHub，App是唯一产品日志中枢。最新实施范围只含Host与SDK：Host配置并持有Log4j2链，组件各自Logger；Host控制的RunHost/现有FD输入接入；UI、private file、可选MediaStore、Logcat、活动/结束分享与诊断仍可用。run private file 与 MediaStore 消费同一 run-filtered 产品事件并按相同规则编码，独立异步输出/失败，MediaStore不读private file；share/diagnostic只读private run file已完成稳定前缀。SDK只返回连接Host已配置Context的原生`org.apache.logging.log4j.Logger`；`plugin:api`公开依赖`log4j-api`，隔离ClassLoader共享Host/platform提供的唯一API类身份。批次C包括plugin/host-fixture中全部`PluginLogSink`调用的必要机械适配、相关Host集成测试和`plugin-api-v2` dump更新，不迁移真实插件。插件内部Logger、native callback/FD/stdout/Logcat/file及插件迁移不在本批设计和验收范围；不新增facade、callback、FD helper或插件内部要求。typed执行独立，中央及各sink无固定容量积压。v3/LogConnector及GLLOG2、commitId、barrier只作当前事实与回归来源，非新合同；真机和最终验收门仍开放。

## What Changes

旧计划迁移沿革保留；A可行性、B职责分离、C Host产品链与SDK Logger获取、D真实插件部署的依赖及停止条件见同目录design；旧纯Markdown计划只保留历史。

## Capabilities

历史迁移部分无新增行为delta；原 `skip_specs=true` 仅描述该迁移，现已移除。后继目标结构已获用户认可；跨run与非run的应用级日志、独立sink输出、日志与typed结果分离是新增目标，生产实现和门禁仍未完成。后继行为增量见同目录 `specs/`；不把历史v3语法直接复制为新合同。

## Impact

- `gl-s7q`：P-LOG-X-001 / P-LOG-IO-001：v3双流、独立sink与LogConnector；状态、依赖、批准与实际证据由Beads唯一维护。
- `gl-f47`：P-LOG-IO-001：automatic export 真机与最终产品验收；状态、依赖、批准与实际证据由Beads唯一维护。
- `gl-8dj`：MediaStore provider 调用不可中断；状态、依赖、批准与实际证据由Beads唯一维护。
