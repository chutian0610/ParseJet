---
title: ParseJet 多方言 SQL 解析器规格
version: 1.0
date_created: 2026-12-04
last_updated: 2026-12-09
owner: chutian
tags: [architecture, parser, sql, jvm, performance]
---

# Introduction

本规格定义 ParseJet 的首版解析器契约、方言边界、AST 能力、错误行为、资源边界和性能验证方法。目标是让实施者和生成式 AI 可以在没有额外会话上下文的情况下，实现并验证一个面向 JVM、支持 PostgreSQL 与 MySQL、以短 SQL 单次解析延迟为重点的多方言 SQL 解析器。

## 1. Purpose & Scope

本规格规定 ParseJet 首版必须满足的需求、必须遵守的约束、建议采用的实现方向以及可测试的验收标准。

**范围内**：

- 解析 PostgreSQL 与 MySQL 的 SQL 文本。
- 构造可遍历和可改写的有类型 AST。
- 按 AST 所属方言重新生成规范化 SQL。
- 返回带源码位置和原因的解析错误。
- 使用 JMH 验证解析延迟、吞吐、分配和成功率。

**范围外**：

- SQL 语义分析。
- 查询优化或执行。
- 跨方言 SQL 转换。
- 保留注释、空白和原文排版。
- 在首版承诺 PostgreSQL 18 或 MySQL 8.4 以外的版本、非默认 SQL mode 或其他方言。

**目标读者**：ParseJet 的维护者、实施者和基准测试执行者。

**核心假设**：调用者显式选择方言配置；AST 由调用者持有；跨线程修改 AST 由调用者自行协调。

## 2. Definitions

| 术语 | 定义 |
| --- | --- |
| AST | Abstract Syntax Tree，抽象语法树，是可遍历、可改写并可用于生成 SQL 的语句结构。 |
| 方言配置 | 解析前选定的不可变 PostgreSQL 或 MySQL 语法、词法和输出规则集合。 |
| 参考配置 | PostgreSQL 18 默认 SQL 语义或 MySQL 8.4 默认 SQL mode。 |
| 规范化 SQL | 由 AST 生成的保留语义与方言语法信息、但不保留原文空白布局的 SQL。 |
| 改写 | 替换 AST 子树或修改受支持字段后重新生成 SQL 的操作。 |
| 源码偏移 | SQL 输入中从 0 开始的字符偏移量，用于错误定位。 |
| Token | 词法器产出的最小词法单元，包含类型、输入区间和关联文本。 |
| Pratt 解析 | 通过绑定优先级和结合性驱动中缀表达式解析的方法。 |
| 有界前瞻 | 在固定资源上限内读取后续 token 以解决语法歧义。 |
| 回退 | 将词法或解析状态恢复到先前位置后尝试另一条语法路径。 |
| 失败即返回 | 默认解析路径遇到第一个错误时立即停止并返回错误。 |
| SELECT 查询族 | 表达式、JOIN、子查询、CTE、聚合、排序和集合操作构成的查询范围。 |
| DML | INSERT、UPDATE 和 DELETE 数据操纵语句。 |
| JMH | OpenJDK Microbenchmark Harness，用于执行受控 JVM 基准测试。 |

## 3. Requirements, Constraints & Guidelines

### Requirements

