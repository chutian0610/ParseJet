package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class Join extends Relation {
    private final String type;
    private Relation left;
    private Relation right;
    private Expression condition;
    private final List<String> usingColumns = new ArrayList<>();

    public static Join of(String type, Relation left, Relation right, Expression condition) {
        require(type, "type");
        require(left, "left");
        require(right, "right");
        return new Join(type, left, right, condition);
    }

    Join(String type, Relation left, Relation right, Expression condition) {
        this.type = type;
        this.left = left;
        this.right = right;
        this.condition = condition;
    }

    public String type() {
        return type;
    }

    public Relation left() {
        return left;
    }

    public Relation right() {
        return right;
    }

    public Optional<Expression> condition() {
        return Optional.ofNullable(condition);
    }

    public List<String> usingColumns() {
        return List.copyOf(usingColumns);
    }

    public void addUsingColumn(String column) {
        usingColumns.add(AstRequirements.required(column, "column"));
    }

    public void addAllUsingColumns(List<String> newColumns) {
        AstRequirements.requiredList(newColumns, "columns");
        newColumns.forEach(this::addUsingColumn);
    }

    public void left(Relation left) {
        require(left, "left");
        this.left = left;
    }

    public void right(Relation right) {
        require(right, "right");
        this.right = right;
    }

    public void condition(Expression condition) {
        this.condition = condition;
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
