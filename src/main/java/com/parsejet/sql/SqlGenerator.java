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
        if (dialect == null) {
            return;
        }
        if (!DmlClause.RETURNING.supports(dialect) && hasReturning(statement)) {
            throw new IllegalArgumentException(DmlClause.RETURNING.rejectionReason());
        }
        if (!DmlClause.LIMIT.supports(dialect) && hasLimit(statement)) {
            throw new IllegalArgumentException(DmlClause.LIMIT.rejectionReason());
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
