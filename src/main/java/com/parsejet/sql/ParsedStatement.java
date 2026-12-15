package com.parsejet.sql;

import com.parsejet.sql.ast.Statement;

public final class ParsedStatement {
    private final int statementIndex;
    private final Dialect dialect;
    private final StatementKind kind;
    private final Statement statement;
    private final Ast ast;
    private final int startOffset;
    private final int endOffset;

    ParsedStatement(
            int statementIndex,
            Dialect dialect,
            StatementKind kind,
            Statement statement,
            Ast ast,
            int startOffset,
            int endOffset
    ) {
        if (statementIndex < 0) {
            throw new IllegalArgumentException("statementIndex must not be negative");
        }
        if (dialect == null) {
            throw new IllegalArgumentException("dialect must not be null");
        }
        if (kind == null) {
            throw new IllegalArgumentException("kind must not be null");
        }
        if (statement == null) {
            throw new IllegalArgumentException("statement must not be null");
        }
        if (ast == null) {
            throw new IllegalArgumentException("ast must not be null");
        }
        if (startOffset < 0) {
            throw new IllegalArgumentException("startOffset must not be negative");
        }
        if (endOffset < startOffset) {
            throw new IllegalArgumentException("endOffset must not precede startOffset");
        }
        this.statementIndex = statementIndex;
        this.dialect = dialect;
        this.kind = kind;
        this.statement = statement;
        this.ast = ast;
        this.startOffset = startOffset;
        this.endOffset = endOffset;
    }

    public int statementIndex() {
        return statementIndex;
    }

    public Dialect dialect() {
        return dialect;
    }

    public StatementKind kind() {
        return kind;
    }

    public Statement statement() {
        return statement;
    }

    public Ast ast() {
        return ast;
    }

    public int startOffset() {
        return startOffset;
    }

    public int endOffset() {
        return endOffset;
    }
}
