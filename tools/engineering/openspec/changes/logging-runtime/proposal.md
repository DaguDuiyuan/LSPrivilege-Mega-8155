## Why

日志v3、LogConnector与自动导出验收。完整迁入的有效设计/范围与验收正文；不是新增实施批。原批准/历史结果按原Beads记录，工具工件齐备不代表实现或门禁通过。

2026-11-28用户纠正未来插件化日志不得继续升级自研LogHub。2026-12-02用户认可自上而下的[Log4j2应用日志系统设计](design.md#logging-library-migration-draft)并授权开始实施：Log4j2是已定框架，最终完全删除LogHub；核心攻击、提取器、UI和插件等组件各有logger；App Log4j2是唯一产品日志中枢，按App接收顺序分发已接入的run和非run事件至UI、private、可选MediaStore和Logcat独立输出。随后用户纠正插件owner：SDK直接提供接入Host已配置Log4j2环境及获取Logger的能力，插件自行创建、命名、持有JVM/native logger；Host不逐条代理、注入或解析普通插件日志。native推荐callback注入插件自己的库，FD可经可选SDK helper/collector回写插件logger；其它独立调试输出不会自动进入产品日志。只有Host控制的RunHost transport由Host保留序号/完成/incomplete/drain并以自身RunHost logger写入App链。callback的实施批次待裁定，不从推荐路径推定C或D范围；现有生产代码尚未实现该插件目标。typed执行独立；中央及各sink无固定容量积压。现有v3/LogConnector及GLLOG2、commitId、barrier是当前事实与回归来源，不自动成为新合同；单份应用文件仍是待测建议。各生产批保留原设计审查、适用验证与真机门，不因目标认可标为PASS。

## What Changes

旧计划迁移沿革保留；按产品结果、事件和进程边界、职责、最小机制、实施批次修订同一目标设计。A设计与可行性、B执行/日志职责分离、C单一日志链切换并删除LogHub、D待v2部署后接线的依赖及停止条件见同目录design；callback批次仍开放，旧纯Markdown计划只保留历史。

## Capabilities

历史迁移部分无新增行为delta；原 `skip_specs=true` 仅描述该迁移，现已移除。后继目标结构已获用户认可；跨run与非run的应用级日志、独立sink输出、日志与typed结果分离是新增目标，生产实现和门禁仍未完成。后继行为增量见同目录 `specs/`；不把历史v3语法直接复制为新合同。

## Impact

- `gl-s7q`：P-LOG-X-001 / P-LOG-IO-001：v3双流、独立sink与LogConnector；状态、依赖、批准与实际证据由Beads唯一维护。
- `gl-f47`：P-LOG-IO-001：automatic export 真机与最终产品验收；状态、依赖、批准与实际证据由Beads唯一维护。
- `gl-8dj`：MediaStore provider 调用不可中断；状态、依赖、批准与实际证据由Beads唯一维护。
