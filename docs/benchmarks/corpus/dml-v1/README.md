# DML benchmark corpus `dml-corpus-v1`

实际声明 12 个样本：PostgreSQL 18 与 MySQL 8.4 各 6 个，覆盖 `TYPICAL_SHORT`、
`COMPLEX_LONG` 和 `DIFFICULT_BOUNDARY`。目录内 JSON 是唯一语料声明源；测试通过
`DmlCorpusLoader` 读取全部样本，并校验数量、方言、类别、结果和改写期望。
成功样本必须通过 ParseJet、ANTLR4 和 JavaCC 三条路径的遍历、改写和输出等价校验。

## 等价判定

成功样本必须：

1. 由声明方言的 `SqlParser.parseSingle` 解析成 `Ast`。
2. 通过 `SqlGenerator` 生成规范化 SQL，输出非空并保留声明方言。
3. 按 `expectedRewrite` 修改 AST：
   - `FIRST_INSERT_VALUE`：替换第一行第一列的值。
   - `FIRST_ASSIGNMENT`：替换第一条 UPDATE 赋值。
   - `DELETE_WHERE`：替换 DELETE 的 WHERE 条件。
   - `NONE`：INSERT SELECT 保留外层结构，只校验解析与生成；UPDATE 和 DELETE
     样本必须声明 `FIRST_ASSIGNMENT` 或 `DELETE_WHERE`。
4. 改写后再次生成 SQL，并检查声明标记可见。

失败样本必须返回 `ParseError`，并按 `expectedErrorCategory` 校验：

- `dialect`：声明方言必须拒绝对方言专属子句，错误必须带非负偏移和非空原因。
- `syntax`：语法错误必须带非负偏移、可计算行号和列号。

## 覆盖范围与限制

- PostgreSQL 覆盖 INSERT VALUES、INSERT SELECT、UPDATE RETURNING、
  DELETE RETURNING，以及 RETURNING 反例。
- MySQL 覆盖 INSERT VALUES、UPDATE LIMIT、DELETE LIMIT，以及 LIMIT 反例。
- 两个方言共用一条 10,000 行 VALUES 的 INSERT SQL 文本。
- 本版本只覆盖当前 DML 覆盖表中已声明的语句族，不包含 conflict clause、
  bulk UPDATE/DELETE、复合语句或生产语料。
- 基线覆盖与本语料的声明范围一致：同一条 SQL 的成功/失败判定、AST 结构
  改写和生成输出在三条路径上分别校验；基线错误原因文本不需要和 ParseJet
  完全一致，偏移和行列信息必须可计算。
