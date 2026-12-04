package com.parsejet.sql;

import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SelectStatement;
import java.util.stream.Collectors;

public final class SqlGenerator {
    private SqlGenerator() {
    }

    public static String generate(Ast ast) {
        SelectStatement statement = ast.asSelectStatement();
        String items = statement.items().stream()
                .map(item -> item.qualifier()
                        .map(qualifier -> qualifier + "." + item.name())
                        .orElse(item.name()))
                .collect(Collectors.joining(", "));
        StringBuilder sql = new StringBuilder("SELECT ").append(items);
        if (!statement.tables().isEmpty()) {
            sql.append(" FROM ").append(String.join(", ", statement.tables()));
        }
        statement.where().ifPresent(expression -> sql.append(" WHERE ").append(expression.generate()));
        return sql.toString();
    }
}
