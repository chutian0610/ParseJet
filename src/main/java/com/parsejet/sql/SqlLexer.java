package com.parsejet.sql;

final class SqlLexer {
    static final class Lexer {
        private final String sql;
        private final Dialect dialect;
        private final boolean boundary;
        private int offset;

        Lexer(String sql, Dialect dialect) {
            this(sql, dialect, false);
        }

        Lexer(String sql, Dialect dialect, boolean boundary) {
            this.sql = sql;
            this.dialect = dialect;
            this.boundary = boundary;
        }

        int offset() {
            return offset;
        }

        Token peek() {
            int savedOffset = offset;
            try {
                return next();
            } finally {
                offset = savedOffset;
            }
        }

        Token next() {
            skipIgnorable();
            if (offset >= sql.length()) {
                return new Token(TokenType.END, "", offset);
            }
            char first = sql.charAt(offset);
            int start = offset;
            if (boundary && dialect == Dialect.MYSQL_8_4 && isExecutableCommentStart(start)) {
                return executableMySqlComment(start);
            }
            if (dialect == Dialect.POSTGRESQL_18 && (first == 'E' || first == 'e')
                    && offset + 1 < sql.length() && sql.charAt(offset + 1) == '\'') {
                return postgresEscapeString(start);
            }
            if (dialect == Dialect.POSTGRESQL_18 && isUnicodeStringStart(start)) {
                if (boundary) {
                    return unicodeString(start);
                }
                throw new ParseException(start + 2,
                        "Unicode escape strings are not supported in expressions");
            }
            if (first == '$') {
                if (dialect != Dialect.POSTGRESQL_18) {
                    if (boundary) {
                        return postgresDollarQuotedString(start);
                    }
                    throw new ParseException(start, "dollar-quoted strings are only supported by PostgreSQL");
                }
                return postgresDollarQuotedString(start);
            }
            switch (first) {
                case ',' -> {
                    offset++;
                    return new Token(TokenType.COMMA, ",", start);
                }
                case '.' -> {
                    offset++;
                    return new Token(TokenType.DOT, ".", start);
                }
                case '*' -> {
                    offset++;
                    return new Token(TokenType.STAR, "*", start);
                }
                case '(' -> {
                    offset++;
                    return new Token(TokenType.LEFT_PAREN, "(", start);
                }
                case ')' -> {
                    offset++;
                    return new Token(TokenType.RIGHT_PAREN, ")", start);
                }
                case '+' -> {
                    offset++;
                    return new Token(TokenType.PLUS, "+", start);
                }
                case '-' -> {
                    if (sql.startsWith("-|-", start)) {
                        offset += 3;
                        return new Token(TokenType.ADJACENT, "-|-", start);
                    }
                    if (sql.startsWith("->>", start)) {
                        offset += 3;
                        return new Token(TokenType.JSON_ARROW_TEXT, "->>", start);
                    }
                    if (sql.startsWith("->", start)) {
                        offset += 2;
                        return new Token(TokenType.JSON_ARROW, "->", start);
                    }
                    offset++;
                    return new Token(TokenType.MINUS, "-", start);
                }
                case '/' -> {
                    offset++;
                    return new Token(TokenType.SLASH, "/", start);
                }
                case '%' -> {
                    offset++;
                    return new Token(TokenType.PERCENT, "%", start);
                }
                case '&' -> {
                    if (sql.startsWith("&&", start)) {
                        offset += 2;
                        return new Token(TokenType.DOUBLE_AMPERSAND, "&&", start);
                    }
                    offset++;
                    return new Token(TokenType.AMPERSAND, "&", start);
                }
                case '|' -> {
                    if (sql.startsWith("||", start)) {
                        offset += 2;
                        return new Token(TokenType.CONCAT, "||", start);
                    }
                    offset++;
                    return new Token(TokenType.PIPE, "|", start);
                }
                case '#' -> {
                    if (sql.startsWith("#>>", start)) {
                        offset += 3;
                        return new Token(TokenType.HASH_ARROW_TEXT, "#>>", start);
                    }
                    if (sql.startsWith("#>", start)) {
                        offset += 2;
                        return new Token(TokenType.HASH_ARROW, "#>", start);
                    }
                    offset++;
                    return new Token(TokenType.HASH, "#", start);
                }
                case '~' -> {
                    if (sql.startsWith("~*", start)) {
                        offset += 2;
                        return new Token(TokenType.TILDE_MATCH_CI, "~*", start);
                    }
                    offset++;
                    return new Token(TokenType.TILDE, "~", start);
                }
                case '@' -> {
                    if (sql.startsWith("@>", start)) {
                        offset += 2;
                        return new Token(TokenType.AT_ARROW_RIGHT, "@>", start);
                    }
                    throw new ParseException(start, "unexpected character: @");
                }
                case ';' -> {
                    offset++;
                    return new Token(TokenType.SEMICOLON, ";", start);
                }
                case '"' -> {
                    return dialect == Dialect.POSTGRESQL_18
                            ? quoted(start, '"', TokenType.DOUBLE_QUOTED_IDENTIFIER, false)
                            : quoted(start, '"', TokenType.DOUBLE_QUOTED_TEXT, true);
                }
                case '`' -> {
                    return quoted(start, '`', TokenType.BACKTICK_QUOTED_IDENTIFIER, false);
                }
                case '\'' -> {
                    if (dialect == Dialect.MYSQL_8_4) {
                        return quoted(start, '\'', TokenType.SINGLE_QUOTED_TEXT, true);
                    }
                    return quoted(start, '\'', TokenType.SINGLE_QUOTED_TEXT, false);
                }
                default -> {
                }
            }
            if (Character.isDigit(first)) {
                offset++;
                while (offset < sql.length() && Character.isLetterOrDigit(sql.charAt(offset))) {
                    offset++;
                }
                return new Token(TokenType.NUMBER, sql.substring(start, offset), start);
            }
            if (Character.isJavaIdentifierStart(first)) {
                offset++;
                while (offset < sql.length()
                        && (Character.isJavaIdentifierPart(sql.charAt(offset)) || sql.charAt(offset) == '_')) {
                    offset++;
                }
                return new Token(TokenType.IDENTIFIER, sql.substring(start, offset), start);
            }
            String remainder = sql.substring(start);
            if (remainder.startsWith("<@")) {
                offset += 2;
                return new Token(TokenType.AT_LESS_THAN, "<@", start);
            }
            if (remainder.startsWith("<<")) {
                offset += 2;
                return new Token(TokenType.SHIFT_LEFT, "<<", start);
            }
            if (remainder.startsWith(">>")) {
                offset += 2;
                return new Token(TokenType.SHIFT_RIGHT, ">>", start);
            }
            if (remainder.startsWith("<>")) {
                offset += 2;
                return new Token(TokenType.NOT_EQUAL, "<>", start);
            }
            if (remainder.startsWith("!=")) {
                offset += 2;
                return new Token(TokenType.NOT_EQUAL, "!=", start);
            }
            if (remainder.startsWith("!~*")) {
                offset += 3;
                return new Token(TokenType.TILDE_NOT_MATCH_CI, "!~*", start);
            }
            if (remainder.startsWith("!~")) {
                offset += 2;
                return new Token(TokenType.TILDE_NOT_MATCH, "!~", start);
            }
            if (remainder.startsWith("<=")) {
                offset += 2;
                return new Token(TokenType.LESS_EQUAL, "<=", start);
            }
            if (remainder.startsWith(">=")) {
                offset += 2;
                return new Token(TokenType.GREATER_EQUAL, ">=", start);
            }
            if (remainder.startsWith("||")) {
                offset += 2;
                return new Token(TokenType.CONCAT, "||", start);
            }
            if (first == '<') {
                offset++;
                return new Token(TokenType.LESS, "<", start);
            }
            if (first == '>') {
                offset++;
                return new Token(TokenType.GREATER, ">", start);
            }
            if (first == '=') {
                offset++;
                return new Token(TokenType.EQUAL, "=", start);
            }
            offset++;
            return new Token(TokenType.IDENTIFIER, String.valueOf(first), start);
        }

