# IN 子查询设计

## 范围

PostgreSQL 18 和 MySQL 8.4 的共享表达式解析支持 `expr IN (SELECT …)` 和 `expr NOT IN (SELECT …)`，覆盖 SELECT 与 DML 现有的表达式位置。首批支持单个左操作数。行构造器、以 `WITH` 开头的直接子查询、投影列数与名称解析属于后续范围。

## AST 与生成

直接子查询复用 `Expression.Predicate` 和 `Query`。新增 `Predicate.subquery()`，返回 `Optional<Query>`。内部查询走现有 AST 的遍历和改写路径，例如用 `SelectBody.items().set(...)` 替换投影。

生成 SQL 时由谓词为直接子查询加一对括号，并保留 `IN` 或 `NOT IN`。表达式列表中的标量子查询沿用原有表示，该形式保留两层括号。把直接子查询包成一个标量列表元素会改变生成的括号结构，并让调用方无法直接区分右侧查询与列表。

## 解析边界

- `IN (` 后的第一个未加引号的 `SELECT` 启动查询解析。此前被视为列表标识符的 `IN (SELECT)` 将按缺少查询投影处理。
- 带引号的列表项、普通列表以及 `IN ((SELECT …))` 沿用列表解析。既有 `WITH` 输入沿用原路径。
- 直接子查询缺少闭合括号时，在应出现 `)` 的位置报告 `expected ) after IN subquery`。
- PostgreSQL 接受直接子查询顶层的 `LIMIT`。MySQL 8.4 在该 `LIMIT` 关键字处报告方言错误。检查在解析阶段完成。

## 验收

- 用两种方言覆盖 `IN` 与 `NOT IN`，并通过 SELECT 和代表性 DML 用例验证共享路径。
- 通过公开 AST 接口获取内部查询，改写一个投影，生成整条 SQL，再解析核对改写、否定形式和括号结构。
- 对照基准版本验证普通列表、带引号的项、双括号子查询和带标量子查询的混合列表。验证 `IN (SELECT)`、缺少右括号及 MySQL 顶层 `LIMIT` 的错误原因和偏移，并为 PostgreSQL 的 `LIMIT` 添加正例。
- 用 ParseJet 专项测试验收新增语法，运行现有共享语料测试，更新覆盖文档。