- **REQ-001**: 公开解析入口必须接收 SQL 字符串和明确指定的方言配置，返回语句 AST 或带源码偏移及原因的解析错误。
- **REQ-002**: 首版必须提供 PostgreSQL 18 默认语义和 MySQL 8.4 默认 SQL mode 两个参考配置。
- **REQ-003**: 解析结果必须是可遍历的有类型语句 AST。
- **REQ-004**: 调用者必须能替换 AST 子树或修改受支持字段，并把改写后的 AST 重新生成 SQL。
- **REQ-005**: SQL 生成器必须只按 AST 所属方言输出；遇到该方言尚不支持的结构时必须返回明确错误。
- **REQ-006**: 规范化输出必须保留标识符引号、运算符、字面量内容和子句结构中影响语义或方言语法的信息。
- **REQ-007**: 解析错误必须包含源码偏移和原因；行号和列号必须能由偏移计算。
- **REQ-008**: 公开解析入口必须支持多个线程同时调用。
- **REQ-009**: 方言规则必须在解析前确定且不可变；词法游标、token 缓冲、回溯状态和错误状态必须只属于一次解析调用。
- **REQ-010**: AST 不得依赖解析器的临时状态；解析返回后 AST 必须继续可用。
- **REQ-011**: 多语句入口必须能处理多条语句；单语句入口必须拒绝第一条语句之后的额外语句。
- **REQ-012**: 每种参考配置必须维护逐项语法覆盖表，每项包含正例；不支持或明确拒绝的构造必须包含反例。
- **REQ-013**: 解析器必须限制嵌套深度和输入资源；超过限制时必须返回解析错误，不得栈溢出或出现指数级重复工作。
- **REQ-014**: 默认解析路径遇到错误时必须立即返回，不得执行完整错误恢复。
- **REQ-015**: 首版交付顺序必须先覆盖 PostgreSQL 与 MySQL 的 SELECT 查询族，再扩展 INSERT、UPDATE 和 DELETE。
- **REQ-016**: 每次性能结论必须声明 JVM、机器、预热、线程、语料、方言、库版本和语法覆盖范围。
- **REQ-017**: ParseJet、ANTLR4 基线和 JavaCC 基线必须在相同 SQL 输入、方言语义、成功/失败判定和等价可改写 AST 前提下比较。
- **REQ-018**: 性能比较必须以从 SQL 输入到可遍历、可改写 AST 的端到端成本为准；树构建或转换成本必须计入基线。
- **REQ-019**: JMH 基准必须测量短 SQL 平均耗时、短 SQL 采样延迟、复杂长 SQL 耗时、单线程吞吐、多线程吞吐、解析分配量、GC 和成功率。
- **REQ-020**: 性能结果必须分别报告短 SQL 与复杂长 SQL，不得用单一平均值掩盖某一类输入的退化。

### Security Requirements

- **SEC-001**: 不可信 SQL 输入必须受 REQ-013 的嵌套深度、输入大小和重复工作边界保护。

### Constraints

- **CON-001**: 不得通过减少语法覆盖、忽略错误或省略 AST 来提高解析速度。
- **CON-002**: 不得实现语义分析、查询优化、执行或跨方言转换。
- **CON-003**: 不得把注释、空白或原文排版纳入 AST。
- **CON-004**: 不得把 PostgreSQL 18 和 MySQL 8.4 以外的版本或非默认 SQL mode 自动标记为已支持。
- **CON-005**: 不得在没有端到端测量和等价校验的情况下公布相对 ANTLR4 或 JavaCC 的性能倍数。

### Guidelines

- **GUD-001**: 首版建议采用共享手写核心加方言模块：共享词法、语句解析、表达式解析和 AST 组织方式；方言模块定义词法、优先级和专有语法。
- **GUD-002**: 首版建议使用 Java 实现，以获得可分析的 JVM 热路径；实施前可由维护者调整。
- **GUD-003**: 表达式解析建议使用可由方言配置的 Pratt 优先级表。
- **GUD-004**: 优先优化剖析确认的重复扫描、回退和多余分配；SIMD 只能作为测量后的词法实验。
- **GUD-005**: AST 标识符和字面量内容应在节点成形时物化一次；进一步延迟物化必须依据真实遍历、改写和内存占用测量。

### Patterns

- **PAT-001**: 语句入口按语句类型分派。
- **PAT-002**: 表达式解析使用 Pratt 优先级。
- **PAT-003**: 长列表和可重复语法使用循环，而不是递归展开。
- **PAT-004**: 确需试探的规则使用有界回退，并记录可能重复失败的位置。
- **PAT-005**: 常见 ASCII SQL 路径可特化，但必须保留 Unicode、引号、注释和错误路径的正确性。

## 4. Interfaces & Data Contracts

具体类名、包名和模块拆分由实施者决定。实现必须提供下列概念契约。

### Parsing Interface