        private void skipIgnorable() {
            while (offset < sql.length()) {
                int before = offset;
                skipWhitespace();
                skipComments();
                if (offset == before) {
                    return;
                }
            }
        }

        private void skipWhitespace() {
            while (offset < sql.length() && Character.isWhitespace(sql.charAt(offset))) {
                offset++;
            }
        }

        private void skipComments() {
            while (offset < sql.length()) {
                int start = offset;
                char first = sql.charAt(offset);
                if (dialect == Dialect.POSTGRESQL_18 && sql.startsWith("--", start)) {
                    skipToLineEnd(start + 2);
                } else if (dialect == Dialect.MYSQL_8_4 && sql.startsWith("--", start)
                        && isLineCommentCharacter(start + 2)) {
                    skipToLineEnd(start + 2);
                } else if (dialect == Dialect.MYSQL_8_4 && first == '#') {
                    skipToLineEnd(start + 1);
                } else if (first == '/' && offset + 1 < sql.length() && sql.charAt(offset + 1) == '*') {
                    if (boundary && dialect == Dialect.MYSQL_8_4 && isExecutableCommentStart(start)) {
                        return;
                    }
                    if (dialect == Dialect.POSTGRESQL_18) {
                        skipPostgreSqlBlockComment(start);
                    } else {
                        skipMySqlBlockComment(start);
                    }
                } else {
                    return;
                }
            }
        }

