#!/usr/bin/env python3
"""Render the GitHub Actions DML JMH artifact into a reviewable Markdown report."""

import json
import math
from pathlib import Path

ROOT = Path("target/jmh-results")
GROUPS = (
    ("短 DML 平均耗时", "short-average.json"),
    ("短 DML 采样延迟", "short-sample.json"),
    ("复杂 DML 平均耗时", "long-average.json"),
    ("复杂 DML 单线程吞吐", "long-throughput-1.json"),
    ("复杂 DML 四线程吞吐", "long-throughput-4.json"),
    ("10,000 行 INSERT 平均耗时", "long-list-average.json"),
    ("DML SQL 生成探针", "ast-phases.json"),
)


def metric(value):
    if value is None or not math.isfinite(float(value)):
        return "—"
    return f"{float(value):.3f}"


def table(path):
    rows = json.loads((ROOT / path).read_text())
    sampled = path == "short-sample.json"
    lines = [
        "| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |"
        + (" P50 | P90 | P99 |" if sampled else ""),
        "| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |"
        + (" ---: | ---: | ---: |" if sampled else ""),
    ]
    for row in sorted(rows, key=lambda r: (r["params"]["sampleId"], r["benchmark"])):
        primary = row["primaryMetric"]
        secondary = row.get("secondaryMetrics", {})
        allocation = secondary.get("gc.alloc.rate.norm", {}).get("score")
        gc_count = secondary.get("gc.count", {}).get("score")
        gc_time = secondary.get("gc.time", {}).get("score")
        line = (
            f"| {row['params']['sampleId']} | {row['benchmark'].rsplit('.', 1)[-1]} "
            f"| {metric(primary['score'])} | ±{metric(primary.get('scoreError'))} "
            f"| {primary['scoreUnit']} | {metric(allocation)} | {metric(gc_count)} "
            f"| {metric(gc_time)} |"
        )
        if sampled:
            percentiles = primary.get("scorePercentiles", {})
            line += " " + " | ".join(
                metric(percentiles.get(percentile))
                for percentile in ("50.0", "90.0", "99.0")
            ) + " |"
        lines.append(line)
    return "\n".join(lines)


def outcome_table():
    outcomes = (ROOT / "corpus-outcomes.tsv").read_text().splitlines()
    lines = [
        "| 路径 | 成功样本正确解析 | 拒绝样本正确报错 | 判定符合率 |",
        "| --- | ---: | ---: | ---: |",
    ]
    for outcome in outcomes:
        name, parsed, rejected = outcome.split("\t")
        total = int(parsed) + int(rejected)
        lines.append(
            f"| {name} | {parsed}/{parsed} | {rejected}/{rejected} | {total}/{total} |"
        )
    return "\n".join(lines)


def main():
    sections = [
        "# ParseJet DML JMH 报告",
        "",
        "## 测量范围",
        "",
        "语料：`dml-corpus-v1`，PostgreSQL 18 / MySQL 8.4 默认模式。"
        "9 条成功 DML 样本进入计时；3 条预期拒绝样本由三条路径的等价测试验证，"
        "不纳入成功解析耗时。`mvn clean verify` 通过才会启动计时。",
        "",
        outcome_table(),
        "",
        "ParseJet 直接构造生产 AST；ANTLR4 包含 lexer、parse tree 与转为生产 AST；"
        "JavaCC 包含 token manager、parser 与语法动作直接构造生产 AST。三条路径"
        "共用 DML 输入、方言和可改写 AST 等价校验。覆盖 INSERT VALUES、"
        "INSERT SELECT、UPDATE、DELETE、PostgreSQL RETURNING 和 MySQL LIMIT；"
        "长列表样本复用 10,000 行 INSERT 文本。结果区分语句类型、方言和"
        "短/复杂/长列表输入，但不与 SELECT 报告合并平均。",
        "",
        "JMH 1.37；每组 2 个 fork、2 次 2 秒预热、4 次 2 秒测量；"
        "长列表使用 3 次测量。单线程与四线程分别测量。"
        "JMH `sample` 模式记录延迟分布，`gc` profiler 记录堆分配与 GC。"
        "误差为 JMH `scoreError`，采样延迟的百分位见原始 JSON。",
        "",
    ]
    for title, filename in GROUPS:
        sections += [f"## {title}", "", table(filename), ""]
    sections += [
        "## 分阶段剖析与解释边界",
        "",
        "`parse-stacks.log` 同时采样 ParseJet、ANTLR4 和 JavaCC 的解析调用栈。"
        "DML SQL 生成探针基于预先解析的 ParseJet AST。"
        "调用栈不能精确拆分每次解析的阶段耗时；探针不能与解析时间相加或相减。",
        "",
        "结果来自共享的 GitHub 托管 runner；同次运行的相对比较比跨机器绝对值更有意义。"
        "托管机器负载可能波动，结论需结合各 fork 的原始数据与复测。"
        "本语料不含真实生产 SQL，也不声称覆盖完整 DML 方言语法。",
        "",
        "## 环境与复现",
        "",
        "原始结果、日志和运行环境见本次 Actions artifact。"
        "工作流为 `.github/workflows/dml-jmh.yml`，由 `workflow_dispatch` 手动触发。",
        "",
        "```text",
        (ROOT / "environment.txt").read_text().rstrip(),
        "```",
        "",
    ]
    (ROOT / "report.md").write_text("\n".join(sections))


if __name__ == "__main__":
    main()
