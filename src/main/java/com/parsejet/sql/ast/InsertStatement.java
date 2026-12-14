package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class InsertStatement implements Statement {
    private final Table table;
    private final List<String> columns = new ArrayList<>();
    private final List<List<Expression>> values = new ArrayList<>();
    private Query query;
    private final List<Expression> returning = new ArrayList<>();

    public static InsertStatement of(Table table) {
        require(table, "table");
        return new InsertStatement(table);
    }

    InsertStatement(Table table) {
        this.table = table;
    }

    public Table table() {
        return table;
    }

    public List<String> columns() {
        return columns;
    }

    public List<List<Expression>> values() {
        return values;
    }

    public Optional<Query> query() {
        return Optional.ofNullable(query);
    }

    public void query(Query query) {
        this.query = query;
    }

    public List<Expression> returning() {
        return returning;
    }

    public void returning(List<Expression> expressions) {
        AstRequirements.requiredList(expressions, "expressions");
        returning.clear();
        returning.addAll(expressions);
    }

    @Override
    public String generate() {
        StringBuilder sql = new StringBuilder("INSERT INTO ").append(table.generate());
        if (!columns.isEmpty()) {
            sql.append(" (").append(String.join(", ", columns)).append(")");
        }
        if (!values.isEmpty()) {
            sql.append(" VALUES ").append(String.join(", ", values.stream()
                    .map(row -> "(" + Expression.join(row) + ")").toList()));
        } else if (query != null) {
            sql.append(" ").append(query.generate());
        }
        return SqlText.appendReturning(sql, returning);
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
