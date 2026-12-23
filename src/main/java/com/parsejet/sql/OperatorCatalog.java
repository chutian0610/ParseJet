package com.parsejet.sql;

import com.parsejet.sql.SqlLexer.Token;
import com.parsejet.sql.SqlLexer.TokenType;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

enum OperatorDescriptor {
    EQUAL(TokenType.EQUAL, ExpressionPrecedence.PREDICATE, null, "="),
    NOT_EQUAL(TokenType.NOT_EQUAL, ExpressionPrecedence.PREDICATE, null, "<>", "!="),
    LESS(TokenType.LESS, ExpressionPrecedence.PREDICATE, null, "<"),
    LESS_EQUAL(TokenType.LESS_EQUAL, ExpressionPrecedence.PREDICATE, null, "<="),
    GREATER(TokenType.GREATER, ExpressionPrecedence.PREDICATE, null, ">"),
    GREATER_EQUAL(TokenType.GREATER_EQUAL, ExpressionPrecedence.PREDICATE, null, ">="),
    CONCAT(TokenType.CONCAT, ExpressionPrecedence.PIPES, null, "||"),
    ADD(TokenType.PLUS, ExpressionPrecedence.ADDITIVE, null, "+"),
    SUBTRACT(TokenType.MINUS, ExpressionPrecedence.ADDITIVE, null, "-"),
    MULTIPLY(TokenType.STAR, ExpressionPrecedence.MULTIPLICATIVE, null, "*"),
    DIVIDE(TokenType.SLASH, ExpressionPrecedence.MULTIPLICATIVE, null, "/"),
    MODULO(TokenType.PERCENT, ExpressionPrecedence.MULTIPLICATIVE, null, "%"),
    BITWISE_AND(TokenType.AMPERSAND, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "&"),
    BITWISE_OR(TokenType.PIPE, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "|"),
    BITWISE_XOR(TokenType.HASH, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "#"),
    SHIFT_LEFT(TokenType.SHIFT_LEFT, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "<<"),
    SHIFT_RIGHT(TokenType.SHIFT_RIGHT, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, ">>"),
    JSON_ARROW(TokenType.JSON_ARROW, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "->"),
    JSON_ARROW_TEXT(TokenType.JSON_ARROW_TEXT, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "->>"),
    HASH_ARROW(TokenType.HASH_ARROW, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "#>"),
    HASH_ARROW_TEXT(TokenType.HASH_ARROW_TEXT, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "#>>"),
    REGEX_MATCH(TokenType.TILDE, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "~"),
    REGEX_MATCH_CI(TokenType.TILDE_MATCH_CI, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "~*"),
    REGEX_NOT_MATCH(TokenType.TILDE_NOT_MATCH, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "!~"),
    REGEX_NOT_MATCH_CI(TokenType.TILDE_NOT_MATCH_CI, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "!~*"),
    CONTAINS(TokenType.AT_ARROW_RIGHT, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "@>"),
    CONTAINED_BY(TokenType.AT_LESS_THAN, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "<@"),
    OVERLAPS(TokenType.DOUBLE_AMPERSAND, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "&&"),
    ADJACENT(TokenType.ADJACENT, ExpressionPrecedence.PG_GENERIC,
            Dialect.POSTGRESQL_18, "-|-");

    private static final Map<TokenType, OperatorDescriptor> BY_TOKEN_TYPE =
            byTokenType();

    private final TokenType tokenType;
    private final ExpressionPrecedence precedence;
    private final Dialect dialect;
    private final String[] operators;

    OperatorDescriptor(
            TokenType tokenType,
            ExpressionPrecedence precedence,
            Dialect dialect,
            String... operators) {
        this.tokenType = tokenType;
        this.precedence = precedence;
        this.dialect = dialect;
        this.operators = operators;
    }

    static OperatorDescriptor forToken(Token token) {
        OperatorDescriptor descriptor = BY_TOKEN_TYPE.get(token.type());
        return descriptor != null && descriptor.matches(token.text()) ? descriptor : null;
    }

    static ExpressionPrecedence precedenceForBinaryOperator(String operator) {
        String normalized = operator.toUpperCase(Locale.ROOT);
        if (normalized.equals("AND")) {
            return ExpressionPrecedence.AND;
        }
        if (normalized.equals("OR")) {
            return ExpressionPrecedence.OR;
        }
        for (OperatorDescriptor descriptor : values()) {
            if (descriptor.matches(normalized)) {
                return descriptor.precedence;
            }
        }
        return ExpressionPrecedence.UNKNOWN;
    }

    TokenType tokenType() {
        return tokenType;
    }

    boolean supports(Dialect candidate) {
        return dialect == null || dialect == candidate;
    }

    ExpressionPrecedence precedence() {
        return precedence;
    }

    String[] operators() {
        return operators.clone();
    }

    private boolean matches(String operator) {
        for (String candidate : operators) {
            if (candidate.equals(operator)) {
                return true;
            }
        }
        return false;
    }

    private static Map<TokenType, OperatorDescriptor> byTokenType() {
        Map<TokenType, OperatorDescriptor> descriptors = new EnumMap<>(TokenType.class);
        for (OperatorDescriptor descriptor : values()) {
            descriptors.put(descriptor.tokenType, descriptor);
        }
        return Map.copyOf(descriptors);
    }
}
