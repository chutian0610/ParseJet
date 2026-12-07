# DML JMH 测量

## 基线覆盖变化

自本次扩展起，`DmlParseBenchmark` 同时计时 ParseJet、ANTLR4 和 JavaCC。
三条路径先通过同一份 `dml-corpus-v1` 正反例、AST 遍历、改写和生成校验，
再进入 JMH。因此新的 DML 运行可以直接比较三条端到端解析路径。

下方 2026 年 12 月 7 日的测量结果只在 ParseJet 路径上取得。当时 ANTLR4 和
JavaCC 仍是 SELECT-only，不能把这些 ParseJet 数字与后续或历史基线数字换算成
DML 性能倍数；若要比较，必须使用本次扩展后的工作流在同一 runner 和提交上重跑。

## 2026 年 12 月 7 日三路径重测

测量提交为 `45ecc97`。[DML JMH 运行][dml-baseline-run] 在 GitHub Actions 的
Ubuntu 24.04 x86-64 托管 runner 上成功完成，runner 提供 4 个逻辑 CPU，处理器为
AMD EPYC 9V45，使用 Temurin 17.0.21.1+2 和 Maven 3.10.2。三条路径都先通过
`mvn clean verify`，随后完成 JMH。语料判定均为 9 条正例正确解析、3 条反例
正确拒绝，因此每条路径的判定符合率都是 12/12。

### 端到端平均耗时

| 样本 | ParseJet µs/op | ANTLR4 µs/op | JavaCC µs/op |
| --- | ---: | ---: | ---: |
| PostgreSQL `INSERT VALUES`，3 行 | 0.393 ± 0.012 | 12.224 ± 0.242 | 4.557 ± 0.160 |
| MySQL `INSERT VALUES`，1 行 | 0.289 ± 0.014 | 3.511 ± 0.105 | 3.861 ± 0.121 |
| PostgreSQL `INSERT SELECT` | 1.134 ± 0.016 | 11.338 ± 0.407 | 8.775 ± 0.209 |
| MySQL `UPDATE LIMIT` | 0.511 ± 0.015 | 14.320 ± 0.500 | 5.735 ± 0.113 |
| MySQL `DELETE LIMIT` | 0.229 ± 0.009 | 2.788 ± 0.054 | 4.855 ± 0.133 |
| PostgreSQL `UPDATE RETURNING` | 0.321 ± 0.012 | 3.618 ± 0.094 | 4.977 ± 0.104 |
| PostgreSQL `DELETE RETURNING` | 0.231 ± 0.013 | 2.853 ± 0.059 | 5.135 ± 0.202 |

10,000 行 INSERT 的平均耗时分别为：ParseJet 0.006 ms/op，ANTLR4 0.120 ms/op，
JavaCC 0.038–0.041 ms/op。每组都是 2 个 fork；长列表使用 3 次测量。
同次运行中的 ParseJet 最快；ANTLR4 与 JavaCC 的相对名次随语句族和方言变化，
不能合并成单一基线倍数。

### 分配量与生成探针

短 INSERT 的 ParseJet 分配量保持 1.5–2.1 KiB/op；ANTLR4 为 11.3–34.7 KiB/op，
JavaCC 为 45.7–46.5 KiB/op。复杂 DML 中，ParseJet 分配 1.1–4.7 KiB/op，
ANTLR4 分配 8.7–37.2 KiB/op，JavaCC 分配 46.2–52.5 KiB/op。差异来自各自
必须构建的中间结构和生产 AST 转换路径。

预构造 ParseJet AST 的 SQL 生成探针为：MySQL 短 INSERT 178.7 ± 2.9 ns/op，
PostgreSQL 短 INSERT 303.5 ± 12.2 ns/op，PostgreSQL `INSERT SELECT`
506.9 ± 23.0 ns/op，10,000 行 INSERT 5.4–5.5 µs/op。探针不能与端到端解析
时间相加或相减。

完整逐样本表、采样延迟、单线程/四线程吞吐、GC 数据、调用栈和语料哈希见
[DML 基线 artifact][dml-baseline-artifact] 内的 `report.md` 和原始 JSON。

## 2026 年 12 月 7 日测量结果

测量提交为 `03ace3e`。GitHub Actions 的 Ubuntu 24.04 x86-64 托管 runner 提供
4 个逻辑 CPU，处理器为 Intel Xeon 6975P-C，使用 Temurin 17.0.21.1+2 和
Maven 3.10.2。`mvn clean verify` 通过后开始计时；62 个本地测试也在提交前通过。
[DML JMH 运行][dml-run] 成功，[SELECT JMH 运行][select-run] 在同一提交上重跑成功。
DML 语料判定 9/9 正例正确解析、3/3 反例正确拒绝。

