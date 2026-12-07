package com.parsejet.sql.benchmark;

import com.parsejet.baseline.antlr.AntlrBaselineParser;
import com.parsejet.baseline.javacc.JavaCcBaselineParser;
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
    private SqlParser parsejet;
    private AntlrBaselineParser antlr;
    private JavaCcBaselineParser javacc;

    @Setup(Level.Trial)
    public void setup() {
        SelectCorpus sample = SelectCorpusLoader.load().stream()
                .filter(candidate -> candidate.id().equals(sampleId))
                .filter(candidate -> candidate.outcome() == SelectCorpus.Outcome.SUCCESS)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "benchmark requires a successful corpus sample: " + sampleId));
        sql = sample.sql();
        Dialect dialect = sample.dialect();
        parsejet = dialect == Dialect.POSTGRESQL_18 ? SqlParser.postgreSql18() : SqlParser.mySql84();
        antlr = AntlrBaselineParser.forDialect(dialect);
        javacc = JavaCcBaselineParser.forDialect(dialect);
        SelectCorpusEquivalenceValidator.validate(sample);
        SelectCorpusEquivalenceValidator.validate(sample, antlr::parseSingle);
        SelectCorpusEquivalenceValidator.validate(sample, javacc::parseSingle);
    }

    @Benchmark
    public Ast parsejet() {
        return requireAst(parsejet.parseSingle(sql));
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
