package com.parsejet.sql.ast;

public final class Cte {
    private final String name;
    private final Query query;

    public Cte(String name, Query query) {
        this.name = name;
        this.query = query;
    }

    public String name() {
        return name;
    }

    public Query query() {
        return query;
    }
}