语料版本是 `dml-corpus-v1`。PostgreSQL 18 与 MySQL 8.4 默认模式各 6 条样本，
覆盖 INSERT VALUES、INSERT SELECT、UPDATE、DELETE、PostgreSQL `RETURNING`、
MySQL `LIMIT`、方言反例和语法反例；两个方言共用一条 10,000 行 INSERT。
9 条成功样本进入计时，3 条预期拒绝样本只参加 ParseJet 等价与拒绝判定。
本次记录的 ANTLR4 和 JavaCC 参考基线仍是 SELECT-only，DML 计时被明确排除；
因此不能从本节推导 ParseJet 相对这两个基线的 DML 性能倍数。

[dml-run]: https://github.com/chutian0610/ParseJet/actions/runs/47764736281
[select-run]: https://github.com/chutian0610/ParseJet/actions/runs/47764736230
[dml-baseline-run]: https://github.com/chutian0610/ParseJet/actions/runs/47794755714
[dml-baseline-artifact]: https://github.com/chutian0610/ParseJet/actions/runs/47794755714/artifacts/16051280098

### 短 INSERT

| 样本 | 平均 µs/op | P99 µs/op | 分配 B/op |
| --- | ---: | ---: | ---: |
| PostgreSQL `INSERT VALUES`，3 行 | 0.438 ± 0.006 | 0.922 | 2,112 |
| MySQL `INSERT VALUES`，1 行 | 0.302 ± 0.004 | 0.900 | 1,552 |

短 INSERT 的 JMH 平均耗时组显示 PostgreSQL 样本比 MySQL 样本慢约 45%。
输入行数、表名、列数和反引号都会影响该比较；这不是同一 SQL 的跨方言等价测试。

### 复杂 DML

| 样本 | 平均 µs/op | 单线程 千次/s | 四线程 千次/s | 分配 B/op |
| --- | ---: | ---: | ---: | ---: |
| PostgreSQL `INSERT SELECT` | 1.158 ± 0.007 | 872.4 | 1,994.8 | 4,728 |
| PostgreSQL `UPDATE RETURNING` | 0.384 ± 0.001 | 2,632.2 | 6,063.7 | 1,536 |
| PostgreSQL `DELETE RETURNING` | 0.257 ± 0.010 | 3,865.8 | 8,328.7 | 1,160 |
| MySQL `UPDATE LIMIT` | 0.565 ± 0.022 | 1,819.2 | 4,076.7 | 2,216 |
| MySQL `DELETE LIMIT` | 0.265 ± 0.008 | 3,757.4 | 7,918.7 | 1,096 |

`INSERT SELECT` 包含完整查询子树，成本最高。四线程吞吐从 1 线程提高到约
2.11–2.30 倍，其中 PostgreSQL `DELETE RETURNING` 与 MySQL `UPDATE LIMIT`
分别在 2.15 倍和 2.24 倍附近。分配量按每次操作计算，在单线程与四线程组一致。

### 10,000 行 INSERT 与 SQL 生成

| 样本 | 平均耗时 | 分配 B/op |
| --- | ---: | ---: |
| PostgreSQL 10,000 行 `INSERT VALUES` | 6.657 ± 0.308 µs/op | 33,016 |
| MySQL 10,000 行 `INSERT VALUES` | 6.690 ± 0.123 µs/op | 33,016 |

在预构造 AST 上，短 MySQL INSERT 生成 SQL 用 185.8 ± 8.1 ns/op，
短 PostgreSQL INSERT 用 265.6 ± 3.0 ns/op；PostgreSQL `INSERT SELECT`
用 459.5 ± 9.7 ns/op；10,000 行 INSERT 约 5.17–5.20 µs/op。
SQL 生成探针独立于端到端解析时间，不能与解析耗时相加或相减。

## 解释边界

调用栈采样可见 ParseJet 的 `Lexer` 和 `Parser` 路径，但不能精确拆分每次
解析的阶段耗时。托管 runner 负载会波动；同次运行的相对比较比跨机器绝对值
更有意义，接近的成绩应复测。语料是固定合成样本，不含真实生产 SQL，也不
声称覆盖完整 DML 方言语法。结果不能与 SELECT 报告合并平均。

## 复现

原始 JSON、日志、调用栈、语料哈希和环境记录在 [DML JMH artifact]
[dml-artifact]，artifact 名为
`dml-jmh-03ace3e4574ff64a9d28fda40891e7d0743b6d23`。工作流是
`.github/workflows/dml-jmh.yml`，推送名称匹配 `codex/benchmarks/**` 的分支
会自动运行，也可从 Actions 页面手动触发。普通 PR 和 `main` 由 CI 运行
`mvn clean verify`，不重复执行长耗时基准。本地复现使用
`bash scripts/run-dml-jmh.sh` 后接普通 JMH 参数。

[dml-artifact]: https://github.com/chutian0610/ParseJet/actions/runs/47764736281/artifacts/16036247040

每组端到端测量使用 2 个 fork、2 次 2 秒预热和 4 次 2 秒测量；长列表使用
3 次测量。短 SQL 另测采样延迟，所有端到端测量启用 GC profiler。
SQL 生成探针使用 2 个 fork、2 次 2 秒预热和 4 次 2 秒测量。