| 契约 | 必须支持的操作 |
| --- | --- |
| `SqlParser` | 接收 SQL 文本、方言配置和可选解析选项，返回 `Ast` 或 `ParseError`。 |
| `SingleStatementSqlParser` | 接收一条 SQL；发现第一条语句后仍有额外输入时返回错误。 |
| `MultiStatementSqlParser` | 按顺序解析多条语句并保留语句边界结果。 |
| `SqlDialectConfiguration` | 标识参考方言，提供不可变的词法、优先级和语法规则。 |
| `ParseOptions` | 至少承载输入大小和嵌套深度边界。 |

### Result Contract

| 结果 | 必要内容 |
| --- | --- |
| `Ast` | 所属方言配置、恰好一个有类型语句节点，以及遍历和改写入口。多语句入口使用语句包装结果保留每条语句的边界。 |
| `ParseError` | 源码偏移、原因、可选期望构造，以及可计算的行号和列号。 |
| `GenerationError` | 不支持的结构、原因和关联 AST 节点或路径。 |

### AST Contract

AST 必须区分至少以下节点类别，具体类层次由实施者决定：

| 类别 | 覆盖内容 |
| --- | --- |
| 语句 | SELECT、INSERT、UPDATE、DELETE 以及后续纳入的 DDL 或方言专有语句。 |
| 查询 | 投影、FROM、JOIN、WHERE、GROUP BY、HAVING、窗口、ORDER BY、LIMIT/OFFSET、CTE、子查询和集合操作。 |
| 表达式 | 字面量、标识符、函数调用、运算符、CASE、CAST、子查询表达式和其他参考方言支持的结构。 |
| 标识符 | 原始文本、引号形式和所属方言所需的语义信息。 |

AST 节点必须支持遍历和受控修改。每个节点是否公开源码位置由实施者在 API 设计中决定；解析错误必须始终携带位置。

### SQL Generation Contract

| 操作 | 行为 |
| --- | --- |
| 生成规范化 SQL | 使用 AST 所属方言输出语义等价、空白规范化的 SQL。 |
| 拒绝未支持结构 | 返回 `GenerationError`，不静默丢弃节点。 |
| 禁止跨方言输出 | 不得把 PostgreSQL AST 直接输出为 MySQL SQL，反之亦然。 |

## 5. Acceptance Criteria

- **AC-001**: Given PostgreSQL 18 默认语义下的最小 SELECT，When 调用 `SqlParser`，Then 返回可遍历的 AST；修改 AST 后可生成规范化 PostgreSQL SQL。
- **AC-002**: Given MySQL 8.4 默认 SQL mode 下的最小 SELECT，When 调用 `SqlParser`，Then 返回可遍历的 AST；修改 AST 后只能生成规范化 MySQL SQL。
- **AC-003**: Given PostgreSQL 标识符引号或 MySQL 反引号标识符，When 解析并重新生成 SQL，Then 引号形式和标识符语义保持正确。
- **AC-004**: Given 单语句入口和第二条语句，When 解析完成第一条后检查剩余输入，Then 返回带偏移的解析错误。
- **AC-005**: Given 多语句入口和以分号分隔的多条语句，When 解析，Then 返回按顺序排列的多条语句 AST。
- **AC-006**: Given 语法错误，When 解析失败，Then 错误包含源码偏移、原因，以及由偏移计算的行号和列号。
- **AC-007**: Given 并发线程使用同一不可变方言配置，When 同时调用解析入口，Then 所有调用的解析状态互不影响。
- **AC-008**: Given 超过输入大小或嵌套深度限制的 SQL，When 解析，Then 返回解析错误且进程不崩溃。
- **AC-009**: Given 某方言覆盖表中的反例，When 使用该方言解析，Then 返回明确错误且不产出 AST。
- **AC-010**: Given SELECT 查询族样本，When 解析、遍历、改写并重新生成，Then AST 修改可见且输出保持语句语义和方言语法。
- **AC-011**: Given PostgreSQL 专有构造和 MySQL 配置，When 解析，Then 返回明确错误；反向使用 MySQL 专有构造时同样返回明确错误。
- **AC-012**: Given ParseJet、ANTLR4 和 JavaCC 基线，When 执行同一样本，Then 三者的成功/失败判定和遍历、改写、输出校验一致。
- **AC-013**: Given JMH 运行完成，When 汇总结果，Then 报告包含 REQ-019 列出的全部指标，并分别呈现短 SQL 与复杂长 SQL。

