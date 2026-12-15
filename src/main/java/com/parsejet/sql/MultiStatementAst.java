package com.parsejet.sql;

import java.util.List;

public final class MultiStatementAst implements MultiStatementResult {
    private final List<ParsedStatement> statements;

    MultiStatementAst(List<ParsedStatement> statements) {
        if (statements == null) {
            throw new IllegalArgumentException("statements must not be null");
        }
        this.statements = List.copyOf(statements);
    }

    public List<ParsedStatement> statements() {
        return statements;
    }
}