        private void skipToLineEnd(int position) {
            offset = position;
            while (offset < sql.length() && sql.charAt(offset) != '\n' && sql.charAt(offset) != '\r') {
                offset++;
            }
        }

        private boolean isLineCommentCharacter(int position) {
            if (position >= sql.length()) {
                return false;
            }
            char character = sql.charAt(position);
            return Character.isWhitespace(character) || Character.isISOControl(character);
        }

        private void skipPostgreSqlBlockComment(int start) {
            int depth = 0;
            while (offset < sql.length()) {
                if (sql.startsWith("/*", offset)) {
                    depth++;
                    offset += 2;
                } else if (sql.startsWith("*/", offset)) {
                    depth--;
                    offset += 2;
                    if (depth == 0) {
                        return;
                    }
                } else {
                    offset++;
                }
            }
            if (boundary) {
                return;
            }
            throw new ParseException(start, "unterminated block comment");
        }

        private void skipMySqlBlockComment(int start) {
            if (offset + 2 < sql.length()
                    && (sql.charAt(offset + 2) == '!' || sql.charAt(offset + 2) == '+')) {
                throw new ParseException(start,
                        "executable MySQL comments are not supported", ParseErrorKind.UNSUPPORTED_CONSTRUCT);
            }
            offset += 2;
            while (offset < sql.length() && !sql.startsWith("*/", offset)) {
                offset++;
            }
            if (offset >= sql.length()) {
                if (boundary) {
                    return;
                }
                throw new ParseException(start, "unterminated block comment");
            }
            offset += 2;
        }

        private boolean isExecutableCommentStart(int start) {
            return start + 2 < sql.length()
                    && sql.startsWith("/*", start)
                    && (sql.charAt(start + 2) == '!' || sql.charAt(start + 2) == '+');
        }

        private Token executableMySqlComment(int start) {
            offset = start + 2;
            while (offset < sql.length() && !sql.startsWith("*/", offset)) {
                offset++;
            }
            if (offset < sql.length()) {
                offset += 2;
            }
            return new Token(TokenType.OPAQUE_LEXICAL_FORM, sql.substring(start, offset), start);
        }

        private boolean isUnicodeStringStart(int start) {
            return start + 2 < sql.length()
                    && (sql.charAt(start) == 'U' || sql.charAt(start) == 'u')
                    && sql.charAt(start + 1) == '&'
                    && sql.charAt(start + 2) == '\'';
        }

        private Token unicodeString(int start) {
            offset = start + 3;
            while (offset < sql.length()) {
                if (sql.charAt(offset) == '\'') {
                    if (offset + 1 < sql.length() && sql.charAt(offset + 1) == '\'') {
                        offset += 2;
                        continue;
                    }
                    offset++;
                    return new Token(TokenType.SINGLE_QUOTED_TEXT, sql.substring(start, offset), start);
                }
                offset++;
            }
            return new Token(TokenType.SINGLE_QUOTED_TEXT, sql.substring(start), start);
        }

