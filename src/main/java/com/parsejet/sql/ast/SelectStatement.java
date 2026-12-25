package com.parsejet.sql.ast;

public final class SelectStatement implements Statement {
    private final Query query;

    public static SelectStatement of(Query query) {
        if (query == null) {
            throw new IllegalArgumentException("query must not be null");
        }
        return new SelectStatement(query);
    }

    SelectStatement(Query query) {
        this.query = query;
    }

    public Query query() {
        return query;
    }

    public void validateCompletion() {
        validateShape();
    }

    void validateShape() {
        query.validateShape();
    }
}
