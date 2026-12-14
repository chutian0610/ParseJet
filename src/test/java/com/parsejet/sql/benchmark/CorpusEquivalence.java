package com.parsejet.sql.benchmark;

import com.parsejet.sql.Ast;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.ParseError;
import com.parsejet.sql.ParseResult;
import com.parsejet.sql.SqlGenerator;
import com.parsejet.sql.SqlParser;
import com.parsejet.sql.TestResultFactory;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class CorpusEquivalence {
    private CorpusEquivalence() {
    }

    static SqlParser parseJetParser(Dialect dialect) {
        return dialect == Dialect.POSTGRESQL_18
                ? SqlParser.postgreSql18()
                : SqlParser.mySql84();
    }

    static void requireError(String id, Dialect dialect, String sql, ParseResult result,
                             Consumer<ParseError> check) {
        if (!(result instanceof ParseError error)) {
            throw new AssertionError(id + ": expected error for "
                    + dialect + " sql=" + sql + ", got " + result);
        }
        check.accept(error);
    }

    static Output validateSuccess(String id, Dialect dialect, ParseResult result,
                                  Consumer<Ast> checkStatement, Consumer<Ast> rewrite,
                                  Consumer<String> checkRewrittenSql) {
        if (!(result instanceof Ast ast)) {
            throw new AssertionError(id + ": expected AST, got " + result);
        }
        checkStatement.accept(ast);
        String normalizedSql = TestResultFactory.generatedSql(SqlGenerator.generate(ast));
        if (normalizedSql == null || normalizedSql.isBlank()) {
            throw new AssertionError(id + ": blank normalized SQL");
        }
        if (ast.dialect() != dialect) {
            throw new AssertionError(id + ": AST dialect does not match sample");
        }
        rewrite.accept(ast);
        String rewrittenSql = TestResultFactory.generatedSql(SqlGenerator.generate(ast));
        checkRewrittenSql.accept(rewrittenSql);
        return new Output(normalizedSql, rewrittenSql);
    }

    static void compareSuccess(String id, Output output, Supplier<Output> reference) {
        if (output != null && !output.equals(reference.get())) {
            throw new AssertionError(id + ": normalized or rewritten SQL differs from ParseJet output");
        }
    }

    record Output(String normalizedSql, String rewrittenSql) {
    }
}