        private Token postgresEscapeString(int start) {
            if (boundary) {
                offset = start + 2;
                while (offset < sql.length()) {
                    if (sql.charAt(offset) == '\'') {
                        if (offset + 1 < sql.length() && sql.charAt(offset + 1) == '\'') {
                            offset += 2;
                            continue;
                        }
                        offset++;
                        return new Token(TokenType.ESCAPED_TEXT, sql.substring(start, offset), start);
                    }
                    if (sql.charAt(offset) == '\\' && offset + 1 < sql.length()) {
                        offset += 2;
                        continue;
                    }
                    offset++;
                }
                return new Token(TokenType.ESCAPED_TEXT, sql.substring(start), start);
            }
            offset = start + 2;
            while (offset < sql.length()) {
                char character = sql.charAt(offset);
                if (character == '\'') {
                    if (offset + 1 < sql.length() && sql.charAt(offset + 1) == '\'') {
                        offset += 2;
                        continue;
                    }
                    offset++;
                    return new Token(TokenType.ESCAPED_TEXT, sql.substring(start, offset), start);
                }
                if (character == '\\') {
                    consumePostgreSqlEscape();
                    continue;
                }
                offset++;
            }
            throw new ParseException(start, "unterminated escape string");
        }

        private void consumePostgreSqlEscape() {
            int escapeStart = offset;
            if (offset + 1 >= sql.length()) {
                throw new ParseException(escapeStart, "invalid escape sequence");
            }
            char marker = sql.charAt(offset + 1);
            offset += 2;
            switch (marker) {
                case '\'', '"', '\\', 'b', 'f', 'n', 'r', 't' -> {
                }
                case 'x', 'X' -> {
                    int digits = 0;
                    while (digits < 2 && offset < sql.length() && isHexDigit(sql.charAt(offset))) {
                        offset++;
                        digits++;
                    }
                    if (digits == 0) {
                        throw new ParseException(escapeStart, "invalid escape sequence");
                    }
                }
                case 'u' -> requireHexDigits(escapeStart, 4);
                case 'U' -> requireHexDigits(escapeStart, 8);
                default -> {
                    if (marker >= '0' && marker <= '7') {
                        int digits = 1;
                        while (digits < 3 && offset < sql.length()
                                && sql.charAt(offset) >= '0' && sql.charAt(offset) <= '7') {
                            offset++;
                            digits++;
                        }
                    } else {
                        throw new ParseException(escapeStart, "invalid escape sequence");
                    }
                }
            }
        }

        private void requireHexDigits(int escapeStart, int requiredDigits) {
            for (int index = 0; index < requiredDigits; index++) {
                if (offset >= sql.length() || !isHexDigit(sql.charAt(offset))) {
                    throw new ParseException(escapeStart, "invalid escape sequence");
                }
                offset++;
            }
        }

        private boolean isHexDigit(char character) {
            return (character >= '0' && character <= '9')
                    || (character >= 'a' && character <= 'f')
                    || (character >= 'A' && character <= 'F');
        }

