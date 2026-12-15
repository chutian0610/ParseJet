# ParseJet SELECT JMH 报告

## 测量范围

语料：`select-corpus-v1`，PostgreSQL 18 / MySQL 8.4 默认模式。8 条成功样本进入计时；4 条预期拒绝样本由三条路径的等价测试验证，不纳入成功解析耗时。`mvn clean verify` 通过才会启动计时。

| 路径 | 成功样本正确解析 | 拒绝样本正确报错 | 判定符合率 |
| --- | ---: | ---: | ---: |
| ParseJet | 8/8 | 4/4 | 12/12 |
| ANTLR4 | 8/8 | 4/4 | 12/12 |
| JavaCC | 8/8 | 4/4 | 12/12 |

ParseJet 直接构造生产 AST；ANTLR4 包含 lexer、parse tree 与转为生产 AST；JavaCC 包含 token manager、parser 与语法动作直接构造生产 AST。三条路径共用输入、方言和可改写 AST 等价校验。

JMH 1.37、ANTLR4 4.13.2、JavaCC 7.0.13；每组 2 个 fork、2 次 2 秒预热、4 次 2 秒测量；单线程与四线程分别测量。JMH `sample` 模式记录延迟分布，`gc` profiler 记录堆分配与 GC。误差为 JMH `scoreError`，采样延迟的百分位见原始 JSON。

## 短 SQL 平均耗时

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |
| mysql-short-select | antlr | 6.208 | ±0.130 | us/op | 12192.018 | 138.000 | 86.000 |
| mysql-short-select | javacc | 7.374 | ±0.061 | us/op | 45992.022 | 328.000 | 207.000 |
| mysql-short-select | parsejet | 1.334 | ±0.020 | us/op | 3288.004 | 172.000 | 110.000 |
| postgres-short-select | antlr | 6.276 | ±0.368 | us/op | 12044.019 | 135.000 | 82.000 |
| postgres-short-select | javacc | 7.047 | ±0.098 | us/op | 45992.021 | 338.000 | 206.000 |
| postgres-short-select | parsejet | 1.256 | ±0.042 | us/op | 2944.004 | 163.000 | 99.000 |

## 短 SQL 采样延迟

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms | P50 | P90 | P99 |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| mysql-short-select | antlr | 6.477 | ±0.071 | us/op | 12192.729 | 135.000 | 101.000 | 6.056 | 6.256 | 15.344 |
| mysql-short-select | javacc | 7.586 | ±0.054 | us/op | 45992.822 | 295.000 | 198.000 | 7.184 | 7.744 | 14.224 |
| mysql-short-select | parsejet | 1.451 | ±0.033 | us/op | 3288.150 | 170.000 | 114.000 | 1.322 | 1.372 | 2.732 |
| postgres-short-select | antlr | 6.353 | ±0.072 | us/op | 12096.754 | 138.000 | 103.000 | 5.888 | 6.016 | 15.776 |
| postgres-short-select | javacc | 7.363 | ±0.052 | us/op | 45992.800 | 297.000 | 201.000 | 6.976 | 7.520 | 13.192 |
| postgres-short-select | parsejet | 1.373 | ±0.032 | us/op | 2944.154 | 160.000 | 109.000 | 1.242 | 1.282 | 2.824 |

