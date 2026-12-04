package com.parsejet.sql.ast;

import java.util.Optional;

public final class Table extends Relation {
    private final String name;
    private String alias;

    public Table(String name, String alias) {
        this.name = name;
        this.alias = alias;
    }

    public String name() {
        return name;
    }

    public Optional<String> alias() {
        return Optional.ofNullable(alias);
    }

    public void alias(String alias) {
        this.alias = alias;
    }

    @Override
    public String generate() {
        return alias == null ? name : name + " AS " + alias;
    }
}
