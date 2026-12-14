package com.parsejet.sql.benchmark;

import com.parsejet.sql.Ast;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.SqlGenerator;
import com.parsejet.sql.SqlParser;
import com.parsejet.sql.TestResultFactory;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * DML AST operation probes. These are diagnostic measurements and must never
 * be added to or subtracted from end-to-end parser times.
 */
@State(Scope.Thread)
public class DmlPhasesBenchmark {
    @Param({
        "postgres-dml-insert-values", "mysql-dml-insert-values",
        "postgres-dml-insert-select", "postgresql-dml-long-list",
        "mysql-dml-long-list"
    })
    public String sampleId;

    private Ast ast;

    @Setup(Level.Trial)
    public void setup() {
        DmlCorpus sample = DmlCorpusLoader.load().stream()
                .filter(candidate -> candidate.id().equals(sampleId))
                .findFirst().orElseThrow();
        SqlParser parser = sample.dialect() == Dialect.POSTGRESQL_18
                ? SqlParser.postgreSql18() : SqlParser.mySql84();
        DmlCorpusEquivalenceValidator.validate(sample);
        ast = (Ast) parser.parseSingle(sample.sql());
    }

    @Benchmark
    public String generateSql() {
        return TestResultFactory.generatedSql(SqlGenerator.generate(ast));
    }
}
