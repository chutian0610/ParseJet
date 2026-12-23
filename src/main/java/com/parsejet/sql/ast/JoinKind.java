package com.parsejet.sql.ast;

public enum JoinKind {
    COMMA(","),
    INNER("JOIN"),
    CROSS("CROSS JOIN"),
    LEFT("LEFT JOIN"),
    RIGHT("RIGHT JOIN"),
    FULL("FULL JOIN");

    private final String label;

    JoinKind(String label) {
        this.label = label;
    }

    String label() {
        return label;
    }
}
