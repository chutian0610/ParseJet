# ParseJet DML JMH 报告

## 测量范围

语料：`dml-corpus-v1`，PostgreSQL 18 / MySQL 8.4 默认模式。9 条成功 DML 样本进入计时；3 条预期拒绝样本由三条路径的等价测试验证，不纳入成功解析耗时。`mvn clean verify` 通过才会启动计时。

| 路径 | 成功样本正确解析 | 拒绝样本正确报错 | 判定符合率 |
| --- | ---: | ---: | ---: |
| ParseJet | 9/9 | 3/3 | 12/12 |
| ANTLR4 | 9/9 | 3/3 | 12/12 |
| JavaCC | 9/9 | 3/3 | 12/12 |

ParseJet 直接构造生产 AST；ANTLR4 包含 lexer、parse tree 与转为生产 AST；JavaCC 包含 token manager、parser 与语法动作直接构造生产 AST。三条路径共用 DML 输入、方言和可改写 AST 等价校验。覆盖 INSERT VALUES、INSERT SELECT、UPDATE、DELETE、PostgreSQL RETURNING 和 MySQL LIMIT；长列表样本复用 10,000 行 INSERT 文本。结果区分语句类型、方言和短/复杂/长列表输入，但不与 SELECT 报告合并平均。

JMH 1.37；每组 2 个 fork、2 次 2 秒预热、4 次 2 秒测量；长列表使用 3 次测量。单线程与四线程分别测量。JMH `sample` 模式记录延迟分布，`gc` profiler 记录堆分配与 GC。误差为 JMH `scoreError`，采样延迟的百分位见原始 JSON。

## 短 DML 平均耗时

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |
| mysql-dml-insert-values | antlr | 5.761 | ±0.050 | us/op | 11336.017 | 167.000 | 99.000 |
| mysql-dml-insert-values | javacc | 6.770 | ±0.062 | us/op | 45728.020 | 353.000 | 208.000 |
| mysql-dml-insert-values | parsejet | 1.140 | ±0.049 | us/op | 2808.003 | 173.000 | 105.000 |
| postgres-dml-insert-values | antlr | 19.436 | ±0.047 | us/op | 34620.058 | 150.000 | 93.000 |
| postgres-dml-insert-values | javacc | 8.154 | ±0.142 | us/op | 46504.024 | 315.000 | 185.000 |
| postgres-dml-insert-values | parsejet | 1.425 | ±0.011 | us/op | 3536.004 | 192.000 | 114.000 |

## 短 DML 采样延迟

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms | P50 | P90 | P99 |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| mysql-dml-insert-values | antlr | 5.804 | ±0.055 | us/op | 11236.565 | 169.000 | 113.000 | 5.488 | 5.584 | 11.457 |
| mysql-dml-insert-values | javacc | 7.126 | ±0.104 | us/op | 45752.745 | 320.000 | 212.000 | 6.512 | 7.032 | 15.696 |
| mysql-dml-insert-values | parsejet | 1.273 | ±0.035 | us/op | 2808.142 | 186.000 | 122.000 | 1.152 | 1.202 | 2.252 |
| postgres-dml-insert-values | antlr | 19.666 | ±0.066 | us/op | 34605.575 | 149.000 | 99.000 | 18.848 | 19.456 | 34.432 |
| postgres-dml-insert-values | javacc | 8.138 | ±0.062 | us/op | 46528.847 | 316.000 | 206.000 | 7.728 | 8.352 | 17.120 |
| postgres-dml-insert-values | parsejet | 1.626 | ±0.060 | us/op | 3548.185 | 170.000 | 122.000 | 1.422 | 1.482 | 3.904 |

