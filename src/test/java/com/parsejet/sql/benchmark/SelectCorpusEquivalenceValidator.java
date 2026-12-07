package com.parsejet.sql.benchmark;

import com.parsejet.sql.Ast;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.ParseError;
import com.parsejet.sql.ParseResult;
import com.parsejet.sql.SqlGenerator;
import com.parsejet.sql.SqlParser;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectBody;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class SelectCorpusEquivalenceValidator {
    private SelectCorpusEquivalenceValidator() {
    }

    public static void validate(SelectCorpus sample) {
        SqlParser parser = sample.dialect() == Dialect.POSTGRESQL_18
                ? SqlParser.postgreSql18()
                : SqlParser.mySql84();
        validateResult(sample, parser::parseSingle);
    }

    public static void validate(SelectCorpus sample, ParseFunction parser) {
        Output output = validateResult(sample, parser);
        if (sample.outcome() == SelectCorpus.Outcome.SUCCESS) {
            SqlParser reference = sample.dialect() == Dialect.POSTGRESQL_18
                    ? SqlParser.postgreSql18()
                    : SqlParser.mySql84();
            Output expected = validateResult(sample, reference::parseSingle);
            if (!output.equals(expected)) {
                throw new AssertionError(sample.id()
                        + ": normalized or rewritten SQL differs from ParseJet output");
            }
        }
    }

    private static Output validateResult(SelectCorpus sample, ParseFunction parser) {
        ParseResult result = parser.parse(sample.sql());

        if (sample.outcome() == SelectCorpus.Outcome.PARSE_ERROR) {
            ParseError error = Optional.ofNullable(asError(result))
                    .orElseThrow(() -> new AssertionError(sample.id() + ": expected error for "
                            + sample.dialect() + " sql=" + sample.sql() + ", got " + result));
            assertErrorCategory(sample, error);
            return null;
        }

        Ast ast = Optional.ofNullable(asAst(result))
                .orElseThrow(() -> new AssertionError(sample.id() + ": expected AST, got " + result));
        String normalizedSql = SqlGenerator.generate(ast);
        validateNormalizedSql(sample, ast, normalizedSql);
        if (ast.asSelectStatement().query().body() instanceof SelectBody) {
            rewrite(ast, sample.expectedRewrite());
        } else if (sample.expectedRewrite() != SelectCorpus.ExpectedRewrite.NONE) {
            throw new AssertionError(sample.id() + ": set operation corpus must use NONE rewrite");
        }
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

    private static void assertErrorCategory(SelectCorpus sample, ParseError error) {
        if ("dialect".equals(sample.expectedErrorCategory())) {
            if (error.offset() < 7 || error.reason() == null || error.reason().isBlank()) {
                throw new AssertionError(sample.id() + ": unexpected dialect rejection " + error);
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

    private static void validateNormalizedSql(
            SelectCorpus sample,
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

    private static void rewrite(Ast ast, SelectCorpus.ExpectedRewrite rewrite) {
        if (ast.asSelectStatement().query().body() instanceof com.parsejet.sql.ast.SetOperation) {
            if (rewrite != SelectCorpus.ExpectedRewrite.NONE) {
                throw new AssertionError("set operation corpus must use NONE rewrite");
            }
            return;
        }
        SelectBody body = (SelectBody) ast.asSelectStatement().query().body();
        switch (rewrite) {
            case FIRST_PROJECTION -> body.items().set(0, com.parsejet.sql.ast.SelectItem.of(
                    Expression.identifier(null, "rewritten")));
            case COUNT_ALIAS -> body.items().set(0, com.parsejet.sql.ast.SelectItem.of(
                    Expression.function("count", List.of(Expression.star(List.of())), null),
                    "rewritten_count"));
            case NONE -> throw new AssertionError("success corpus requires a declared rewrite");
        }
    }

    private static void validateRewrittenSql(SelectCorpus sample, String rewrittenSql) {
        if (sample.expectedRewrite() == SelectCorpus.ExpectedRewrite.FIRST_PROJECTION
                && !rewrittenSql.toUpperCase(Locale.ROOT).contains("REWRITTEN")) {
            throw new AssertionError(sample.id() + ": first projection rewrite is not visible");
        }
        if (sample.expectedRewrite() == SelectCorpus.ExpectedRewrite.COUNT_ALIAS
                && !rewrittenSql.toUpperCase(Locale.ROOT).contains("COUNT(*) AS REWRITTEN_COUNT")) {
            throw new AssertionError(sample.id() + ": aggregate rewrite is not visible");
        }
    }
}
