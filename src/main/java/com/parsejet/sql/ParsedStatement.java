package com.parsejet.sql;

public final class ParsedStatement {
    private final int statementIndex;
    private final Ast ast;
    private final int startOffset;
    private final int endOffset;

    ParsedStatement(
            int statementIndex,
            Ast ast,
            int startOffset,
            int endOffset
    ) {
        if (statementIndex < 0) {
            throw new IllegalArgumentException("statementIndex must not be negative");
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
        this.ast = ast;
        this.startOffset = startOffset;
        this.endOffset = endOffset;
    }

    public int statementIndex() {
        return statementIndex;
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
