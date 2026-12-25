package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class InsertStatement implements Statement {
    private final Table table;
    private final List<String> columns = new ArrayList<>();
    private final List<InsertValueRow> values = new ArrayList<>();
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

    public List<InsertValueRow> values() {
        return List.copyOf(values);
    }

    public void addValueRow(List<Expression> row) {
        requireNoSourceConflict(false);
        InsertValueRow newRow = InsertValueRow.of(row);
        requireCompletedShapeTransition(!newRow.isShapeComplete(), "VALUES row");
        values.add(newRow);
    }

    public void setValueRow(int index, List<Expression> row) {
        requireNoSourceConflict(false);
        InsertValueRow newRow = InsertValueRow.of(row);
        requireCompletedShapeTransition(!newRow.isShapeComplete(), "VALUES row");
        values.set(index, newRow);
    }

    public void addAllValueRows(List<List<Expression>> rows) {
        AstRequirements.requiredList(rows, "rows");
        rows.forEach(this::addValueRow);
    }

    public Optional<Query> query() {
        return Optional.ofNullable(query);
    }

    public void query(Query query) {
        AstRequirements.required(query, "query");
        requireNoSourceConflict(true);
        requireCompletedShapeTransition(!query.isShapeComplete(), "source query");
        this.query = query;
    }

    public List<Expression> returning() {
        return List.copyOf(returning);
    }

    public void addReturning(Expression expression) {
        AstRequirements.required(expression, "expression");
        requireCompletedShapeTransition(!expression.isShapeComplete(), "returning expression");
        returning.add(expression);
    }

    public void returning(List<Expression> expressions) {
        AstRequirements.requiredList(expressions, "expressions");
        requireCompletedShapeTransition(expressions.stream()
                .anyMatch(expression -> !expression.isShapeComplete()),
                "returning expressions");
        returning.clear();
        returning.addAll(expressions);
    }

    public void validateCompletion() {
        validateShape();
    }

    boolean isShapeComplete() {
        boolean hasValues = !values.isEmpty();
        boolean hasQuery = query != null;
        if (hasValues == hasQuery) {
            return false;
        }
        if (hasQuery) {
            return query.isShapeComplete()
                    && returning.stream().allMatch(Expression::isShapeComplete);
        }
        return values.stream().allMatch(InsertValueRow::isShapeComplete)
                && returning.stream().allMatch(Expression::isShapeComplete);
    }

    void validateShape() {
        boolean hasValues = !values.isEmpty();
        boolean hasQuery = query != null;
        if (!hasValues && !hasQuery) {
            throw new IllegalArgumentException(
                    "insert must define VALUES rows or a source query");
        }
        if (hasValues && hasQuery) {
            throw new IllegalArgumentException(
                    "insert must define either VALUES rows or a source query");
        }
        if (values.stream().anyMatch(row -> row.values().isEmpty())) {
            throw new IllegalArgumentException("insert VALUES row must not be empty");
        }
        values.forEach(row -> row.values().forEach(Expression::validateShape));
        if (hasQuery) {
            query.validateShape();
        }
        returning.forEach(Expression::validateShape);
    }

    private void requireNoSourceConflict(boolean addingQuery) {
        boolean hasValues = !values.isEmpty();
        boolean hasQuery = query != null;
        if (addingQuery && hasValues) {
            throw new IllegalArgumentException(
                    "insert must define either VALUES rows or a source query");
        }
        if (!addingQuery && hasQuery) {
            throw new IllegalArgumentException(
                    "insert must define either VALUES rows or a source query");
        }
    }

    private void requireCompletedShapeTransition(
            boolean newShapeIncomplete, String name) {
        if (isShapeComplete() && newShapeIncomplete) {
            throw new IllegalArgumentException(name + " must remain shape-complete");
        }
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
