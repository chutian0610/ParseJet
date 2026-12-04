package com.parsejet.sql;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SelectStatement;
import java.util.ArrayList;
import java.util.List;

public final class SqlParser {
    private final Dialect dialect;

    private SqlParser(Dialect dialect) {
        this.dialect = dialect;
    }

    public static SqlParser postgreSql18() {
        return new SqlParser(Dialect.POSTGRESQL_18);
    }

    public static SqlParser mySql84() {
        return new SqlParser(Dialect.MYSQL_8_4);
    }

    public ParseResult parseSingle(String sql) {
        Lexer lexer = new Lexer(sql);
        Token first = lexer.next();
        if (first.type() == TokenType.END) {
            return error(sql, 0, "expected statement");
        }
        if (first.type() != TokenType.SELECT) {
            return error(sql, first.offset(), "unsupported statement type");
        }

        SelectStatement statement = new SelectStatement();
        ParseError selectError = parseSelectList(lexer, statement);
        if (selectError != null) {
            return selectError;
        }
        ParseError fromError = parseFromClause(lexer, statement);
        if (fromError != null) {
            return fromError;
        }
        ParseError whereError = parseWhereClause(lexer, statement);
        if (whereError != null) {
            return whereError;
        }

        Token terminator = lexer.next();
        if (terminator.type() == TokenType.SEMICOLON) {
            Token extra = lexer.next();
            if (extra.type() != TokenType.END) {
                return error(sql, extra.offset(),
                        "single statement parser rejects additional statements");
            }
        } else if (terminator.type() != TokenType.END) {
            return error(sql, terminator.offset(), "unexpected token");
        }
        return new Ast(dialect, statement);
    }

    public ParseResult parse(String sql) {
        return parseSingle(sql);
    }

    private ParseError error(String sql, int offset, String reason) {
        return new ParseError(sql, offset, reason);
    }

    private ParseError error(Lexer lexer, int offset, String reason) {
        return new ParseError(lexer.input(), offset, reason);
    }

    private ParseError parseSelectList(Lexer lexer, SelectStatement statement) {
        do {
            ParseError error = parseSelectItem(lexer, statement);
            if (error != null) {
                return error;
            }
        } while (consume(TokenType.COMMA, lexer));
        return null;
    }

    private ParseError parseSelectItem(Lexer lexer, SelectStatement statement) {
        if (consume(TokenType.STAR, lexer)) {
            statement.items().add(SelectItem.identifier("*"));
            return null;
        }

        Token first = lexer.next();
        if (first.type() == TokenType.QUOTED_IDENTIFIER) {
            if (consume(TokenType.DOT, lexer)) {
                Token second = lexer.next();
                if (second.type() != TokenType.IDENTIFIER
                        && second.type() != TokenType.QUOTED_IDENTIFIER) {
                    return error(lexer, second.offset(), "expected identifier");
                }
                statement.items().add(SelectItem.identifier(first.text(), second.text()));
                return null;
            }
            statement.items().add(SelectItem.identifier(first.text()));
            return null;
        }
        if (first.type() == TokenType.NUMBER) {
            statement.items().add(SelectItem.literal(first.text()));
            return null;
        }
        if (first.type() != TokenType.IDENTIFIER) {
            return error(lexer, first.offset(), "expected identifier");
        }
        if (consume(TokenType.DOT, lexer)) {
            Token second = lexer.next();
            if (second.type() != TokenType.IDENTIFIER) {
                return error(lexer, second.offset(), "expected identifier");
            }
            statement.items().add(SelectItem.identifier(first.text(), second.text()));
            return null;
        }
        statement.items().add(SelectItem.identifier(first.text()));
        return null;
    }

    private ParseError parseFromClause(Lexer lexer, SelectStatement statement) {
        if (consume(TokenType.FROM, lexer)) {
            do {
                Token token = lexer.next();
                if (token.type() != TokenType.IDENTIFIER
                        && token.type() != TokenType.QUOTED_IDENTIFIER) {
                    return error(lexer, token.offset(), "expected identifier");
                }
                statement.tables().add(token.text());
            } while (consume(TokenType.COMMA, lexer));
        }
        return null;
    }

    private ParseError parseWhereClause(Lexer lexer, SelectStatement statement) {
        if (consume(TokenType.WHERE, lexer)) {
            ExpressionParse expression = parseExpression(lexer);
            if (expression.error != null) {
                return expression.error;
            }
            statement.where(expression.expression);
        }
        return null;
    }

    private ExpressionParse parseExpression(Lexer lexer) {
        ExpressionParse left = parsePrimary(lexer);
        if (left.error != null) {
            return left;
        }
        while (lexer.peek().type() == TokenType.OPERATOR) {
            String operator = lexer.next().text();
            ExpressionParse right = parsePrimary(lexer);
            if (right.error != null) {
                return right;
            }
            left = new ExpressionParse(
                    Expression.comparison(left.expression, operator, right.expression), null);
        }
        return new ExpressionParse(left.expression, null);
    }