## 复杂 DML 平均耗时

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |
| mysql-dml-delete-limit | antlr | 4.367 | ±0.014 | us/op | 8792.013 | 171.000 | 101.000 |
| mysql-dml-delete-limit | javacc | 8.537 | ±0.421 | us/op | 46232.025 | 314.000 | 184.000 |
| mysql-dml-delete-limit | parsejet | 0.931 | ±0.009 | us/op | 2104.003 | 174.000 | 103.000 |
| mysql-dml-update-limit | antlr | 22.327 | ±0.291 | us/op | 37512.067 | 143.000 | 89.000 |
| mysql-dml-update-limit | javacc | 10.780 | ±0.229 | us/op | 47800.032 | 259.000 | 160.000 |
| mysql-dml-update-limit | parsejet | 1.823 | ±0.037 | us/op | 4124.005 | 192.000 | 116.000 |
| postgres-dml-delete-returning | antlr | 4.412 | ±0.079 | us/op | 9564.013 | 152.000 | 93.000 |
| postgres-dml-delete-returning | javacc | 8.849 | ±0.325 | us/op | 46456.026 | 301.000 | 182.000 |
| postgres-dml-delete-returning | parsejet | 0.853 | ±0.011 | us/op | 2120.003 | 212.000 | 124.000 |
| postgres-dml-insert-select | antlr | 17.880 | ±0.732 | us/op | 31204.894 | 164.000 | 100.000 |
| postgres-dml-insert-select | javacc | 14.386 | ±0.101 | us/op | 52488.043 | 258.000 | 156.000 |
| postgres-dml-insert-select | parsejet | 3.436 | ±0.047 | us/op | 8000.010 | 199.000 | 120.000 |
| postgres-dml-update-returning | antlr | 5.660 | ±0.095 | us/op | 12124.017 | 182.000 | 108.000 |
| postgres-dml-update-returning | javacc | 8.609 | ±0.118 | us/op | 46808.026 | 310.000 | 181.000 |
| postgres-dml-update-returning | parsejet | 1.165 | ±0.025 | us/op | 2736.003 | 199.000 | 120.000 |

## 复杂 DML 单线程吞吐

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |
| mysql-dml-delete-limit | antlr | 230128.169 | ±1386.298 | ops/s | 8808.013 | 173.000 | 98.000 |
| mysql-dml-delete-limit | javacc | 120183.673 | ±1854.651 | ops/s | 46232.025 | 294.000 | 178.000 |
| mysql-dml-delete-limit | parsejet | 1060027.605 | ±22051.636 | ops/s | 2104.003 | 189.000 | 110.000 |
| mysql-dml-update-limit | antlr | 45433.855 | ±485.607 | ops/s | 37388.021 | 144.000 | 90.000 |
| mysql-dml-update-limit | javacc | 98005.989 | ±8446.808 | ops/s | 47800.030 | 275.000 | 167.000 |
| mysql-dml-update-limit | parsejet | 554754.806 | ±4545.206 | ops/s | 4112.005 | 160.000 | 98.000 |
| postgres-dml-delete-returning | antlr | 226590.359 | ±3877.322 | ops/s | 9552.013 | 184.000 | 109.000 |
| postgres-dml-delete-returning | javacc | 113294.361 | ±3884.770 | ops/s | 46456.026 | 304.000 | 178.000 |
| postgres-dml-delete-returning | parsejet | 1167973.373 | ±24123.791 | ops/s | 2120.003 | 210.000 | 126.000 |
| postgres-dml-insert-select | antlr | 55004.864 | ±1282.688 | ops/s | 31280.054 | 162.000 | 97.000 |
| postgres-dml-insert-select | javacc | 69726.177 | ±1784.915 | ops/s | 52488.043 | 260.000 | 145.000 |
| postgres-dml-insert-select | parsejet | 291624.186 | ±2440.580 | ops/s | 8000.010 | 164.000 | 101.000 |
| postgres-dml-update-returning | antlr | 178409.042 | ±3877.960 | ops/s | 12152.017 | 203.000 | 118.000 |
| postgres-dml-update-returning | javacc | 113056.453 | ±6839.169 | ops/s | 46808.026 | 306.000 | 178.000 |
| postgres-dml-update-returning | parsejet | 870345.804 | ±19369.817 | ops/s | 2736.003 | 167.000 | 104.000 |

