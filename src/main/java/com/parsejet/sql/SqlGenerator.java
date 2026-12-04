package com.parsejet.sql;

import com.parsejet.sql.ast.SelectStatement;

public final class SqlGenerator {
    private SqlGenerator() {
    }

    public static String generate(Ast ast) {
        return ast.asSelectStatement().query().generate();
    }
}
