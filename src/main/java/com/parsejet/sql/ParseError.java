package com.parsejet.sql;

import java.util.Optional;

public final class ParseError implements ParseResult, MultiStatementResult {
    private final ParseErrorKind kind;
    private final int offset;
    private final String reason;
    private final Integer endOffset;
    private final int statementIndex;
    private final UnsupportedStatementFamily unsupportedFamily;
    private final int line;
    private final int column;

    ParseError(
            String sql,
            ParseErrorKind kind,
            int offset,
            String reason,
            Integer endOffset,
            int statementIndex,
            UnsupportedStatementFamily unsupportedFamily
    ) {
        if (sql == null) {
            throw new IllegalArgumentException("sql must not be null");
        }
        if (kind == null) {
            throw new IllegalArgumentException("kind must not be null");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("reason must not be blank");
        }
        this.kind = kind;
        this.offset = offset;
        this.reason = reason;
        this.endOffset = endOffset;
        this.statementIndex = statementIndex;
        this.unsupportedFamily = unsupportedFamily;
        int safeOffset = Math.min(Math.max(offset, 0), sql.length());
        int calculatedLine = 1;
        int calculatedColumn = 1;
        for (int index = 0; index < safeOffset; index++) {
            if (sql.charAt(index) == '\r') {
                calculatedLine++;
                calculatedColumn = 1;
                if (index + 1 < safeOffset && sql.charAt(index + 1) == '\n') {
                    index++;
                }
            } else if (sql.charAt(index) == '\n') {
                calculatedLine++;
                calculatedColumn = 1;
            } else {
                calculatedColumn++;
            }
        }
        this.line = calculatedLine;
        this.column = calculatedColumn;
    }

    public ParseErrorKind kind() {
        return kind;
    }

    public int offset() {
        return offset;
    }

    public String reason() {
        return reason;
    }

    public Optional<Integer> endOffset() {
        return Optional.ofNullable(endOffset);
    }

    public Optional<Integer> statementIndex() {
        return Optional.of(statementIndex);
    }

    public Optional<UnsupportedStatementFamily> unsupportedFamily() {
        return Optional.ofNullable(unsupportedFamily);
    }

    public Optional<Integer> line() {
        return Optional.of(line);
    }

    public Optional<Integer> column() {
        return Optional.of(column);
    }
}
