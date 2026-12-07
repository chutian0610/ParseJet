package com.parsejet.sql.benchmark;

import com.parsejet.sql.Ast;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.ParseError;
import com.parsejet.sql.ParseResult;
import com.parsejet.sql.SqlGenerator;
import com.parsejet.sql.SqlParser;
import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.Statement;
import com.parsejet.sql.ast.UpdateStatement;
import java.util.Optional;

public final class DmlCorpusEquivalenceValidator {
    private DmlCorpusEquivalenceValidator() {
    }

    public static void validate(DmlCorpus sample) {
        validateResult(sample, parseJetParser(sample.dialect())::parseSingle);
    }

    public static void validate(DmlCorpus sample, ParseFunction parser) {
        Output output = validateResult(sample, parser);
        if (sample.outcome() == DmlCorpus.Outcome.SUCCESS) {
            Output expected = validateResult(sample, parseJetParser(sample.dialect())::parseSingle);
            if (!output.equals(expected)) {
                throw new AssertionError(sample.id()
                        + ": normalized or rewritten SQL differs from ParseJet output");
            }
        }
    }

    public static SqlParser parseJetParser(Dialect dialect) {
        return dialect == Dialect.POSTGRESQL_18
                ? SqlParser.postgreSql18()
                : SqlParser.mySql84();
    }

    private static Output validateResult(DmlCorpus sample, ParseFunction parser) {
        ParseResult result = parser.parse(sample.sql());

        if (sample.outcome() == DmlCorpus.Outcome.PARSE_ERROR) {
            ParseError error = Optional.ofNullable(asError(result))
                    .orElseThrow(() -> new AssertionError(sample.id() + ": expected error for "
                            + sample.dialect() + " sql=" + sample.sql() + ", got " + result));
            assertErrorCategory(sample, error);
            return null;
        }

        Ast ast = Optional.ofNullable(asAst(result))
                .orElseThrow(() -> new AssertionError(sample.id() + ": expected AST, got " + result));
        requireDml(sample, ast);
        String normalizedSql = SqlGenerator.generate(ast);
        validateNormalizedSql(sample, ast, normalizedSql);
        rewrite(ast, sample.expectedRewrite());
        String rewrittenSql = SqlGenerator.generate(ast);
        validateRewrittenSql(sample, rewrittenSql);
        return new Output(normalizedSql, rewrittenSql);
    }

    private record Output(String normalizedSql, String rewrittenSql) {
    }

    private static Ast asAst(ParseResult result) {
        return result instanceof Ast ast ? ast : null;
    }

    private static ParseError asError(ParseResult result) {
        return result instanceof ParseError error ? error : null;
    }

    @FunctionalInterface
    public interface ParseFunction {
        ParseResult parse(String sql);
    }

    private static void assertErrorCategory(DmlCorpus sample, ParseError error) {
        if ("dialect".equals(sample.expectedErrorCategory())) {
            if (error.offset() < 0 || error.reason() == null || error.reason().isBlank()) {
                throw new AssertionError(
                        sample.id() + ": unexpected dialect rejection " + error);
            }
            return;
        }
        if ("syntax".equals(sample.expectedErrorCategory())) {
            if (error.offset() < 0 || error.line().isEmpty() || error.column().isEmpty()) {
                throw new AssertionError(sample.id() + ": incomplete syntax error " + error);
            }
            return;
        }
        throw new AssertionError(sample.id() + ": unknown expected error category");
    }

    private static void requireDml(DmlCorpus sample, Ast ast) {
        Statement statement = ast.asStatement();
        if (statement instanceof SelectStatement) {
            throw new AssertionError(sample.id() + ": DML corpus must not contain SELECT");
        }
        if (!(statement instanceof InsertStatement
                || statement instanceof UpdateStatement
                || statement instanceof DeleteStatement)) {
            throw new AssertionError(sample.id() + ": unsupported statement " + statement);
        }
    }

    private static void validateNormalizedSql(
            DmlCorpus sample,
            Ast ast,
            String normalizedSql
    ) {
        if (normalizedSql == null || normalizedSql.isBlank()) {
            throw new AssertionError(sample.id() + ": blank normalized SQL");
        }
        if (ast.dialect() != sample.dialect()) {
            throw new AssertionError(sample.id() + ": AST dialect does not match sample");
        }
    }

    private static void rewrite(Ast ast, DmlCorpus.ExpectedRewrite rewrite) {
        switch (rewrite) {
            case FIRST_INSERT_VALUE -> {
                InsertStatement statement = (InsertStatement) ast.asStatement();
                if (statement.values().isEmpty() || statement.values().get(0).isEmpty()) {
                    throw new AssertionError("INSERT VALUES rewrite requires a value");
                }
                statement.values().get(0).set(0,
                        com.parsejet.sql.ast.Expression.numericLiteral("42"));
            }
            case FIRST_ASSIGNMENT -> {
                UpdateStatement statement = (UpdateStatement) ast.asStatement();
                if (statement.assignments().isEmpty()) {
                    throw new AssertionError("UPDATE rewrite requires an assignment");
                }
                statement.assignments().set(0, new UpdateStatement.Assignment(
                        "rewritten",
                        com.parsejet.sql.ast.Expression.numericLiteral("42")));
            }
            case DELETE_WHERE -> ((DeleteStatement) ast.asStatement())
                    .where(com.parsejet.sql.ast.Expression.numericLiteral("42"));
            case NONE -> requireNoRewrite(ast.asStatement());
        }
    }

    private static void validateRewrittenSql(DmlCorpus sample, String rewrittenSql) {
        if (sample.expectedRewrite() == DmlCorpus.ExpectedRewrite.NONE) {
            return;
        }
        String normalized = rewrittenSql.toUpperCase(java.util.Locale.ROOT);
        boolean visible = switch (sample.expectedRewrite()) {
            case FIRST_INSERT_VALUE -> normalized.contains("42");
            case FIRST_ASSIGNMENT -> normalized.contains("REWRITTEN = 42");
            case DELETE_WHERE -> normalized.contains("WHERE 42");
            case NONE -> true;
        };
        if (!visible) {
            throw new AssertionError(
                    sample.id() + ": " + sample.expectedRewrite() + " rewrite is not visible");
        }
    }

    private static void requireNoRewrite(Statement statement) {
        if (!(statement instanceof InsertStatement insert) || insert.query().isEmpty()) {
            throw new AssertionError("NONE rewrite is reserved for INSERT SELECT corpus");
        }
    }
}
