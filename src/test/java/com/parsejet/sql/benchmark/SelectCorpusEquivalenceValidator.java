package com.parsejet.sql.benchmark;

import com.parsejet.sql.Ast;
import com.parsejet.sql.ParseError;
import com.parsejet.sql.ParseResult;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectBody;
import java.util.List;
import java.util.Locale;

public final class SelectCorpusEquivalenceValidator {
    private SelectCorpusEquivalenceValidator() {
    }

    public static void validate(SelectCorpus sample) {
        validateResult(sample, CorpusEquivalence.parseJetParser(sample.dialect())::parseSingle);
    }

    public static void validate(SelectCorpus sample, ParseFunction parser) {
        CorpusEquivalence.compareSuccess(sample.id(), validateResult(sample, parser),
                () -> validateResult(sample, CorpusEquivalence.parseJetParser(sample.dialect())::parseSingle));
    }

    private static CorpusEquivalence.Output validateResult(SelectCorpus sample, ParseFunction parser) {
        ParseResult result = parser.parseSingle(sample.sql());
        if (sample.outcome() == SelectCorpus.Outcome.PARSE_ERROR) {
            CorpusEquivalence.requireError(sample.id(), sample.dialect(), sample.sql(), result,
                    error -> assertErrorCategory(sample, error));
            return null;
        }
        return CorpusEquivalence.validateSuccess(sample.id(), sample.dialect(), result,
                ast -> { },
                ast -> rewrite(sample, ast),
                sql -> validateRewrittenSql(sample, sql));
    }

    @FunctionalInterface
    public interface ParseFunction {
        ParseResult parseSingle(String sql);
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

    private static void rewrite(SelectCorpus sample, Ast ast) {
        SelectCorpus.ExpectedRewrite rewrite = sample.expectedRewrite();
        if (!(ast.asSelectStatement().query().body() instanceof SelectBody body)) {
            if (rewrite != SelectCorpus.ExpectedRewrite.NONE) {
                throw new AssertionError(sample.id() + ": set operation corpus must use NONE rewrite");
            }
            return;
        }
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
