package com.parsejet.sql.ast;

public final class Cte {
    private final String name;
    private final Query query;

    public static Cte of(String name, Query query) {
        require(name, "name");
        require(query, "query");
        return new Cte(name, query);
    }

    Cte(String name, Query query) {
        this.name = name;
        this.query = query;
    }

    public String name() {
        return name;
    }

    public Query query() {
        return query;
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
