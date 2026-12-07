package com.parsejet.sql.benchmark;

import com.parsejet.baseline.antlr.AntlrBaselineParser;
import com.parsejet.baseline.javacc.JavaCcBaselineParser;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.ParseResult;
import com.parsejet.sql.SqlParser;
import java.util.Map;
import java.util.function.Function;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * SQL input to a production, traversable and rewritable AST. The same corpus and
 * parser entry points are used by the equivalence tests.
 */
@State(Scope.Thread)
public class SelectParseBenchmark {
    @Param({
        "postgres-short-select", "mysql-short-select",
        "postgres-complex-long", "mysql-complex-long",
        "postgres-set-operation", "mysql-set-operation",
        "postgresql-long-list", "mysql-long-list"
    })
    public String sampleId;

    private String sql;
    private Function<String, ParseResult> parsejet;
    private Function<String, ParseResult> antlr;
    private Function<String, ParseResult> javacc;

    @Setup(Level.Trial)
    public void setup() {
        Map<String, SelectCorpus> samples = SelectCorpusLoader.load().stream()
                .collect(java.util.stream.Collectors.toMap(SelectCorpus::id, Function.identity()));
        SelectCorpus sample = samples.get(sampleId);
        if (sample == null || sample.outcome() != SelectCorpus.Outcome.SUCCESS) {
            throw new IllegalArgumentException("benchmark requires a successful corpus sample: " + sampleId);
        }
        sql = sample.sql();
        Dialect dialect = sample.dialect();
        parsejet = (dialect == Dialect.POSTGRESQL_18
                ? SqlParser.postgreSql18() : SqlParser.mySql84())::parseSingle;
        antlr = AntlrBaselineParser.forDialect(dialect)::parseSingle;
        javacc = JavaCcBaselineParser.forDialect(dialect)::parseSingle;
        SelectCorpusEquivalenceValidator.validate(sample, parsejet::apply);
        SelectCorpusEquivalenceValidator.validate(sample, antlr::apply);
        SelectCorpusEquivalenceValidator.validate(sample, javacc::apply);
    }

    @Benchmark
    public ParseResult parsejet() {
        return parsejet.apply(sql);
    }

    @Benchmark
    public ParseResult antlr() {
        return antlr.apply(sql);
    }

    @Benchmark
    public ParseResult javacc() {
        return javacc.apply(sql);
    }
}
