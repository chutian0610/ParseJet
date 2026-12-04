package com.parsejet.sql.ast;

import java.util.Optional;

public final class DerivedTable extends Relation {
    private final Query query;
    private String alias;

    public DerivedTable(Query query, String alias) {
        this.query = query;
        this.alias = alias;
    }

    public Query query() {
        return query;
    }

    public Optional<String> alias() {
        return Optional.ofNullable(alias);
    }

    public void alias(String alias) {
        this.alias = alias;
    }

    @Override
    public String generate() {
        String sql = "(" + query.generate() + ")";
        return alias == null ? sql : sql + " AS " + alias;
    }
}
