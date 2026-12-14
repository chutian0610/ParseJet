package com.parsejet.sql;

import java.util.List;

public final class GenerationError implements GenerationResult {
    private final String reason;
    private final List<String> constructPath;
    private final Dialect dialect;

    GenerationError(String reason, List<String> constructPath, Dialect dialect) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("reason must not be blank");
        }
        if (constructPath == null) {
            throw new IllegalArgumentException("constructPath must not be null");
        }
        if (dialect == null) {
            throw new IllegalArgumentException("dialect must not be null");
        }
        this.reason = reason;
        this.constructPath = List.copyOf(constructPath);
        this.dialect = dialect;
    }

    public String reason() {
        return reason;
    }

    public List<String> constructPath() {
        return constructPath;
    }

    public Dialect dialect() {
        return dialect;
    }
}
