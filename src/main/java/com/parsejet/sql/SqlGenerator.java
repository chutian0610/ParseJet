package com.parsejet.sql;

import com.parsejet.sql.ast.Statement;

public final class SqlGenerator {
    private SqlGenerator() {
    }

    public static GenerationResult generate(Ast ast) {
        if (ast == null) {
            throw new IllegalArgumentException("ast must not be null");
        }
        Statement statement = ast.asStatement();
        GenerationError error = GenerationValidator.validate(ast.dialect(), statement);
        if (error != null) {
            return error;
        }
        return new GeneratedSql(SqlRenderer.render(statement));
    }

}
