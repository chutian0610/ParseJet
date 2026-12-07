package com.parsejet.sql.benchmark;

import com.parsejet.sql.Ast;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.ParseResult;
import com.parsejet.sql.SqlParser;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * ParseJet SQL input to a production, traversable and rewritable DML AST.
 * ANTLR4 and JavaCC baselines are intentionally excluded while their grammars
 * remain SELECT-only; the corpus README documents this limitation.
 */
@State(Scope.Thread)
public class DmlParseBenchmark {
    @Param({
        "postgres-dml-insert-values", "mysql-dml-insert-values",
        "postgres-dml-insert-select", "mysql-dml-update-limit",
        "mysql-dml-delete-limit", "postgres-dml-update-returning",
        "postgres-dml-delete-returning", "postgresql-dml-long-list",
        "mysql-dml-long-list"
    })
    public String sampleId;

    private String sql;
    private SqlParser parser;

    @Setup(Level.Trial)
    public void setup() {
        DmlCorpus sample = DmlCorpusLoader.load().stream()
                .filter(candidate -> candidate.id().equals(sampleId))
                .filter(candidate -> candidate.outcome() == DmlCorpus.Outcome.SUCCESS)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "benchmark requires a successful DML corpus sample: " + sampleId));
        sql = sample.sql();
        parser = sample.dialect() == Dialect.POSTGRESQL_18
                ? SqlParser.postgreSql18() : SqlParser.mySql84();
        DmlCorpusEquivalenceValidator.validate(sample);
    }

    @Benchmark
    public Ast parsejet() {
        return requireAst(parser.parseSingle(sql));
    }

    private Ast requireAst(ParseResult result) {
        if (result instanceof Ast ast) {
            return ast;
        }
        throw new IllegalStateException("unexpected parse failure for " + sampleId + ": " + result);
    }
}
