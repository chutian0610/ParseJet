package com.parsejet.sql.benchmark;

import com.parsejet.sql.Ast;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.ParseError;
import com.parsejet.sql.ParseResult;
import com.parsejet.sql.SqlParser;
import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.InsertValueRow;
import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.Statement;
import com.parsejet.sql.ast.UpdateStatement;
import java.util.List;

public final class DmlCorpusEquivalenceValidator {
    private DmlCorpusEquivalenceValidator() {
    }

    public static void validate(DmlCorpus sample) {
        validateResult(sample, parseJetParser(sample.dialect())::parseSingle);
    }

    public static void validate(DmlCorpus sample, ParseFunction parser) {
        CorpusEquivalence.compareSuccess(sample.id(), validateResult(sample, parser),
                () -> validateResult(sample, parseJetParser(sample.dialect())::parseSingle));
    }

    public static SqlParser parseJetParser(Dialect dialect) {
        return CorpusEquivalence.parseJetParser(dialect);
    }

    private static CorpusEquivalence.Output validateResult(DmlCorpus sample, ParseFunction parser) {
        ParseResult result = parser.parseSingle(sample.sql());
        if (sample.outcome() == DmlCorpus.Outcome.PARSE_ERROR) {
            CorpusEquivalence.requireError(sample.id(), sample.dialect(), sample.sql(), result,
                    error -> assertErrorCategory(sample, error));
            return null;
        }
        return CorpusEquivalence.validateSuccess(sample.id(), sample.dialect(), result,
                ast -> requireDml(sample, ast),
                ast -> rewrite(ast, sample.expectedRewrite()),
                sql -> validateRewrittenSql(sample, sql));
    }

    @FunctionalInterface
    public interface ParseFunction {
        ParseResult parseSingle(String sql);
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

    private static void rewrite(Ast ast, DmlCorpus.ExpectedRewrite rewrite) {
        switch (rewrite) {
            case FIRST_INSERT_VALUE -> {
                InsertStatement statement = (InsertStatement) ast.asStatement();
                if (statement.values().isEmpty() || statement.values().get(0).values().isEmpty()) {
                    throw new AssertionError("INSERT VALUES rewrite requires a value");
                }
                statement.setValueRow(0, List.of(
                        com.parsejet.sql.ast.Expression.numericLiteral("42")));
            }
            case FIRST_ASSIGNMENT -> {
                UpdateStatement statement = (UpdateStatement) ast.asStatement();
                if (statement.assignments().isEmpty()) {
                    throw new AssertionError("UPDATE rewrite requires an assignment");
                }
                statement.setAssignment(0, new UpdateStatement.Assignment(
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