## 复杂 DML 四线程吞吐

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |
| mysql-dml-delete-limit | antlr | 455176.136 | ±45535.822 | ops/s | 8704.019 | 280.000 | 174.000 |
| mysql-dml-delete-limit | javacc | 286589.723 | ±13596.832 | ops/s | 45954.399 | 497.000 | 301.000 |
| mysql-dml-delete-limit | parsejet | 2301699.313 | ±52137.947 | ops/s | 2104.002 | 285.000 | 164.000 |
| mysql-dml-update-limit | antlr | 93329.527 | ±20654.878 | ops/s | 37415.293 | 245.000 | 173.000 |
| mysql-dml-update-limit | javacc | 239611.000 | ±15726.168 | ops/s | 47629.951 | 426.000 | 264.000 |
| mysql-dml-update-limit | parsejet | 1169694.921 | ±6794.794 | ops/s | 4112.005 | 282.000 | 165.000 |
| postgres-dml-delete-returning | antlr | 443938.633 | ±50759.638 | ops/s | 9588.012 | 250.000 | 152.000 |
| postgres-dml-delete-returning | javacc | 278862.338 | ±20948.909 | ops/s | 46432.020 | 471.000 | 305.000 |
| postgres-dml-delete-returning | parsejet | 2441208.313 | ±9427.198 | ops/s | 2132.002 | 305.000 | 178.000 |
| postgres-dml-insert-select | antlr | 106378.954 | ±22933.564 | ops/s | 31304.595 | 196.000 | 149.000 |
| postgres-dml-insert-select | javacc | 165563.151 | ±12190.063 | ops/s | 52487.935 | 385.000 | 232.000 |
| postgres-dml-insert-select | parsejet | 588231.922 | ±3727.556 | ops/s | 8000.009 | 276.000 | 167.000 |
| postgres-dml-update-returning | antlr | 360531.965 | ±25514.114 | ops/s | 12172.015 | 256.000 | 174.000 |
| postgres-dml-update-returning | javacc | 261424.125 | ±15287.659 | ops/s | 46820.021 | 441.000 | 281.000 |
| postgres-dml-update-returning | parsejet | 1884864.087 | ±25625.684 | ops/s | 2736.003 | 276.000 | 170.000 |

## 10,000 行 INSERT 平均耗时

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |
| mysql-dml-long-list | antlr | 0.211 | ±0.001 | ms/op | 391920.629 | 119.000 | 82.000 |
| mysql-dml-long-list | javacc | 0.072 | ±0.028 | ms/op | 87040.214 | 96.000 | 55.000 |
| mysql-dml-long-list | parsejet | 0.020 | ±0.002 | ms/op | 51156.059 | 134.000 | 82.000 |
| postgresql-dml-long-list | antlr | 0.208 | ±0.004 | ms/op | 391920.619 | 120.000 | 82.000 |
| postgresql-dml-long-list | javacc | 0.065 | ±0.004 | ms/op | 87028.195 | 104.000 | 60.000 |
| postgresql-dml-long-list | parsejet | 0.019 | ±0.000 | ms/op | 45156.057 | 149.000 | 88.000 |

## DML SQL 生成探针

| 样本 | 路径/操作 | 得分 | 误差 | 单位 | 分配 B/op | GC 次数 | GC 时间 ms |
| --- | --- | ---: | ---: | --- | ---: | ---: | ---: |
| mysql-dml-insert-values | generateSql | 449.535 | ±30.583 | ns/op | 2088.001 | 272.000 | 166.000 |
| mysql-dml-long-list | generateSql | 14056.786 | ±192.921 | ns/op | 64968.042 | 270.000 | 161.000 |
| postgres-dml-insert-select | generateSql | 1813.453 | ±30.397 | ns/op | 8152.005 | 276.000 | 163.000 |
| postgres-dml-insert-values | generateSql | 666.518 | ±14.964 | ns/op | 3112.002 | 268.000 | 163.000 |
| postgresql-dml-long-list | generateSql | 12777.823 | ±132.379 | ns/op | 59768.038 | 287.000 | 174.000 |

