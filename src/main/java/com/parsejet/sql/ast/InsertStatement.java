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

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
