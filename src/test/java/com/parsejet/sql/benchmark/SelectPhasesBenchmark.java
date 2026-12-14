package com.parsejet.sql.benchmark;

import com.parsejet.sql.Ast;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.SqlGenerator;
import com.parsejet.sql.SqlParser;
import com.parsejet.sql.TestResultFactory;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

/**
 * Separate AST operation probes. These are diagnostic measurements and must
 * never be added to or subtracted from end-to-end parser times.
 */
@State(Scope.Thread)
public class SelectPhasesBenchmark {
    @Param({
        "postgres-short-select", "mysql-short-select",
        "postgres-complex-long", "mysql-complex-long",
        "postgresql-long-list", "mysql-long-list"
    })
    public String sampleId;

    private Ast ast;
    private SelectBody body;
    private SelectItem original;
    private SelectItem replacement;
    private boolean replaced;

    @Setup(Level.Trial)
    public void setup() {
        SelectCorpus sample = SelectCorpusLoader.load().stream()
                .filter(candidate -> candidate.id().equals(sampleId))
                .findFirst().orElseThrow();
        SqlParser parser = sample.dialect() == Dialect.POSTGRESQL_18
                ? SqlParser.postgreSql18() : SqlParser.mySql84();
        SelectCorpusEquivalenceValidator.validate(sample, parser::parseSingle);
        ast = (Ast) parser.parseSingle(sample.sql());
        body = (SelectBody) ast.asSelectStatement().query().body();
        original = body.items().get(0);
        replacement = SelectItem.of(Expression.identifier(null, "rewritten"));
    }

    @Benchmark
    public void traverseProjections(Blackhole blackhole) {
        for (SelectItem item : body.items()) {
            blackhole.consume(item);
        }
    }

    @Benchmark
    public SelectItem rewriteFirstProjection() {
        replaced = !replaced;
        SelectItem next = replaced ? replacement : original;
        body.items().set(0, next);
        return next;
    }

    @Benchmark
    public String generateSql() {
        return TestResultFactory.generatedSql(SqlGenerator.generate(ast));
    }
}
