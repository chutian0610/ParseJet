package com.parsejet.sql.benchmark;

import com.parsejet.sql.Dialect;

public record DmlCorpus(
        String id,
        Category category,
        Dialect dialect,
        String sql,
        Outcome outcome,
        String expectedErrorCategory,
        ExpectedRewrite expectedRewrite
) {
    public enum Category {
        TYPICAL_SHORT,
        COMPLEX_LONG,
        DIFFICULT_BOUNDARY
    }

    public enum Outcome {
        SUCCESS,
        PARSE_ERROR
    }

    public enum ExpectedRewrite {
        NONE,
        FIRST_INSERT_VALUE,
        FIRST_ASSIGNMENT,
        DELETE_WHERE
    }

    public static DmlCorpus success(
            String id,
            Category category,
            Dialect dialect,
            String sql,
            ExpectedRewrite expectedRewrite
    ) {
        return new DmlCorpus(
                id, category, dialect, sql, Outcome.SUCCESS, null, expectedRewrite);
    }

    public static DmlCorpus parseError(
            String id,
            Category category,
            Dialect dialect,
            String sql,
            String expectedErrorCategory
    ) {
        return new DmlCorpus(
                id, category, dialect, sql, Outcome.PARSE_ERROR, expectedErrorCategory, null);
    }
}