## 复杂及边界 SQL 平均耗时

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |
| mysql-complex-long | antlr | 56.222 | ±2.406 | us/op | 89832.168 | 111.000 | 76.000 |
| mysql-complex-long | javacc | 32.992 | ±0.536 | us/op | 66380.098 | 156.000 | 96.000 |
| mysql-complex-long | parsejet | 10.083 | ±0.392 | us/op | 25192.030 | 175.000 | 115.000 |
| mysql-long-list | antlr | 15577.065 | ±784.305 | us/op | 25650006.960 | 57.000 | 236.000 |
| mysql-long-list | javacc | 6497.617 | ±193.410 | us/op | 3336131.206 | 52.000 | 53.000 |
| mysql-long-list | parsejet | 1112.775 | ±8.929 | us/op | 3050001.694 | 160.000 | 105.000 |
| mysql-set-operation | antlr | 8.666 | ±0.085 | us/op | 15344.026 | 150.000 | 94.000 |
| mysql-set-operation | javacc | 9.830 | ±0.700 | us/op | 47640.029 | 286.000 | 176.000 |
| mysql-set-operation | parsejet | 1.854 | ±0.017 | us/op | 3816.005 | 160.000 | 100.000 |
| postgres-complex-long | antlr | 55.407 | ±2.242 | us/op | 90128.166 | 138.000 | 93.000 |
| postgres-complex-long | javacc | 31.940 | ±1.025 | us/op | 66416.095 | 146.000 | 94.000 |
| postgres-complex-long | parsejet | 10.188 | ±0.155 | us/op | 25048.030 | 172.000 | 112.000 |
| postgres-set-operation | antlr | 8.664 | ±0.093 | us/op | 15360.026 | 138.000 | 86.000 |
| postgres-set-operation | javacc | 9.662 | ±0.079 | us/op | 47640.029 | 290.000 | 178.000 |
| postgres-set-operation | parsejet | 1.875 | ±0.009 | us/op | 3816.006 | 173.000 | 106.000 |
| postgresql-long-list | antlr | 15503.134 | ±1112.012 | us/op | 25650022.660 | 82.000 | 254.000 |
| postgresql-long-list | javacc | 6591.225 | ±393.981 | us/op | 3336131.545 | 52.000 | 54.000 |
| postgresql-long-list | parsejet | 1214.162 | ±142.825 | us/op | 3050011.279 | 147.000 | 120.000 |

## 复杂及边界 SQL 单线程吞吐

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |
| mysql-complex-long | antlr | 17533.858 | ±563.545 | ops/s | 90450.365 | 135.000 | 81.000 |
| mysql-complex-long | javacc | 30588.206 | ±147.415 | ops/s | 66380.097 | 173.000 | 86.000 |
| mysql-complex-long | parsejet | 99953.222 | ±2388.944 | ops/s | 25216.030 | 176.000 | 109.000 |
| mysql-long-list | antlr | 69.407 | ±0.840 | ops/s | 25650003.324 | 68.000 | 312.000 |
| mysql-long-list | javacc | 152.011 | ±8.315 | ops/s | 3336131.481 | 52.000 | 53.000 |
| mysql-long-list | parsejet | 904.582 | ±22.383 | ops/s | 3050008.345 | 177.000 | 127.000 |
| mysql-set-operation | antlr | 116032.942 | ±1334.118 | ops/s | 15344.026 | 152.000 | 75.000 |
| mysql-set-operation | javacc | 105744.189 | ±2791.998 | ops/s | 47640.028 | 289.000 | 160.000 |
| mysql-set-operation | parsejet | 530383.001 | ±14161.086 | ops/s | 3816.006 | 172.000 | 87.000 |
| postgres-complex-long | antlr | 17804.635 | ±65.589 | ops/s | 90580.168 | 137.000 | 85.000 |
| postgres-complex-long | javacc | 31365.995 | ±200.336 | ops/s | 66344.095 | 177.000 | 88.000 |
| postgres-complex-long | parsejet | 99185.974 | ±1012.034 | ops/s | 25060.030 | 175.000 | 101.000 |
| postgres-set-operation | antlr | 114155.974 | ±8603.993 | ops/s | 15328.026 | 149.000 | 78.000 |
| postgres-set-operation | javacc | 106193.953 | ±1596.573 | ops/s | 47640.028 | 297.000 | 150.000 |
| postgres-set-operation | parsejet | 532244.010 | ±4653.576 | ops/s | 3816.006 | 173.000 | 98.000 |
| postgresql-long-list | antlr | 68.196 | ±2.499 | ops/s | 25650020.189 | 66.000 | 268.000 |
| postgresql-long-list | javacc | 153.312 | ±6.162 | ops/s | 3336131.400 | 53.000 | 53.000 |
| postgresql-long-list | parsejet | 883.761 | ±25.733 | ops/s | 3050009.071 | 158.000 | 110.000 |

