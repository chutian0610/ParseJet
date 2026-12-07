package com.parsejet.sql.benchmark;

import com.parsejet.baseline.antlr.AntlrBaselineParser;
import com.parsejet.baseline.javacc.JavaCcBaselineParser;
import com.parsejet.sql.Ast;
import com.parsejet.sql.ParseResult;
import com.parsejet.sql.SqlParser;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * DML SQL input to production, traversable and rewritable ASTs. The same
 * corpus and parser entry points are used by the equivalence tests.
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
    private AntlrBaselineParser antlr;
    private JavaCcBaselineParser javacc;

    @Setup(Level.Trial)
    public void setup() {
        DmlCorpus sample = DmlCorpusLoader.load().stream()
                .filter(candidate -> candidate.id().equals(sampleId))
                .filter(candidate -> candidate.outcome() == DmlCorpus.Outcome.SUCCESS)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "benchmark requires a successful DML corpus sample: " + sampleId));
        sql = sample.sql();
        parser = DmlCorpusEquivalenceValidator.parseJetParser(sample.dialect());
        antlr = AntlrBaselineParser.forDialect(sample.dialect());
        javacc = JavaCcBaselineParser.forDialect(sample.dialect());
        DmlCorpusEquivalenceValidator.validate(sample);
        DmlCorpusEquivalenceValidator.validate(sample, antlr::parseSingle);
        DmlCorpusEquivalenceValidator.validate(sample, javacc::parseSingle);
    }

    @Benchmark
    public Ast parsejet() {
        return requireAst(parser.parseSingle(sql));
    }

    @Benchmark
    public Ast antlr() {
        return requireAst(antlr.parseSingle(sql));
    }

    @Benchmark
    public Ast javacc() {
        return requireAst(javacc.parseSingle(sql));
    }

    private Ast requireAst(ParseResult result) {
        if (result instanceof Ast ast) {
            return ast;
        }
        throw new IllegalStateException("unexpected parse failure for " + sampleId + ": " + result);
    }
}
