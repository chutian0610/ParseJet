package com.parsejet.sql;

import java.util.Optional;

public final class ParseError implements ParseResult {
    private final int offset;
    private final String reason;
    private final int line;
    private final int column;

    public ParseError(String sql, int offset, String reason) {
        this.offset = offset;
        this.reason = reason;
        int safeOffset = Math.min(Math.max(offset, 0), sql.length());
        int calculatedLine = 1;
        int calculatedColumn = 1;
        for (int index = 0; index < safeOffset; index++) {
            if (sql.charAt(index) == '\n') {
                calculatedLine++;
                calculatedColumn = 1;
            } else {
                calculatedColumn++;
            }
        }
        this.line = calculatedLine;
        this.column = calculatedColumn;
    }

    public int offset() {
        return offset;
    }

    public String reason() {
        return reason;
    }

    public Optional<Integer> line() {
        return Optional.of(line);
    }

    public Optional<Integer> column() {
        return Optional.of(column);
    }
}