        private Token postgresDollarQuotedString(int start) {
            offset = start + 1;
            String tag;
            if (offset < sql.length() && sql.charAt(offset) == '$') {
                tag = "";
            } else {
                if (offset >= sql.length() || !isPostgreSqlIdentifierStart(sql.charAt(offset))) {
                    if (boundary) {
                        offset = sql.length();
                        return new Token(TokenType.DOLLAR_QUOTED_TEXT, sql.substring(start), start);
                    }
                    throw new ParseException(start, dollarTagDiagnostic(sql, offset));
                }
                int tagStart = offset;
                offset++;
                while (offset < sql.length() && sql.charAt(offset) != '$'
                        && isPostgreSqlIdentifierPart(sql.charAt(offset))) {
                    offset++;
                }
                if (offset >= sql.length() || sql.charAt(offset) != '$') {
                    if (boundary) {
                        offset = sql.length();
                        return new Token(TokenType.DOLLAR_QUOTED_TEXT, sql.substring(start), start);
                    }
                    throw new ParseException(start, dollarTagDiagnostic(sql, offset));
                }
                tag = sql.substring(tagStart, offset);
            }
            offset++;
            String closing = "$" + tag + "$";
            int closingOffset = sql.indexOf(closing, offset);
            if (closingOffset < 0) {
                if (boundary) {
                    offset = sql.length();
                    return new Token(TokenType.DOLLAR_QUOTED_TEXT, sql.substring(start), start);
                }
                throw new ParseException(start, "unterminated dollar-quoted string");
            }
            offset = closingOffset + closing.length();
            return new Token(TokenType.DOLLAR_QUOTED_TEXT, sql.substring(start, offset), start);
        }

        private boolean isPostgreSqlIdentifierStart(char character) {
            return Character.isLetter(character) || character == '_';
        }

        private String dollarTagDiagnostic(String sql, int offset) {
            return offset >= sql.length()
                    ? "invalid dollar-quote tag at input end"
                    : "invalid dollar-quote tag at character " + sql.charAt(offset);
        }

        private boolean isPostgreSqlIdentifierPart(char character) {
            return Character.isLetterOrDigit(character) || character == '_';
        }

        private Token quoted(int start, char quote, TokenType type, boolean escapesBackslashes) {
            offset = start + 1;
            while (offset < sql.length()) {
                char character = sql.charAt(offset);
                if (character == '\\' && escapesBackslashes && offset + 1 < sql.length()) {
                    offset += 2;
                    continue;
                }
                if (character == quote) {
                    if (offset + 1 < sql.length() && sql.charAt(offset + 1) == quote) {
                        offset += 2;
                        continue;
                    }
                    offset++;
                    return new Token(type, sql.substring(start, offset), start);
                }
                offset++;
            }
            if (boundary) {
                return new Token(type, sql.substring(start), start);
            }
            throw new ParseException(start, "unterminated quoted token");
        }
    }

    enum TokenType {
        END,
        SEMICOLON,
        COMMA,
        DOT,
        STAR,
        LEFT_PAREN,
        RIGHT_PAREN,
        PLUS,
        MINUS,
        SLASH,
        PERCENT,
        CONCAT,
        AMPERSAND,
        PIPE,
        HASH,
        TILDE,
        SHIFT_LEFT,
        SHIFT_RIGHT,
        JSON_ARROW,
        JSON_ARROW_TEXT,
        HASH_ARROW,
        HASH_ARROW_TEXT,
        TILDE_MATCH,
        TILDE_MATCH_CI,
        TILDE_NOT_MATCH,
        TILDE_NOT_MATCH_CI,
        AT_ARROW_RIGHT,
        AT_LESS_THAN,
        DOUBLE_AMPERSAND,
        ADJACENT,
        EQUAL,
        NOT_EQUAL,
        LESS,
        LESS_EQUAL,
        GREATER,
        GREATER_EQUAL,
        NUMBER,
        IDENTIFIER,
        DOUBLE_QUOTED_IDENTIFIER,
        BACKTICK_QUOTED_IDENTIFIER,
        SINGLE_QUOTED_TEXT,
        DOUBLE_QUOTED_TEXT,
        ESCAPED_TEXT,
        DOLLAR_QUOTED_TEXT,
        OPAQUE_LEXICAL_FORM
    }

    record Token(TokenType type, String text, int offset) {
        boolean isKeyword(String keyword) {
            return type == TokenType.IDENTIFIER && text.equalsIgnoreCase(keyword);
        }
    }

    static final class ParseException extends RuntimeException {
        final ParseErrorKind kind;
        final int offset;
        final String reason;

        ParseException(int offset, String reason) {
            this(offset, reason, ParseErrorKind.SYNTAX);
        }

        ParseException(int offset, String reason, ParseErrorKind kind) {
            super(reason);
            this.kind = kind;
            this.offset = offset;
            this.reason = reason;
        }
    }
}
