package com.parsejet.sql.ast;

public final class SelectStatement implements Statement {
    private final Query query;

    public SelectStatement(Query query) {
        this.query = query;
    }

    public Query query() {
        return query;
    }

    @Override
    public String generate() {
        return query.generate();
    }
}
