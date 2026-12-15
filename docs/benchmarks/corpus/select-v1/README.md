# SELECT benchmark corpus `select-corpus-v1`

固定 12 个样本：PostgreSQL 18 与 MySQL 8.4 各 6 个，覆盖 `TYPICAL_SHORT`、`COMPLEX_LONG` 和 `DIFFICULT_BOUNDARY`。目录内 JSON 是唯一语料声明源；10,000 项长列表的 SQL 主体由声明的 `.sql` 文件承载。测试通过 `SelectCorpusLoader` 读取全部样本并校验数量、方言、类别、结果和改写期望。

## 等价判定

成功样本必须：

1. 由声明方言的 `SqlParser.parseSingle` 解析成 `Ast`。
2. 通过当前 AST 生成规范化 SQL，输出非空且保留声明方言。
3. 按 `expectedRewrite` 修改 AST：
   - `FIRST_PROJECTION`：将第一项替换为 `rewritten`，验证修改可见。
   - `COUNT_ALIAS`：将第一项替换为 `COUNT(*) AS rewritten_count`，验证长列表和聚合改写可见。
   - `NONE`：集合操作样本保留原始查询结构，只验证解析与规范化输出。
4. 改写后再次生成 SQL。

失败样本必须返回 `ParseError`，并按 `expectedErrorCategory` 校验：

- `dialect`：声明方言必须拒绝对方言标识符引用，错误必须带非负源码偏移和非空原因。
- `syntax`：语法错误必须带非负源码偏移、可计算行号和列号。

## 覆盖范围与限制

- 本版本只覆盖当前 ParseJet 已实现的 SELECT 查询族：投影、别名、标识符、字面量、WHERE、JOIN、CTE、窗口、ORDER BY、LIMIT/OFFSET、子查询和 UNION/EXCEPT。
- `COUNT_ALIAS` 样本引用 10,000 个重复投影，用来固定长列表路径；完整 SQL 由 `scripts/generate-select-corpus.py` 复现。
- 真实生产语料尚未入库；不能提供可脱敏样本前，本版本不声明生产语料覆盖。
- 样本不是方言完整语法支持声明；速度比较只能使用所有参与路径共同支持的样本，失败样本单独报告成功率。
- PostgreSQL 和 MySQL 共用 `11-long-list-select.sql` 与 `12-long-list-select.sql` 的长列表文本；二者语法在当前覆盖范围内一致。
- 方言反例使用 MySQL 原生 `LIMIT offset,count` 语法；PostgreSQL 必须拒绝该构造。MySQL 反例使用 PostgreSQL 双引号标识符，MySQL 当前默认语义按字符串字面量处理后续路径并返回解析错误。
