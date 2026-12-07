package com.parsejet.sql;

import com.parsejet.sql.ast.SelectStatement;
import java.util.NoSuchElementException;

public final class Ast implements ParseResult {
    private final Dialect dialect;
    private final SelectStatement statement;

    public Ast(Dialect dialect, SelectStatement statement) {
        this.dialect = dialect;
        this.statement = statement;
    }

    public Dialect dialect() {
        return dialect;
    }

    public SelectStatement asSelectStatement() {
        if (statement == null) {
            throw new NoSuchElementException("AST is not a SELECT statement");
        }
        return statement;
    }

    public ParseError asError() {
        throw new IllegalStateException("AST represents a successful parse");
    }
}