    private record ExpressionParse(Expression expression, ParseError error) {
    }

    private ExpressionParse parsePrimary(Lexer lexer) {
        Token token = lexer.next();
        if (token.type() == TokenType.QUOTED_IDENTIFIER) {
            if (lexer.peek().type() != TokenType.DOT) {
                return new ExpressionParse(
                        Expression.quotedIdentifier(
                                unquote(token.text()), token.text().charAt(0)), null);
            }

            lexer.next();
            Token name = lexer.next();
            if (name.type() == TokenType.QUOTED_IDENTIFIER) {
                return new ExpressionParse(
                        Expression.identifier(token.text(), unquote(name.text())), null);
            }
            if (name.type() != TokenType.IDENTIFIER) {
                return new ExpressionParse(null, error(lexer, name.offset(), "expected identifier"));
            }
            return new ExpressionParse(
                    Expression.identifier(token.text(), name.text()), null);
        }
        if (token.type() == TokenType.IDENTIFIER) {
            if (lexer.peek().type() == TokenType.DOT) {
                lexer.next();
                Token name = lexer.next();
                if (name.type() == TokenType.QUOTED_IDENTIFIER) {
                    return new ExpressionParse(
                            Expression.identifier(token.text(), unquote(name.text())), null);
                }
                if (name.type() != TokenType.IDENTIFIER) {
                    return new ExpressionParse(null, error(lexer, name.offset(), "expected identifier"));
                }
                return new ExpressionParse(
                        Expression.identifier(token.text(), name.text()), null);
            }
            return new ExpressionParse(Expression.identifier(null, token.text()), null);
        }
        if (token.type() == TokenType.NUMBER) {
            return new ExpressionParse(Expression.numericLiteral(token.text()), null);
        }
        return new ExpressionParse(null, error(lexer, token.offset(), "expected expression"));
    }

    private boolean consume(TokenType type, Lexer lexer) {
        if (lexer.peek().type() == type) {
            lexer.next();
            return true;
        }
        return false;
    }

    private String unquote(String text) {
        return text.substring(1, text.length() - 1);
    }

    private enum TokenType {
        SELECT,
        QUOTED_IDENTIFIER,
        FROM,
        WHERE,
        IDENTIFIER,
        NUMBER,
        OPERATOR,
        COMMA,
        DOT,
        STAR,
        SEMICOLON,
        END
    }

    private record Token(TokenType type, String text, int offset) {
    }

    private static final class Lexer {
        private final String sql;
        private int offset;

        private Lexer(String sql) {
            this.sql = sql;
        }

        private String input() {
            return sql;
        }

        private Token peek() {
            int savedOffset = offset;
            Token token = next();
            offset = savedOffset;
            return token;
        }

        private Token next() {
            skipWhitespace();
            if (offset >= sql.length()) {
                return new Token(TokenType.END, "", offset);
            }

            char first = sql.charAt(offset);
            int start = offset;
            if (first == ',') {
                offset++;
                return new Token(TokenType.COMMA, ",", start);
            }
            if (first == '.') {
                offset++;
                return new Token(TokenType.DOT, ".", start);
            }
            if (first == '*') {
                offset++;
                return new Token(TokenType.STAR, "*", start);
            }
            if (first == ';') {
                offset++;
                return new Token(TokenType.SEMICOLON, ";", start);
            }
            if (first == '=') {
                offset++;
                return new Token(TokenType.OPERATOR, "=", start);
            }
            if (first == '"' || first == '`') {
                offset++;
                while (offset < sql.length() && sql.charAt(offset) != first) {
                    offset++;
                }
                if (offset >= sql.length()) {
                    return new Token(TokenType.END, "", start);
                }
                offset++;
                return new Token(TokenType.QUOTED_IDENTIFIER, sql.substring(start, offset), start);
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
                String text = sql.substring(start, offset);
                return switch (text.toUpperCase(java.util.Locale.ROOT)) {
                    case "SELECT" -> new Token(TokenType.SELECT, text, start);
                    case "FROM" -> new Token(TokenType.FROM, text, start);
                    case "WHERE" -> new Token(TokenType.WHERE, text, start);
                    default -> new Token(TokenType.IDENTIFIER, text, start);
                };
            }
            offset++;
            return new Token(TokenType.IDENTIFIER, String.valueOf(first), start);
        }

        private void skipWhitespace() {
            while (offset < sql.length() && Character.isWhitespace(sql.charAt(offset))) {
                offset++;
            }
        }
    }
}
