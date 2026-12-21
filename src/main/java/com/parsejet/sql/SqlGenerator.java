package com.parsejet.sql;

import com.parsejet.sql.ast.Statement;

public final class SqlGenerator {
    private SqlGenerator() {
    }

    public static GenerationResult generate(Ast ast) {
        if (ast == null) {
            throw new IllegalArgumentException("ast must not be null");
        }
        return SqlGenerationTraversal.generate(ast.dialect(), ast.asStatement());
    }

}
