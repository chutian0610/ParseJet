# SELECT JMH 测量

首次推送 `codex/select-jmh-report` 分支会自动运行。工作流进入默认分支后，
也可以在 GitHub Actions 的 **SELECT JMH** 页面选择分支，点击 **Run workflow**。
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
- `environment.txt`：commit、系统、CPU、JVM、Maven 和语料文件哈希。
- `corpus-outcomes.tsv`：三条路径实际通过的正例和反例数。

ANTLR4 一次 `parseSingle` 包含分词、parse tree 和转换为生产 AST；JavaCC
包含分词、语法动作和直接构造生产 AST；ParseJet 包含分词、解析和构树。
三者都返回相同生产 AST 接口。JMH 返回结果由框架消费，不在计时区域内加载语料或做校验。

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
