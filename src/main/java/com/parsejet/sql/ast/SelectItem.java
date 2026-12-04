package com.parsejet.sql.ast;

public final class SelectItem {
    private final String qualifier;
    private final String name;
    private final boolean literal;

    private SelectItem(String qualifier, String name) {
        this(qualifier, name, false);
    }

    private SelectItem(String qualifier, String name, boolean literal) {
        this.qualifier = qualifier;
        this.name = name;
        this.literal = literal;
    }

    public static SelectItem identifier(String qualifier, String name) {
        return new SelectItem(qualifier, name);
    }

    public static SelectItem identifier(String name) {
        return new SelectItem(null, name);
    }

    public static SelectItem literal(String value) {
        return new SelectItem(null, value, true);
    }

    public java.util.Optional<String> qualifier() {
        return java.util.Optional.ofNullable(qualifier);
    }

    public String name() {
        return name;
    }

    public boolean isLiteral() {
        return literal;
    }
}
