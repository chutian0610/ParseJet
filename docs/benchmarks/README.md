# Benchmark documentation

This area separates the immutable corpus declaration from measurement methods,
baseline comparisons, and results from a particular run.

## Layout

| Directory | Contents |
| --- | --- |
| [`corpus/select-v1`](corpus/select-v1/README.md) | Fixed SELECT corpus samples and acceptance rules. |
| [`corpus/dml-v1`](corpus/dml-v1/README.md) | Fixed DML corpus samples and acceptance rules. |
| [`jmh/select.md`](jmh/select.md) | SELECT JMH methodology and runner instructions. |
| [`jmh/dml.md`](jmh/dml.md) | DML JMH methodology and runner instructions. |
| [`baselines/antlr4.md`](baselines/antlr4.md) | ANTLR4 baseline scope and equivalence checks. |
| [`baselines/javacc.md`](baselines/javacc.md) | JavaCC baseline scope and equivalence checks. |
| [`runs/`](runs/v0.1.0/select/README.md) | Durable evidence from formal benchmark runs. |

Raw environment records embedded in historical runs retain the repository paths
used when those runs executed. Do not rewrite historical evidence; update the
current paths in loaders, workflows, and method documents instead.
