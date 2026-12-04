package com.parsejet.sql.ast;

import java.util.Optional;

public final class OrderItem {
    private Expression expression;
    private final String direction;
    private final String nullOrder;

    public OrderItem(Expression expression, String direction, String nullOrder) {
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
}
