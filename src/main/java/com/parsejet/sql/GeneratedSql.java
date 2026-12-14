package com.parsejet.sql;

public final class GeneratedSql implements GenerationResult {
    private final String text;

    GeneratedSql(String text) {
        if (text == null) {
            throw new IllegalArgumentException("text must not be null");
        }
        this.text = text;
    }

    public String text() {
        return text;
    }
}