## 6. Test Automation Strategy

- **Test Levels**:
  - 单元测试覆盖词法规则、关键词识别、运算符、字面量、表达式优先级和语句构造。
  - 集成测试覆盖解析、AST 遍历、改写和规范化 SQL 输出的完整路径。
  - 端到端测试覆盖 PostgreSQL 与 MySQL 的正例、反例和错误定位。
  - 并发与压力测试覆盖共享配置、调用局部状态、深嵌套、长列表和重复语法结构。
- **Frameworks**:
  - 常规测试必须使用实施语言的主流 JVM 测试框架。
  - 性能测试必须使用 JMH。
- **Test Data Management**:
  - 语法覆盖表是测试数据源；每个正例必须声明方言、期望 AST 行为和规范化输出。
  - 每个反例必须声明期望错误位置类别。
  - 性能语料必须包含可脱敏的真实生产查询、典型短查询和预先声明的困难样本。
  - 困难样本必须覆盖极端嵌套、长列表和歧义路径，并在基准运行前固定。
- **CI/CD Integration**:
  - 每次提交必须运行语法覆盖、错误路径、往返、并发和资源边界测试。
  - 性能基线构建必须在 CI 中可复现；完整 JMH 可按维护者定义的触发策略执行。
- **Coverage Requirements**:
  - 不设定行覆盖率阈值。
  - 已声明的语法覆盖表必须全部执行。
  - SELECT 阶段必须覆盖表达式、JOIN、子查询、CTE、聚合、排序、集合操作和长查询重复结构。
  - DML 阶段必须覆盖 PostgreSQL 与 MySQL 的 INSERT、UPDATE 和 DELETE 正反例。
- **Performance Testing**:
  - 比较前必须证明 ParseJet、ANTLR4 和 JavaCC 支持同一样本集或明确记录排除原因。
  - 不支持样本不得计入失败方的速度优势。
  - 每次报告必须记录环境、版本、预热、线程、语料、方言、覆盖率、分配、GC、成功率和分阶段剖析数据。
  - 对外比较以端到端解析为准。

## 7. Rationale & Context

短 SQL 的单次解析延迟是 ParseJet 的首要目标；复杂长 SQL 也必须保持良好性能。直接构建可改写 AST 可以避免先生成中间语法树再转换的成本，同时使遍历和改写成为公开契约的一部分。

共享手写核心加方言模块是待检验的性能假设，而不是“手写必然更快”的结论。它保留跨方言复用热路径和方言特化边界的机会；真实优势必须由相同语料和端到端 JMH 数据验证。生成器方案保留为比较基线，用于检验 ParseJet 的假设。

PostgreSQL 18 和 MySQL 8.4 默认语义把首版兼容矩阵限制在可验证范围内。先 SELECT 后 DML 的顺序先建立表达式、查询和往返能力，再扩展语句类型。默认失败即返回避免让错误恢复进入成功解析的热路径。

## 8. Dependencies & External Integrations

### External Systems

- **EXT-001**: PostgreSQL 18 SQL 语法文档 - PostgreSQL 词法、表达式和查询语法的权威参考。
- **EXT-002**: MySQL 8.4 SQL mode 文档 - MySQL 默认模式、引号、转义和语法行为的权威参考。

### Third-Party Services

- **SVC-001**: ANTLR4 - 仅作为生成器性能基线，提供 token 到可改写 AST 的端到端比较路径。
- **SVC-002**: JavaCC - 仅作为生成器性能基线，提供同等 AST 构建或转换路径。

### Infrastructure Dependencies

- **INF-001**: 可复现基准机器 - 用于固定 CPU、内存、操作系统、JVM 运行参数和执行环境。
- **INF-002**: 持续集成执行器 - 运行正确性测试、语法覆盖测试和可复现基线构建。

### Data Dependencies

- **DAT-001**: PostgreSQL 与 MySQL 语法覆盖表 - 提供逐项正例、反例、期望行为和方言差异。
- **DAT-002**: 可脱敏生产 SQL 语料 - 提供复杂长查询和重复结构的真实样本。
- **DAT-003**: 合成压力语料 - 提供极端嵌套、长列表、歧义路径和资源边界样本。

