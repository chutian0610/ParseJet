package com.parsejet.sql;

import com.parsejet.sql.SqlLexer.Lexer;
import com.parsejet.sql.SqlLexer.Token;
import com.parsejet.sql.SqlLexer.TokenType;

final class SqlStatementScanner {
    private final Dialect dialect;

    SqlStatementScanner(Dialect dialect) {
        this.dialect = dialect;
    }

    UnsupportedStatement classifyUnsupportedStatement(String sql, StatementBounds bounds) {
        if (bounds.startOffset() < 0) {
            return null;
        }
        Lexer lexer = new Lexer(sql.substring(bounds.startOffset()), dialect, true);
        Token first = lexer.next();
        if (first.type() != TokenType.IDENTIFIER) {
            return null;
        }
        UnsupportedStatementFamily family = unsupportedFamily(first.text());
        if (family != null) {
            return new UnsupportedStatement(family, bounds.startOffset() + first.offset());
        }
        if (isAsciiKeyword(first.text(), "WITH")) {
            return classifyUnsupportedWithStatement(sql, bounds.startOffset());
        }
        return null;
    }

    int emptyStatementOffset(String sql, int scanStart) {
        for (int offset = scanStart; offset < sql.length(); offset++) {
            if (!Character.isWhitespace(sql.charAt(offset))) {
                return offset;
            }
        }
        return scanStart;
    }

    StatementBounds scanStatementBounds(String sql, int scanStart) {
        Lexer lexer = new Lexer(sql.substring(scanStart), dialect, true);
        int startOffset = -1;
        int endOffset = -1;
        int terminatorOffset = -1;
        while (true) {
            Token token = lexer.next();
            if (token.type() == TokenType.END) {
                break;
            }
            if (token.type() == TokenType.SEMICOLON) {
                terminatorOffset = scanStart + token.offset();
                break;
            }
            if (startOffset < 0) {
                startOffset = scanStart + token.offset();
            }
            endOffset = scanStart + token.offset() + token.text().length();
        }
        return new StatementBounds(startOffset, endOffset, terminatorOffset);
    }

    private UnsupportedStatement classifyUnsupportedWithStatement(String sql, int statementStart) {
        Lexer lexer = new Lexer(sql.substring(statementStart), dialect, true);
        Token token = lexer.next();
        token = lexer.next();
        if (isAsciiKeyword(token.text(), "RECURSIVE")) {
            token = lexer.next();
        }
        do {
            if (token.type() != TokenType.IDENTIFIER) {
                return null;
            }
            token = lexer.next();
            if (token.type() == TokenType.LEFT_PAREN) {
                token = skipParentheses(lexer);
            }
            if (!isAsciiKeyword(token.text(), "AS")) {
                return null;
            }
            token = lexer.next();
            if (token.type() != TokenType.LEFT_PAREN) {
                return null;
            }
            token = skipParentheses(lexer);
        } while (token.type() == TokenType.COMMA);

        if (token.type() == TokenType.IDENTIFIER
                && (isAsciiKeyword(token.text(), "INSERT")
                || isAsciiKeyword(token.text(), "UPDATE")
                || isAsciiKeyword(token.text(), "DELETE"))) {
            return new UnsupportedStatement(
                    UnsupportedStatementFamily.OTHER_UNSUPPORTED,
                    statementStart + token.offset());
        }
        return null;
    }

    private Token skipParentheses(Lexer lexer) {
        int depth = 1;
        while (true) {
            Token token = lexer.next();
            if (token.type() == TokenType.END) {
                return token;
            }
            if (token.type() == TokenType.LEFT_PAREN) {
                depth++;
                continue;
            }
            if (token.type() == TokenType.RIGHT_PAREN && --depth == 0) {
                return lexer.next();
            }
        }
    }

    private UnsupportedStatementFamily unsupportedFamily(String text) {
        if (isAnyAsciiKeyword(text, "CREATE", "ALTER", "DROP", "TRUNCATE", "RENAME", "COMMENT")) {
            return UnsupportedStatementFamily.DDL;
        }
        if (isAnyAsciiKeyword(text,
                "BEGIN", "START", "COMMIT", "ROLLBACK", "SAVEPOINT", "RELEASE")) {
            return UnsupportedStatementFamily.TRANSACTION_CONTROL;
        }
        if (isAnyAsciiKeyword(text, "SET", "RESET", "USE", "SHOW")) {
            return UnsupportedStatementFamily.SESSION_CONTROL;
        }
        if (isAnyAsciiKeyword(text, "GRANT", "REVOKE")) {
            return UnsupportedStatementFamily.PRIVILEGE_CONTROL;
        }
        if (isAnyAsciiKeyword(text,
                "EXPLAIN", "ANALYZE", "VACUUM", "CHECKPOINT", "CALL", "COPY", "LOCK",
                "KILL", "LISTEN", "NOTIFY", "DESCRIBE", "DESC")) {
            return UnsupportedStatementFamily.UTILITY;
        }
        return null;
    }

    private static boolean isAnyAsciiKeyword(String text, String... keywords) {
        for (String keyword : keywords) {
            if (isAsciiKeyword(text, keyword)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAsciiKeyword(String text, String keyword) {
        if (text.length() != keyword.length()) {
            return false;
        }
        for (int index = 0; index < text.length(); index++) {
            char actual = text.charAt(index);
            char expected = keyword.charAt(index);
            if (actual != expected
                    && (actual | 0x20) != (expected | 0x20)) {
                return false;
            }
        }
        return true;
    }

    record StatementBounds(int startOffset, int endOffset, int terminatorOffset) {
    }

    record UnsupportedStatement(UnsupportedStatementFamily family, int offset) {
    }
}
