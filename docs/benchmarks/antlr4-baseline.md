# ANTLR4 comparable baseline

## 版本与构建

- ANTLR4 Runtime 和 Maven Plugin 版本：`4.13.2`。
- 语法文件：`src/test/antlr4/com/parsejet/baseline/antlr/SelectBaseline.g4`。
- 生成方式：`mvn test`。ANTLR Maven Plugin 在 `process-test-sources` 阶段生成代码，`build-helper-maven-plugin` 将生成的包目录加入 test sources。
- 运行入口：`src/test/java/com/parsejet/baseline/antlr/AntlrBaselineParser#parseSingle`。

## 覆盖范围

基线覆盖 `docs/benchmarks/select-corpus-v1` 中的 12 个样本和
`docs/benchmarks/dml-corpus-v1` 中的 12 个正反例。PostgreSQL 与 MySQL 共用语法；
语法外的方言差异由 `AntlrBaselineParser` 拒绝：

- MySQL 默认模式拒绝 PostgreSQL 双引号标识符。
- PostgreSQL 拒绝 MySQL `LIMIT offset,count`。
- PostgreSQL 拒绝 DML `LIMIT`；MySQL 默认模式拒绝 `RETURNING`。
- 未完成 `WHERE` / `GROUP BY` / `HAVING` 按 `ParseError` 返回。

PostgreSQL `LIMIT` 方言检查复用本次解析生成的 parse tree，不额外解析一遍 SQL。

## 端到端成本

可比路径包含完整链路：

1. ANTLR lexer 分词。
2. ANTLR parser 构建 parse tree。
3. `AntlrAstBuilder` 遍历 parse tree。
4. 转换为 ParseJet 生产 AST。

后续 JMH 报告不得只统计 `parser.statement()`；token、parse tree 和树转换都计入端到端耗时。

## AST 差异处理

ANTLR 自带 `ParserRuleContext` 不支持生产路径要求的遍历和改写接口。`AntlrAstBuilder` 将 parse tree 一次性转换成 ParseJet `Ast`，再复用 `SqlGenerator.generate()` 与 SELECT 或 DML 对应的 corpus equivalence validator 执行规范化输出、AST 改写和等价校验。该转换成本计入基线，不作为可省略步骤。

## 已知差异

- 生成代码位于 `target/generated-test-sources/antlr4/com/parsejet/baseline/antlr`，只用于测试基线，不进入生产 sources。
- 当前语料的 SELECT 查询尾部、CTE、JOIN、窗口和集合操作由共享语法覆盖；方言差异在入口层显式拒绝。
- `ParseError` 的行号、列号和错误类别按 `06` 号票的校验语义返回；原因是基线归类文本，不模拟 ANTLR 默认诊断输出。