## 分阶段剖析与解释边界

`parse-stacks.log` 同时采样 ParseJet、ANTLR4 和 JavaCC 的解析调用栈。DML SQL 生成探针基于预先解析的 ParseJet AST。调用栈不能精确拆分每次解析的阶段耗时；探针不能与解析时间相加或相减。

结果来自共享的 GitHub 托管 runner；同次运行的相对比较比跨机器绝对值更有意义。托管机器负载可能波动，结论需结合各 fork 的原始数据与复测。本语料不含真实生产 SQL，也不声称覆盖完整 DML 方言语法。

## 环境与复现

原始结果、日志和运行环境见本次 Actions artifact。工作流为 `.github/workflows/dml-jmh.yml`，由 `workflow_dispatch` 手动触发。

```text
Tue Dec 15 04:39:21 UTC 2026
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
BogoMIPS:                                4890.85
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
6f9a3c4ca9e062db06ea3882f35f379b7efb49bdf84de03285c93320778a754c  docs/benchmarks/dml-corpus-v1/01-postgresql-insert-values.json
e01db9e7ecceded5e5a60e0dfa23bc11fc19709284e9f9fd85a057884c955af7  docs/benchmarks/dml-corpus-v1/02-mysql-insert-values.json
6be5a092dcc9c1bbb010fc7a9faa31387932e05a4afbb4c836683239d3490b04  docs/benchmarks/dml-corpus-v1/03-postgresql-insert-select.json
6954017f00aa2b2c9a107d88688358ebfa43451dfafa53926b417a862a2100ec  docs/benchmarks/dml-corpus-v1/04-mysql-update-limit.json
f88ae2511476b23ef50c9da85bf9b285a567f0a228d551ce74880d73b80a587f  docs/benchmarks/dml-corpus-v1/05-mysql-delete-limit.json
0007d6b492d8ba3d5ceda719716674545ae587ffa67b6af50af4feb311a99b3c  docs/benchmarks/dml-corpus-v1/06-postgresql-update-returning.json
d4f8cdca604ab54227147a62c47f2bf26d69ca05ad715caab52367247031625d  docs/benchmarks/dml-corpus-v1/07-postgresql-delete-returning.json
1b6c6ea62b4e65c9db25c10d662401ad50cb77cfad56bbf4a00f87331672eaf4  docs/benchmarks/dml-corpus-v1/08-postgresql-rejects-mysql-update-limit.json
420406794356e1f897d54b084e8feb1062a2b8927ade2487b13dac5b70df5b8a  docs/benchmarks/dml-corpus-v1/09-mysql-rejects-postgresql-returning.json
fac9e2f492eaa98d792a0f9611d79a85ac0c51810555494357f6aa671ada4216  docs/benchmarks/dml-corpus-v1/10-mysql-incomplete-delete.json
39c054f663fa8ae1b77c5809e354613b3acbd30a2e617a97a55fea471751883a  docs/benchmarks/dml-corpus-v1/11-long-list-insert.sql
7f794ce4de0bc80495dddafbc0c4a9893a0df487894d3c6c7408b3b2bd34a6ec  docs/benchmarks/dml-corpus-v1/11-postgresql-long-list.json
559f1800f6a6959cf591f2c69d3066b4ca7650b419c30f6d491786b4b4a952bb  docs/benchmarks/dml-corpus-v1/12-mysql-long-list.json
61b5b62bb33eef85a120a8b2cbb8fa998e2a82215f608b0f09473fab76891242  docs/benchmarks/dml-corpus-v1/README.md
```