### Technology Platform Dependencies

- **PLT-001**: JVM 运行时 - 首版必须在 JVM 上运行；基准必须固定并公开运行时版本。
- **PLT-002**: JMH - 性能测量和延迟采样的一致执行框架。

### Compliance Dependencies

- **COM-001**: 生产 SQL 脱敏要求 - 真实语料入库或发布前必须移除敏感标识符、字面量和业务数据。

## 9. Examples & Edge Cases

### PostgreSQL 标识符往返

```sql
SELECT "user"."id" FROM "user" WHERE "user"."status" = 'active';
```

解析后应保留双引号标识符、字符串字面量、相等运算符和子句结构。规范化输出可改变空白和关键字大小写，但不得丢失引号或改变标识符大小写语义。

### MySQL 标识符与字符串往返

```sql
SELECT `user`.`id` FROM `user` WHERE `user`.`status` = 'active';
```

解析后应保留反引号标识符和 MySQL 字符串语义。生成器必须输出 MySQL SQL，不得改成 PostgreSQL 双引号形式。

### 单语句边界

```sql
SELECT 1; SELECT 2;
```

单语句入口在第一条语句完成后必须报告额外输入，而不是静默丢弃 `SELECT 2;`。多语句入口应返回两条语句。

### 错误定位

```sql
SELECT * FROM WHERE;
```

解析器必须在适当的偏移处返回错误，说明期望的表名或其他构造，并能根据偏移计算行号和列号。

### 资源边界

```sql
SELECT ((((((...1...))))));
```

当括号嵌套超过 `ParseOptions` 上限时，解析器必须返回资源或深度错误，不得因递归下降导致栈溢出。

### 不支持结构

```sql
CREATE TABLE example (id bigint);
```

在仅声明 SELECT 查询族覆盖的阶段，该输入必须返回明确错误。后续纳入 DDL 后，必须按对应方言覆盖表重新判定。

## 10. Validation Criteria

1. REQ-001 至 REQ-011 都有可执行的单元、集成或端到端验证。
2. PostgreSQL 18 和 MySQL 8.4 的语法覆盖表全部执行，且正例和反例结果符合声明。
3. 每个支持结构都能通过解析、遍历、改写和规范化输出验证。
4. 错误样本包含源码偏移、原因和行列定位验证。
5. 并发测试证明方言配置不可变且解析状态调用局部。
6. 深嵌套和输入边界测试证明失败可控且不会栈溢出。
7. ANTLR4 和 JavaCC 基线通过与 ParseJet 相同的等价校验，或明确记录不参与比较的原因。
8. JMH 报告满足 REQ-016、REQ-018、REQ-019 和 REQ-020。
9. 任何性能结论都标注覆盖范围、样本版本、排除样本和环境。
10. 文档中的“支持”仅表示覆盖表已验证的范围，不表示方言完整支持。

## 11. Related Specifications / Further Reading

- [GitHub Issues #1–#11](https://github.com/chutian0610/ParseJet/issues) - 本规格的首版实施任务图。
- [ANTLR4 ParserATNSimulator](https://github.com/antlr/antlr4/blob/dev/runtime/Java/src/org/antlr/v4/runtime/atn/ParserATNSimulator.java) - 自适应预测和回退成本来源。
- [JavaCC Grammar and LOOKAHEAD](https://javacc.github.io/javacc/documentation/grammar.html) - 生成器决策与前瞻机制。
- [OpenJDK JMH Benchmark Modes](https://github.com/openjdk/jmh/blob/master/jmh-samples/src/main/java/org/openjdk/jmh/samples/JMHSample_02_BenchmarkModes.java) - 基准模式与测量方法。
- [PostgreSQL 18 SQL Syntax](https://www.postgresql.org/docs/18/sql-syntax.html) - PostgreSQL 参考语法。
- [MySQL 8.4 SQL Mode](https://dev.mysql.com/doc/refman/8.4/en/sql-mode.html) - MySQL 参考模式和默认语义。
