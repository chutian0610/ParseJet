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
        return List.copyOf(columns);
    }

    public void addColumn(String column) {
        columns.add(AstRequirements.required(column, "column"));
    }

    public void setColumn(int index, String column) {
        columns.set(index, AstRequirements.required(column, "column"));
    }

    public void addAllColumns(List<String> newColumns) {
        AstRequirements.requiredList(newColumns, "columns");
        newColumns.forEach(this::addColumn);
    }

    public List<List<Expression>> values() {
        return values.stream().map(List::copyOf).toList();
    }

    public void addValueRow(List<Expression> row) {
        values.add(new ArrayList<>(AstRequirements.requiredList(row, "row")));
    }

    public void setValueRow(int index, List<Expression> row) {
        values.set(index, new ArrayList<>(
                AstRequirements.requiredList(row, "row")));
    }

    public void addAllValueRows(List<List<Expression>> rows) {
        AstRequirements.requiredList(rows, "rows");
        rows.forEach(this::addValueRow);
    }

    public Optional<Query> query() {
        return Optional.ofNullable(query);
    }

    public void query(Query query) {
        this.query = query;
    }

    public List<Expression> returning() {
        return List.copyOf(returning);
    }

    public void addReturning(Expression expression) {
        returning.add(AstRequirements.required(expression, "expression"));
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
