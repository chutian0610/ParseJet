#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
if [[ "${DML_JMH_SKIP_BUILD:-0}" != 1 ]]; then
    mvn -B -ntp verify
    mvn -B -ntp dependency:build-classpath \
        -DincludeScope=test -Dmdep.outputFile=target/jmh-classpath.txt
fi

if [[ ! -s target/jmh-classpath.txt ]]; then
    echo "Missing target/jmh-classpath.txt; build the benchmark first." >&2
    exit 1
fi

# Invoke with ordinary JMH options, e.g. -bm avgt -p sampleId=postgres-dml-insert-values.
# DML_JMH_BENCHMARK can select AST phase probes instead of end-to-end parsing.
exec java -cp "target/test-classes:target/classes:$(cat target/jmh-classpath.txt)" \
    org.openjdk.jmh.Main "${DML_JMH_BENCHMARK:-com.parsejet.sql.benchmark.DmlParseBenchmark.*}" "$@"
