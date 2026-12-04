package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;

final class WindowText {
    private WindowText() {
    }

    static String render(WindowSpecification window) {
        List<String> parts = new ArrayList<>();
        if (!window.partitionBy().isEmpty()) {
            parts.add("PARTITION BY " + Expression.join(window.partitionBy()));
        }
        if (!window.orderBy().isEmpty()) {
            parts.add("ORDER BY " + SqlText.joinOrders(window.orderBy()));
        }
        return "(" + String.join(" ", parts) + ")";
    }
}
