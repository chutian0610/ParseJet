package com.parsejet.sql;

import com.parsejet.sql.ast.Expression;
import java.util.Locale;

/**
 * Shared precedence contract for parsing and rendering supported expressions.
 */
public enum ExpressionPrecedence {
    UNKNOWN(0),
    OR(1),
    AND(2),
    NOT(3),
    PREDICATE(4),
    PG_GENERIC(5),
    PIPES(6),
    ADDITIVE(7),
    MULTIPLICATIVE(8),
    SIGN(9),
    PRIMARY(10);

    private final int renderRank;

    ExpressionPrecedence(int renderRank) {
        this.renderRank = renderRank;
    }

    public static ExpressionPrecedence forBinaryOperator(String operator) {
        return switch (operator.toUpperCase(Locale.ROOT)) {
            case "OR" -> OR;
            case "AND" -> AND;
            case "=", "<>", "!=", "<", "<=", ">", ">=" -> PREDICATE;
            case "||" -> PIPES;
            case "&", "|", "#", "<<", ">>", "->", "->>", "#>", "#>>" -> PG_GENERIC;
            case "~", "~*", "!~", "!~*", "@>", "<@", "&&", "-|-" -> PG_GENERIC;
            case "+", "-" -> ADDITIVE;
            case "*", "/", "%" -> MULTIPLICATIVE;
            default -> UNKNOWN;
        };
    }

    public static ExpressionPrecedence forUnaryOperator(String operator) {
        return switch (operator.toUpperCase(Locale.ROOT)) {
            case "NOT" -> NOT;
            case "+", "-" -> SIGN;
            default -> UNKNOWN;
        };
    }

    public int leftBinding(Dialect dialect) {
        return switch (this) {
            case OR -> 1;
            case AND -> 2;
            case NOT -> 3;
            case PREDICATE -> 4;
            case PG_GENERIC -> 6;
            case PIPES -> dialect == Dialect.MYSQL_8_4 ? 1 : 6;
            case ADDITIVE -> 7;
            case MULTIPLICATIVE -> 9;
            case SIGN -> 10;
            case UNKNOWN, PRIMARY -> throw new IllegalStateException(
                    "binding power is not defined for " + this);
        };
    }

    public int leftBinding(Dialect dialect, Expression.PredicateShape predicateShape) {
        if (this != PREDICATE) {
            return leftBinding(dialect);
        }
        if (dialect == Dialect.POSTGRESQL_18) {
            return predicateShape == Expression.PredicateShape.COMPARISON
                    || predicateShape == Expression.PredicateShape.IS_NULL ? 4 : 5;
        }
        return predicateShape == Expression.PredicateShape.BETWEEN ? 3 : 4;
    }

    public int rightBinding(Dialect dialect) {
        return leftBinding(dialect) + 1;
    }

    public int rightBinding(Dialect dialect, Expression.PredicateShape predicateShape) {
        return leftBinding(dialect, predicateShape) + 1;
    }

    public int prefixOperandBinding() {
        return switch (this) {
            case NOT -> 3;
            case SIGN -> 10;
            case PG_GENERIC -> throw new IllegalStateException(
                    "prefix operands are not defined for " + this);
            case UNKNOWN, OR, AND, PREDICATE, PIPES, ADDITIVE, MULTIPLICATIVE, PRIMARY ->
                    throw new IllegalStateException("prefix operands are not defined for " + this);
        };
    }

    public boolean groupsForRender(ExpressionPrecedence parent, boolean groupEqual) {
        if (this == PRIMARY || parent == UNKNOWN) {
            return parent == UNKNOWN;
        }
        boolean mixedPipes = this != parent && (this == PIPES || parent == PIPES);
        return mixedPipes
                || renderRank < parent.renderRank
                || (renderRank == parent.renderRank && (groupEqual || parent == PREDICATE));
    }
}
