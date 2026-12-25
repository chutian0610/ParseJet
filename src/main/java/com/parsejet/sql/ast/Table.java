package com.parsejet.sql.ast;

import java.util.Optional;

public final class Table extends Relation {
    private final String name;
    private String alias;

    public static Table of(String name, String alias) {
        require(name, "name");
        return new Table(name, alias);
    }

    Table(String name, String alias) {
        this.name = name;
        this.alias = alias;
    }

    @Override
    boolean isShapeComplete() {
        return true;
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

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
