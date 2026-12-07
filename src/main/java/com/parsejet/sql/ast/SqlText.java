package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class SqlText {
    private SqlText() {
    }

    static String joinOrders(List<OrderItem> items) {
        return String.join(", ", items.stream().map(OrderItem::generate).toList());
    }

    static String joinMap(Map<String, WindowSpecification> windows) {
        return String.join(", ", windows.entrySet().stream()
                .map(entry -> entry.getKey() + " AS (" + renderWindow(entry.getValue()) + ")")
                .toList());
    }

    static String joinMap(List<Cte> ctes) {
        return String.join(", ", ctes.stream()
                .map(cte -> cte.name() + " AS (" + cte.query().generate() + ")")
                .toList());
    }

    static String appendReturning(StringBuilder sql, List<Expression> returning) {
        if (!returning.isEmpty()) {
            sql.append(" RETURNING ").append(Expression.join(returning));
        }
        return sql.toString();
    }

    static String renderWindow(WindowSpecification window) {
        List<String> parts = new ArrayList<>();
        if (!window.partitionBy().isEmpty()) {
            parts.add("PARTITION BY " + Expression.join(window.partitionBy()));
        }
        if (!window.orderBy().isEmpty()) {
            parts.add("ORDER BY " + joinOrders(window.orderBy()));
        }
        return String.join(" ", parts);
    }
}
