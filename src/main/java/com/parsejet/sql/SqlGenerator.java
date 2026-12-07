package com.parsejet.sql;

import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.Statement;
import com.parsejet.sql.ast.UpdateStatement;

public final class SqlGenerator {
    private SqlGenerator() {
    }

    public static String generate(Ast ast) {
        Statement statement = ast.asStatement();
        validateDialect(ast.dialect(), statement);
        return statement.generate();
    }

    private static void validateDialect(Dialect dialect, Statement statement) {
        if (dialect == Dialect.MYSQL_8_4 && hasReturning(statement)) {
            throw new IllegalArgumentException("RETURNING is only supported by PostgreSQL");
        }
        if (dialect == Dialect.POSTGRESQL_18 && hasLimit(statement)) {
            throw new IllegalArgumentException("LIMIT is only supported by MySQL");
        }
    }

    private static boolean hasReturning(Statement statement) {
        if (statement instanceof InsertStatement insert) {
            return !insert.returning().isEmpty();
        }
        if (statement instanceof UpdateStatement update) {
            return !update.returning().isEmpty();
        }
        return statement instanceof DeleteStatement delete && !delete.returning().isEmpty();
    }

    private static boolean hasLimit(Statement statement) {
        if (statement instanceof UpdateStatement update) {
            return update.limit().isPresent();
        }
        return statement instanceof DeleteStatement delete && delete.limit().isPresent();
    }
}