## 复杂及边界 SQL 四线程吞吐

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |
| mysql-complex-long | antlr | 32167.707 | ±14736.240 | ops/s | 91243.282 | 190.000 | 155.000 |
| mysql-complex-long | javacc | 71701.303 | ±4951.504 | ops/s | 66380.076 | 280.000 | 159.000 |
| mysql-complex-long | parsejet | 204093.672 | ±1860.508 | ops/s | 25240.027 | 295.000 | 152.000 |
| mysql-long-list | antlr | 131.890 | ±5.816 | ops/s | 25650000.901 | 40.000 | 964.000 |
| mysql-long-list | javacc | 342.029 | ±0.766 | ops/s | 3096127.922 | 55.000 | 104.000 |
| mysql-long-list | parsejet | 1810.775 | ±30.185 | ops/s | 3049989.632 | 162.000 | 223.000 |
| mysql-set-operation | antlr | 229431.292 | ±40081.583 | ops/s | 15384.024 | 226.000 | 125.000 |
| mysql-set-operation | javacc | 241975.685 | ±4159.104 | ops/s | 47640.023 | 464.000 | 245.000 |
| mysql-set-operation | parsejet | 1098106.285 | ±2131.231 | ops/s | 3816.005 | 261.000 | 137.000 |
| postgres-complex-long | antlr | 35539.237 | ±11705.838 | ops/s | 91213.840 | 209.000 | 165.000 |
| postgres-complex-long | javacc | 70783.224 | ±946.849 | ops/s | 66380.078 | 252.000 | 137.000 |
| postgres-complex-long | parsejet | 199739.316 | ±1265.887 | ops/s | 25072.002 | 294.000 | 152.000 |
| postgres-set-operation | antlr | 244634.400 | ±11304.166 | ops/s | 15488.022 | 222.000 | 132.000 |
| postgres-set-operation | javacc | 255919.263 | ±7975.556 | ops/s | 47640.022 | 436.000 | 239.000 |
| postgres-set-operation | parsejet | 1117977.975 | ±52563.219 | ops/s | 3828.005 | 251.000 | 117.000 |
| postgresql-long-list | antlr | 131.173 | ±4.365 | ops/s | 25650017.040 | 34.000 | 784.000 |
| postgresql-long-list | javacc | 331.211 | ±9.062 | ops/s | 3336128.371 | 67.000 | 122.000 |
| postgresql-long-list | parsejet | 1835.021 | ±56.759 | ops/s | 3049999.300 | 196.000 | 260.000 |

## AST 操作探针

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |
| mysql-complex-long | generateSql | 5906.479 | ±46.326 | ns/op | 31256.018 | 309.000 | 168.000 |
| mysql-complex-long | rewriteFirstProjection | 3.000 | ±0.011 | ns/op | 0.000 | 0.000 | — |
| mysql-complex-long | traverseProjections | 6.841 | ±0.028 | ns/op | 0.000 | 0.000 | — |
| mysql-long-list | generateSql | 901498.304 | ±17889.026 | ns/op | 3956020.822 | 201.000 | 124.000 |
| mysql-long-list | rewriteFirstProjection | 2.970 | ±0.013 | ns/op | 0.000 | 0.000 | — |
| mysql-long-list | traverseProjections | 7918.059 | ±32.104 | ns/op | 0.023 | 0.000 | — |
| mysql-short-select | generateSql | 959.345 | ±182.130 | ns/op | 3760.003 | 276.000 | 148.000 |
| mysql-short-select | rewriteFirstProjection | 3.066 | ±0.007 | ns/op | 0.000 | 0.000 | — |
| mysql-short-select | traverseProjections | 4.375 | ±0.009 | ns/op | 0.000 | 0.000 | — |
| postgres-complex-long | generateSql | 6044.535 | ±335.245 | ns/op | 31020.018 | 300.000 | 161.000 |
| postgres-complex-long | rewriteFirstProjection | 3.044 | ±0.067 | ns/op | 0.000 | 0.000 | — |
| postgres-complex-long | traverseProjections | 6.847 | ±0.021 | ns/op | 0.000 | 0.000 | — |
| postgres-short-select | generateSql | 800.423 | ±16.238 | ns/op | 3788.002 | 298.000 | 147.000 |
| postgres-short-select | rewriteFirstProjection | 3.068 | ±0.014 | ns/op | 0.000 | 0.000 | — |
| postgres-short-select | traverseProjections | 4.382 | ±0.030 | ns/op | 0.000 | 0.000 | — |
| postgresql-long-list | generateSql | 888244.061 | ±10666.001 | ns/op | 3956121.826 | 202.000 | 126.000 |
| postgresql-long-list | rewriteFirstProjection | 2.975 | ±0.041 | ns/op | 0.000 | 0.000 | — |
| postgresql-long-list | traverseProjections | 8620.077 | ±1362.747 | ns/op | 0.025 | 0.000 | — |

