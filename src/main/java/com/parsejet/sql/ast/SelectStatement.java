package com.parsejet.sql.ast;

public final class SelectStatement {
    private final Query query;

    public SelectStatement(Query query) {
        this.query = query;
    }

    public Query query() {
        return query;
    }
}
