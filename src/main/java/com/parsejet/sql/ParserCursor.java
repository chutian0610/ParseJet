package com.parsejet.sql;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.SqlLexer.Lexer;
import com.parsejet.sql.SqlLexer.ParseException;
import com.parsejet.sql.SqlLexer.Token;
import com.parsejet.sql.SqlLexer.TokenType;

final class ParserCursor {
    private final Lexer lexer;
    private final Dialect dialect;
    private final int maxNestingDepth;
    private Token current;
    private int depth;

    ParserCursor(Lexer lexer, Dialect dialect, int maxNestingDepth) {
        this.lexer = lexer;
        this.dialect = dialect;
        this.maxNestingDepth = maxNestingDepth;
        this.current = lexer.next();
    }

    Dialect dialect() {
        return dialect;
    }

    Token current() {
        return current;
    }

    Token peek() {
        return lexer.peek();
    }

    int lexerOffset() {
        return lexer.offset();
    }

    Token next() {
        Token token = current;
        current = lexer.next();
        return token;
    }

    boolean consume(TokenType type) {
        if (current.type() == type) {
            next();
            return true;
        }
        return false;
    }

    boolean consumeKeyword(String keyword) {
        if (current.isKeyword(keyword)) {
            next();
            return true;
        }
        return false;
    }

    void expect(TokenType type, String reason) {
        if (current.type() != type) {
            throw new ParseException(current.offset(), reason);
        }
        next();
    }

    void expectKeyword(String keyword) {
        if (!current.isKeyword(keyword)) {
            throw new ParseException(current.offset(), "expected " + keyword);
        }
        next();
    }

    Token expectIdentifier() {
        if (current.type() != TokenType.IDENTIFIER
                && current.type() != TokenType.DOUBLE_QUOTED_IDENTIFIER
                && current.type() != TokenType.BACKTICK_QUOTED_IDENTIFIER) {
            throw new ParseException(current.offset(), "expected identifier");
        }
        return next();
    }

    void enter() {
        depth++;
        if (depth > maxNestingDepth) {
            throw new ParseException(current.offset(), "maximum nesting depth exceeded",
                    ParseErrorKind.RESOURCE_LIMIT);
        }
    }

    void exit() {
        depth--;
    }

    String identifierText(Expression expression) {
        if (!(expression instanceof Expression.Identifier identifier)) {
            throw new ParseException(current.offset(), "expected identifier");
        }
        String name = identifier.quote()
                .map(quote -> quote + identifier.name() + quote)
                .orElse(identifier.name());
        return identifier.qualifier()
                .map(qualifier -> qualifier + "." + name)
                .orElse(name);
    }

    String unescapeString(String token) {
        String value = token.substring(1, token.length() - 1);
        return value.replace("\\'", "'").replace("\\\"", "\"").replace("\\\\", "\\");
    }
}
