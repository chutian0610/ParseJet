package com.parsejet.sql.ast;

import java.util.Optional;

public final class OrderItem {
    private Expression expression;
    private final String direction;
    private final String nullOrder;

    public static OrderItem of(Expression expression, String direction, String nullOrder) {
        require(expression, "expression");
        return new OrderItem(expression, direction, nullOrder);
    }

    OrderItem(Expression expression, String direction, String nullOrder) {
        this.expression = expression;
        this.direction = direction;
        this.nullOrder = nullOrder;
    }

    public Expression expression() {
        return expression;
    }

    public Optional<String> direction() {
        return Optional.ofNullable(direction);
    }

    public Optional<String> nullOrder() {
        return Optional.ofNullable(nullOrder);
    }

    public void expression(Expression expression) {
        require(expression, "expression");
        this.expression = expression;
    }

    public String generate() {
        String sql = expression.generate();
        if (direction != null) {
            sql += " " + direction;
        }
        if (nullOrder != null) {
            sql += " NULLS " + nullOrder;
        }
        return sql;
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
