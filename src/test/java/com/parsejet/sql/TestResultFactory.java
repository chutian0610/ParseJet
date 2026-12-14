package com.parsejet.sql;

import com.parsejet.sql.ast.Statement;

public final class TestResultFactory {
    private TestResultFactory() {
    }

    public static Ast ast(Dialect dialect, Statement statement) {
        return new Ast(dialect, statement);
    }

    public static String generatedSql(GenerationResult result) {
        return ((GeneratedSql) result).text();
    }

    public static ParseError syntaxError(String sql, int offset, String reason) {
        return new ParseError(sql, ParseErrorKind.SYNTAX, offset, reason, null, 0, null);
    }

}