## 分阶段剖析与解释边界

`parse-stacks.log` 在解析 benchmark 上采样调用栈，供查看 ParseJet 词法（`Lexer`）、语法及 AST 构建（`Parser`），以及 ANTLR4 / JavaCC 对应路径。AST 操作探针分别计量投影遍历、首项改写、SQL 输出，基于预先解析的 AST。调用栈采样不能精确拆分每次解析的各阶段耗时；探针也不能与解析时间相加或相减。

结果来自共享的 GitHub 托管 runner；同次运行的相对比较比跨机器绝对值更有意义。托管机器负载可能波动，结论需结合各 fork 的原始数据与复测。本语料覆盖投影、JOIN、CTE、窗口、排序、LIMIT/OFFSET、集合操作和长列表，但未包含真实生产 SQL，也不代表完整方言覆盖。

## 环境与复现

原始结果、日志和运行环境见本次 Actions artifact。工作流为 `.github/workflows/select-jmh.yml`，由 `workflow_dispatch` 手动触发。

```text
Tue Dec 15 04:39:27 UTC 2026
721449eee0e2552c4621288c3593829c66754571
Linux runnervmdxvd2 7.0.0-1020-azure #21~24.04.2-Ubuntu SMP PREEMPT Tue Nov 10 01:36:36 UTC 2026 x86_64 x86_64 x86_64 GNU/Linux
Architecture:                            x86_64
CPU op-mode(s):                          32-bit, 64-bit
Address sizes:                           48 bits physical, 48 bits virtual
Byte Order:                              Little Endian
CPU(s):                                  4
On-line CPU(s) list:                     0-3
Vendor ID:                               AuthenticAMD
Model name:                              AMD EPYC 7763 64-Core Processor
CPU family:                              25
Model:                                   1
Thread(s) per core:                      2
Core(s) per socket:                      2
Socket(s):                               1
Stepping:                                1
BogoMIPS:                                4890.86
Flags:                                   fpu vme de pse tsc msr pae mce cx8 apic sep mtrr pge mca cmov pat pse36 clflush mmx fxsr sse sse2 ht syscall nx mmxext fxsr_opt pdpe1gb rdtscp lm constant_tsc rep_good nopl tsc_reliable nonstop_tsc cpuid extd_apicid aperfmperf tsc_known_freq pni pclmulqdq ssse3 fma cx16 pcid sse4_1 sse4_2 movbe popcnt aes xsave avx f16c rdrand hypervisor lahf_lm cmp_legacy svm cr8_legacy abm sse4a misalignsse 3dnowprefetch osvw topoext vmmcall fsgsbase bmi1 avx2 smep bmi2 erms invpcid rdseed adx smap clflushopt clwb sha_ni xsaveopt xsavec xgetbv1 xsaves user_shstk clzero xsaveerptr rdpru arat npt nrip_save tsc_scale vmcb_clean flushbyasid decodeassists pausefilter pfthreshold v_vmsave_vmload umip vaes vpclmulqdq rdpid fsrm
Virtualization:                          AMD-V
Hypervisor vendor:                       Microsoft
Virtualization type:                     full
L1d cache:                               64 KiB (2 instances)
L1i cache:                               64 KiB (2 instances)
L2 cache:                                1 MiB (2 instances)
L3 cache:                                32 MiB (1 instance)
NUMA node(s):                            1
NUMA node0 CPU(s):                       0-3
Vulnerability Gather data sampling:      Not affected
Vulnerability Ghostwrite:                Not affected
Vulnerability Indirect target selection: Not affected
Vulnerability Itlb multihit:             Not affected
Vulnerability L1tf:                      Not affected
Vulnerability Mds:                       Not affected
Vulnerability Meltdown:                  Not affected
Vulnerability Mmio stale data:           Not affected
Vulnerability Old microcode:             Not affected
Vulnerability Reg file data sampling:    Not affected
Vulnerability Retbleed:                  Not affected
Vulnerability Spec rstack overflow:      Vulnerable: Safe RET, no microcode
Vulnerability Spec store bypass:         Vulnerable
Vulnerability Spectre v1:                Mitigation; usercopy/swapgs barriers and __user pointer sanitization
Vulnerability Spectre v2:                Mitigation; Retpolines; STIBP disabled; RSB filling; PBRSB-eIBRS Not affected; BHI Not affected
Vulnerability Srbds:                     Not affected
Vulnerability Tsa:                       Vulnerable: No microcode
Vulnerability Tsx async abort:           Not affected
Vulnerability Vmscape:                   Not affected
openjdk version "17.0.21.1" 2026-11-17
OpenJDK Runtime Environment Temurin-17.0.21.1+2 (build 17.0.21.1+2)
OpenJDK 64-Bit Server VM Temurin-17.0.21.1+2 (build 17.0.21.1+2, mixed mode, sharing)
Apache Maven 3.10.2 (61b8bc355f4c4325463c22aa9afe4e7811a290f8)
Maven home: /usr/share/apache-maven-3.10.2
Java version: 17.0.21.1, vendor: Eclipse Adoptium, runtime: /usr/lib/jvm/temurin-17-jdk-amd64
Default locale: en, platform encoding: UTF-8, time zone: Etc/UTC
OS name: "linux", version: "7.0.0-1020-azure", arch: "amd64", family: "unix"
cfa30563e43ad5d9b64adf205f9fed093a8479555f864ddfc9e9e69ab170abba  docs/benchmarks/select-corpus-v1/01-postgresql-short-select.json
02c8d41b7641b0d698f3caeeadcbc4df1b66a222e0fdffa202c3babb753c6969  docs/benchmarks/select-corpus-v1/02-mysql-short-select.json
8ca700ee2a419fd9321cbbe95db0de6b9424b38ea3319a717c35686d9f1883ea  docs/benchmarks/select-corpus-v1/03-postgresql-complex-long.json
2062e2325b284178f049805b5f7f1ce76f68c167385a7164b7baa4ee4f4f4338  docs/benchmarks/select-corpus-v1/04-mysql-complex-long.json
120bd3fe93f67059daedca5332491887bea205a73a577f21d23fb1228bdfbeac  docs/benchmarks/select-corpus-v1/05-postgresql-set-operation.json
be136227b5230f8686cde1fa9c68d84dbecd3c4e272551f06fe45e3f7c77b5bf  docs/benchmarks/select-corpus-v1/06-mysql-set-operation.json
6159727855dd159864a26477e74ace41a8e7d40ed7927be357fba92ae4cb87f7  docs/benchmarks/select-corpus-v1/07-mysql-rejects-postgresql-quotes.json
805e5d885b2b4c339b46eaa87b71d3537deca9c7e1061a99aeb0f69f9a8e7d2f  docs/benchmarks/select-corpus-v1/07-mysql-rejects-postgresql-quotes.sql
b29d18c184e73d4d25d4dbd9644d46db18b683ce63e8a40fb902bc48595772cc  docs/benchmarks/select-corpus-v1/08-postgresql-rejects-mysql-limit-offset-count.json
394ef46a4a143fe47afd2492e4990d7aeca3f3d67cfc61067dd9316579fc4816  docs/benchmarks/select-corpus-v1/09-postgresql-incomplete-where.json
80267243c48f40edb957c471f05763f4657aedd47d322db8c4e2722d89dc762e  docs/benchmarks/select-corpus-v1/10-mysql-incomplete-group-by.json
035ab91c5cf00c441cc5ac0c2293e196cbdc99a33fac3417647768f6001ef6dd  docs/benchmarks/select-corpus-v1/11-long-list-select.sql
da8984a7684252e6f69e1a64445371d5bd8d54a525c4a4676867a044060fb889  docs/benchmarks/select-corpus-v1/11-postgresql-long-list.json
035ab91c5cf00c441cc5ac0c2293e196cbdc99a33fac3417647768f6001ef6dd  docs/benchmarks/select-corpus-v1/12-long-list-select.sql
e1963d3cf1e39209d3af6f89ff864a75eef1516c5b44e5df67ea9c54270f0890  docs/benchmarks/select-corpus-v1/12-mysql-long-list.json
83e1f685094eeebec7fa1d8dc68ee156616f931b8c26c158627c0ff7df9f171c  docs/benchmarks/select-corpus-v1/README.md
```
