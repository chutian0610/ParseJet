package com.parsejet.sql;

import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.UpdateStatement;
import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.Statement;
import java.util.NoSuchElementException;
public final class Ast implements ParseResult {
    private final Dialect dialect;
    private final Statement statement;

    Ast(Dialect dialect, Statement statement) {
        if (dialect == null) {
            throw new IllegalArgumentException("dialect must not be null");
        }
        if (statement == null) {
            throw new IllegalArgumentException("statement must not be null");
        }
        if (statement instanceof SelectStatement selectStatement) {
            selectStatement.validateCompletion();
        }
        if (statement instanceof InsertStatement insertStatement) {
            insertStatement.validateCompletion();
        }
        if (statement instanceof UpdateStatement updateStatement) {
            updateStatement.validateCompletion();
        }
        if (statement instanceof DeleteStatement deleteStatement) {
            deleteStatement.validateCompletion();
        }
        this.dialect = dialect;
        this.statement = statement;
    }

    public Dialect dialect() {
        return dialect;
    }

    public StatementKind kind() {
        if (statement instanceof SelectStatement) {
            return StatementKind.SELECT;
        }
        if (statement instanceof InsertStatement) {
            return StatementKind.INSERT;
        }
        if (statement instanceof UpdateStatement) {
            return StatementKind.UPDATE;
        }
        if (statement instanceof DeleteStatement) {
            return StatementKind.DELETE;
        }
        throw new IllegalArgumentException("unsupported statement kind");
    }

    public SelectStatement asSelectStatement() {
        if (statement instanceof SelectStatement selectStatement) {
            return selectStatement;
        }
        throw new NoSuchElementException("AST is not a SELECT statement");
    }

    public Statement asStatement() {
        return statement;
    }
}
