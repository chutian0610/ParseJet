# SELECT JMH 测量

## 2026 年 12 月 7 日测量结果

测量提交为 `3741dfa`。GitHub Actions 的 Ubuntu 24.04 x86-64 托管 runner 提供
4 个逻辑 CPU，处理器为 Intel Xeon 6975P-C，使用 Temurin 17.0.21.1+2。
36 个 Maven 测试全部通过。三条解析路径各正确解析 8 条正例、拒绝 4 条反例。
完整表格、原始 JSON、运行日志和语料哈希见 [Actions 运行及产物][run]。

### 平均耗时和短 SQL P99

| 样本 | 指标 | ParseJet | ANTLR4 | JavaCC |
| --- | --- | ---: | ---: | ---: |
| PostgreSQL 短 SQL | 平均 µs/op | 0.399 | 4.218 | 6.825 |
| MySQL 短 SQL | 平均 µs/op | 0.413 | 4.390 | 7.113 |
| PostgreSQL 短 SQL | P99 µs/op | 0.715 | 8.352 | 23.936 |
| MySQL 短 SQL | P99 µs/op | 0.959 | 7.360 | 24.032 |
| PostgreSQL 复杂 SQL | 平均 µs/op | 3.143 | 38.270 | 25.738 |
| MySQL 复杂 SQL | 平均 µs/op | 3.213 | 38.901 | 25.884 |
| PostgreSQL 集合操作 | 平均 µs/op | 0.739 | 5.887 | 8.530 |
| MySQL 集合操作 | 平均 µs/op | 0.719 | 6.011 | 8.587 |
| PostgreSQL 10,000 项投影 | 平均 ms/op | 0.331 | 11.252 | 5.607 |
| MySQL 10,000 项投影 | 平均 ms/op | 0.333 | 11.285 | 4.880 |

两条短 SQL 中，ParseJet 的平均耗时约为 ANTLR4 的 1/10.6、JavaCC 的 1/17.2。两条复杂
SQL 中，ParseJet 的平均耗时约为 ANTLR4 的 1/12.1、JavaCC 的 1/8.1。JavaCC 的 MySQL
长列表两次 JVM 进程的平均耗时分别为 5.93 和 3.83 ms，该样本的差距受运行波动影响较大。

### 复杂 SQL 吞吐与分配

| 样本 | 指标 | ParseJet | ANTLR4 | JavaCC |
| --- | --- | ---: | ---: | ---: |
| PostgreSQL | 单线程，千次/s | 323.0 | 25.8 | 39.0 |
| PostgreSQL | 四线程，千次/s | 752.4 | 58.9 | 102.7 |
| MySQL | 单线程，千次/s | 312.7 | 25.4 | 38.5 |
| MySQL | 四线程，千次/s | 746.6 | 57.7 | 106.7 |
| PostgreSQL | 单线程平均耗时组，B/op | 13,608 | 90,336 | 66,112 |
| MySQL | 单线程平均耗时组，B/op | 13,616 | 90,380 | 66,112 |

ParseJet 在两条复杂 SQL 上从 1 线程到 4 线程的吞吐分别提高 2.33 倍和 2.39 倍。
短 SQL 的每次解析分配约为 1.7–2.0 KiB，ANTLR4 为 11.8–11.9 KiB，JavaCC 为 44.8 KiB。
完整报告同时记录各组的 GC 次数和时间。固定计时时间内各路径完成的操作数不同，
比较每次解析的内存成本时使用 B/op。

### 阶段剖析

解析调用栈在两个方言的短 SQL 和复杂 SQL 上采样。日志可分别看到词法入口、
解析器及 AST 构造路径，例如 ANTLR4 的 `LexerATNSimulator` 和 `AntlrAstBuilder`、
JavaCC 的 `SelectBaselineTokenManager` 和生成解析器，以及 ParseJet 的
`SqlParser.Lexer` 和 `SqlParser.Parser`。

在预构造的生产 AST 上，10,000 项投影的遍历耗时约 4.1 µs，生成 SQL 约 224–232 µs。
首项改写探针耗时约 1.8 ns，只测替换已经创建的节点。调用栈提供热点线索，AST 探针各自计时。

这些数据来自一次托管 runner 运行和固定的 8 条成功样本。语料尚无真实生产查询或接近
深度上限的极端嵌套，结果只描述已测样本。

## 复现

推送名称匹配 `codex/benchmarks/**` 的分支会自动运行。也可以在
GitHub Actions 的 **SELECT JMH** 页面选择分支，点击 **Run workflow**。
普通 PR 和 `main` 由 CI 运行 `mvn clean verify`，不重复执行长耗时基准。
工作流运行在一台 `ubuntu-24.04` 托管 runner 上，先执行 `mvn clean verify` 校验
ParseJet、ANTLR4、JavaCC 对 12 个样本的结果，再测量其中 8 个成功样本。
四个预期报错样本只参加等价与拒绝判定，不纳入成功解析的耗时。
成功样本还会比对三条路径生成的规范化 SQL 和改写后的 SQL。

完成后下载 `select-jmh-<commit>` artifact，包含：

- `report.md`：按 SQL 类别、方言和解析器列出成绩、误差、分配和 GC；
- `short-average.json`、`short-sample.json`：短 SQL 平均耗时与采样延迟；
- `long-average.json`、`long-throughput-{1,4}.json`：复杂及边界 SQL 耗时、吞吐；
- `ast-phases.json`：在预构造 AST 上独立测量遍历、改写和 SQL 生成；
- `parse-stacks.log`：解析时的调用栈采样，可检查词法和语法/构树热点；
- `environment.txt`：commit、系统、CPU、JVM、Maven 和语料文件哈希；
- `corpus-outcomes.tsv`：三条路径实际通过的正例和反例数。

ANTLR4 一次 `parseSingle` 包含分词、parse tree 和转换为生产 AST；JavaCC
包含分词、语法动作和直接构造生产 AST；ParseJet 包含分词、解析和构树。
三者都返回相同生产 AST 接口。语料加载和等价校验在计时前完成。计时中检查返回值为 AST，
再交给 JMH 消费。

测量使用 JMH 1.37、两个 fork、每个 fork 两次 2 秒预热及四次 2 秒测量；
单线程和四线程吞吐分别执行。AST 操作探针不计入解析的端到端数值。
调用栈分析用于辨认词法与构树热点，不能据此精确计算阶段耗时。
托管 runner 的负载会变化；对绝对成绩和接近的相对成绩应复测。
当前 `select-corpus-v1` 没有真实生产查询，也不声称覆盖完整方言语法。

需要在别的机器复现时，使用 `bash scripts/run-select-jmh.sh` 后接 JMH
参数运行；例如：

```bash
bash scripts/run-select-jmh.sh -bm avgt \
  -p sampleId=postgres-short-select,mysql-short-select \
  -wi 2 -i 4 -w 2s -r 2s -f 2 -t 1 -tu us -prof gc
```

[run]: https://github.com/chutian0610/ParseJet/actions/runs/47746220025
