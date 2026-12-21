package com.parsejet.sql;

import com.parsejet.sql.SqlLexer.Lexer;
import com.parsejet.sql.SqlLexer.ParseException;
import com.parsejet.sql.SqlLexer.Token;
import com.parsejet.sql.SqlLexer.TokenType;
import java.util.ArrayList;
import java.util.List;

final class SqlStatementScanner {
    private final Dialect dialect;

    SqlStatementScanner(Dialect dialect) {
        this.dialect = dialect;
    }

    StatementScanResult scanAll(String sql) {
        List<StatementPlan> plans = new ArrayList<>();
        int offset = 0;
        int statementIndex = 0;
        while (offset <= sql.length()) {
            Scanned scanned = scanOne(sql, offset, statementIndex);
            if (scanned.error != null) {
                return new StatementScanResult.Failure(scanned.error);
            }
            if (scanned.plan == null) {
                break;
            }
            plans.add(scanned.plan);
            if (scanned.plan.terminatorOffset() < 0) {
                break;
            }
            offset = scanned.plan.terminatorOffset() + 1;
            statementIndex++;
        }
        return new StatementScanResult.Success(List.copyOf(plans));
    }

    private Scanned scanOne(String sql, int offset, int statementIndex) {
        List<Token> tokens = new ArrayList<>();
        int semicolonLocalOffset = -1;
        try {
            Lexer lexer = new Lexer(sql.substring(offset), dialect, true);
            while (true) {
                Token token = lexer.next();
                if (token.type() == TokenType.END) {
                    break;
                }
                if (token.type() == TokenType.SEMICOLON) {
                    semicolonLocalOffset = token.offset();
                    break;
                }
                tokens.add(token);
            }
        } catch (ParseException exception) {
            return new Scanned(null, new ParseError(sql, exception.kind,
                    offset + exception.offset, exception.reason, null, statementIndex, null));
        }

        if (tokens.isEmpty()) {
            return emptyStatementResult(sql, offset, semicolonLocalOffset, statementIndex);
        }

        Token first = tokens.get(0);
        Token last = tokens.get(tokens.size() - 1);
        int startOffset = offset + first.offset();
        int endOffset = offset + last.offset() + last.text().length();
        int terminatorOffset = semicolonLocalOffset >= 0 ? offset + semicolonLocalOffset : -1;
        String statementText = sql.substring(startOffset, endOffset);
        UnsupportedStatement unsupported = classifyTokens(tokens, offset);

        return new Scanned(new StatementPlan(
                startOffset, endOffset, terminatorOffset, statementText,
                unsupported != null ? unsupported.family() : null,
                unsupported != null ? unsupported.offset() : -1), null);
    }

    private Scanned emptyStatementResult(String sql, int offset,
            int semicolonLocalOffset, int statementIndex) {
        if (statementIndex > 0 && semicolonLocalOffset < 0) {
            return new Scanned(null, null);
        }
        return new Scanned(null, new ParseError(sql, ParseErrorKind.SYNTAX,
                emptyStatementOffset(sql, offset), "empty statement", null, statementIndex, null));
    }

    private UnsupportedStatement classifyTokens(List<Token> tokens, int startOffset) {
        Token first = tokens.get(0);
        if (first.type() != TokenType.IDENTIFIER) {
            return null;
        }
        UnsupportedStatementFamily family = unsupportedFamily(first.text());
        if (family != null) {
            return new UnsupportedStatement(family, startOffset + first.offset());
        }
        if (isAsciiKeyword(first.text(), "WITH")) {
            return classifyWithTokens(tokens, startOffset);
        }
        return null;
    }

    private UnsupportedStatement classifyWithTokens(List<Token> tokens, int startOffset) {
        int index = 1;
        Token token = at(tokens, index);
        if (token != null && isAsciiKeyword(token.text(), "RECURSIVE")) {
            index++;
            token = at(tokens, index);
        }
        do {
            if (token == null || token.type() != TokenType.IDENTIFIER) {
                return null;
            }
            index++;
            token = at(tokens, index);
            if (token != null && token.type() == TokenType.LEFT_PAREN) {
                index = skipParenthesisTokens(tokens, index);
                token = at(tokens, index);
            }
            if (token == null || !isAsciiKeyword(token.text(), "AS")) {
                return null;
            }
            index++;
            token = at(tokens, index);
            if (token == null || token.type() != TokenType.LEFT_PAREN) {
                return null;
            }
            index = skipParenthesisTokens(tokens, index);
            token = at(tokens, index);
        } while (token != null && token.type() == TokenType.COMMA);

        if (token != null && token.type() == TokenType.IDENTIFIER
                && (isAsciiKeyword(token.text(), "INSERT")
                || isAsciiKeyword(token.text(), "UPDATE")
                || isAsciiKeyword(token.text(), "DELETE"))) {
            return new UnsupportedStatement(
                    UnsupportedStatementFamily.OTHER_UNSUPPORTED,
                    startOffset + token.offset());
        }
        return null;
    }

    private static Token at(List<Token> tokens, int index) {
        return index < tokens.size() ? tokens.get(index) : null;
    }

    private static int skipParenthesisTokens(List<Token> tokens, int openParenIndex) {
        int depth = 1;
        for (int index = openParenIndex + 1; index < tokens.size(); index++) {
            Token token = tokens.get(index);
            if (token.type() == TokenType.LEFT_PAREN) {
                depth++;
            } else if (token.type() == TokenType.RIGHT_PAREN && --depth == 0) {
                return index + 1;
            }
        }
        return tokens.size();
    }

    private static int emptyStatementOffset(String sql, int scanStart) {
        for (int offset = scanStart; offset < sql.length(); offset++) {
            if (!Character.isWhitespace(sql.charAt(offset))) {
                return offset;
            }
        }
        return scanStart;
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

    record StatementPlan(
            int startOffset,
            int endOffset,
            int terminatorOffset,
            String statementText,
            UnsupportedStatementFamily unsupportedFamily,
            int unsupportedOffset) {
    }

    sealed interface StatementScanResult {
        record Success(List<StatementPlan> plans) implements StatementScanResult {
        }

        record Failure(ParseError error) implements StatementScanResult {
        }
    }

    private record Scanned(StatementPlan plan, ParseError error) {
    }
}
