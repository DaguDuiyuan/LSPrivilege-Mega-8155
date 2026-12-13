## ADDED Requirements

### Requirement: ResourceSelector 托管通用来源流程

Host MUST 提供 ResourceSelector，统一展示已有资源、导入和适用 Provider；Provider MUST 只发布类型 T，Selector MUST 在更新 AttackSession preparation 前通过 ResourceLibrary 完成持久提交。

#### Scenario: Extractor 成功发布配置

- **WHEN** Extractor Provider 发布 ProfileDocument
- **THEN** Selector 先把它提交给 ResourceLibrary
- **AND** 仅在提交成功且 generation 仍有效时把 ResourceRef 交给 AttackSession

#### Scenario: 迟到结果

- **WHEN** 已取消或已被新请求取代的 Provider 结果返回
- **THEN** Host 不改变当前 ResourceRef

### Requirement: 文档与大文件分层

ResourceLibrary MUST 管理可索引的 typed resource 与 metadata；ArtifactStore MUST 为 KO、boot image 等大对象提供 stream/path/ref。Host MUST NOT 要求所有对象进入同一数据库。

#### Scenario: 43284 选择 KO

- **WHEN** Provider 产出一个 KO artifact
- **THEN** preparation 保存 ArtifactRef 而非复制完整字节到 Document 数据库
