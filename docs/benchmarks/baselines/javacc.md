# JavaCC comparable baseline

## 版本与构建

- JavaCC：`7.0.13`；`javacc-maven-plugin`：`3.1.0`。未使用 JJTree，因此没有 JJTree 生成树或 visitor 路径。
- 语法文件：`src/test/javacc/SelectBaseline.jj`。
- 生成方式：`mvn clean test`。插件在 `process-test-sources` 阶段生成 parser 和 token manager 到 `target/generated-test-sources/javacc`，该目录通过 `build-helper-maven-plugin` 加入 test sources。生成类只编译到 `target/test-classes`。
- 运行入口：`src/test/java/com/parsejet/baseline/javacc/JavaCcBaselineParser#parseSingle`。
- 单独校验：`mvn -Dtest=JavaCcCorpusEquivalenceTest test`。

## 语法动作约束

JavaCC 7.0.13 使用自己的 Java 动作解析面，先解析 `.jj` 再生成 Java 源码。
修改语法动作后立即运行 `mvn clean verify`，让 generator、test compile 和 corpus
equivalence 在同一个门禁中确认兼容性。

在动作中调用生产 AST 容器时，使用显式 cast、普通 `for` 循环和目标对象参数。
例如 JavaCC 接受 `((InsertStatement) statement).addReturning(returned)`；
对同一入口使用 `statement::addReturning` 或 pattern-matching `instanceof`
会在 `.jj` 解析阶段失败。生产代码和手写测试仍可使用现代 Java 语法；限制只作用于
`.jj` 的动作解析面。

可选语法分支必须包含 token expansion。只包含 Java action 的 `[ ... { action; } ]`
会被判定为空匹配；把 action 放到已有 token production 之后，或让 production 自身
从 `RETURNING` 这类 token 开始。

## 覆盖范围

基线运行 `docs/benchmarks/corpus/select-v1` 和 `docs/benchmarks/corpus/dml-v1`
的全部正反例。SELECT 语料有 12 个样本；DML 语料有 12 个样本，包括 INSERT VALUES、
INSERT SELECT、UPDATE、DELETE、PostgreSQL `RETURNING`、MySQL `LIMIT`、方言反例和
不完整 DELETE。语法覆盖语料用到的投影、CTE、JOIN、表达式、`IN`、窗口、排序、
LIMIT/OFFSET、集合操作、10,000 项投影列表和上述 DML 语句族。这不是两个方言的完整语法。

MySQL 默认模式将双引号内容视为字符串；语料中的 `"user".id` 因字符串后接限定符而报错，`FROM "user"` 也不能把字符串作为表名。PostgreSQL 拒绝 `LIMIT offset, count` 和 DML `LIMIT`；MySQL 默认模式拒绝 `RETURNING`。未完成的 `WHERE` 和 `GROUP BY`，以及缺少 WHERE 后表达式的 DELETE，由生成 parser 返回语法错误。错误转换为带源码位置和原因的 `ParseError`。

## 端到端成本与 AST

一次 `parseSingle(sql)` 创建 JavaCC parser，按需由 token manager 分词，并由生成 parser 的语法动作直接构造 ParseJet 的 `Statement`、`Query`、`Expression` 等可改写 AST 节点。返回 `Ast` 之前不会调用 ParseJet 的解析器。测量必须包含创建 parser、分词、语法分析和所有 AST 构建动作，不能只测 token manager 或跳过 AST。

JavaCC 默认不生成 ANTLR 风格的 parse tree；本基线选择在语法动作中直接构造生产 AST，因此不使用 JJTree。ANTLR4 基线先生成 parse tree，再转换为相同的生产 AST。两个入口最终都由 SELECT 或 DML 对应的 corpus equivalence validator 校验成功/失败判定、规范化输出、遍历与改写；各自实际的构树成本均应计入 JMH 端到端测量。

生成源码只属于测试基线。后续性能报告应分别披露两条生成器路径的构树方式，不把实现差异当成已经测得的速度结论。
