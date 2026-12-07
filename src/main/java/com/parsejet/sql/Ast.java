package com.parsejet.sql;

import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.Statement;
import java.util.NoSuchElementException;

public final class Ast implements ParseResult {
    private final Dialect dialect;
    private final Statement statement;

    public Ast(Dialect dialect, Statement statement) {
        this.dialect = dialect;
        this.statement = statement;
    }

    public Dialect dialect() {
        return dialect;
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

    public ParseError asError() {
        throw new IllegalStateException("AST represents a successful parse");
    }
}
