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

    public Join(String type, Relation left, Relation right, Expression condition) {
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
        return usingColumns;
    }

    public void left(Relation left) {
        this.left = left;
    }

    public void right(Relation right) {
        this.right = right;
    }

    public void condition(Expression condition) {
        this.condition = condition;
    }

    @Override
    public String generate() {
        String sql = left.generate() + " " + type + " " + right.generate();
        if (condition != null) {
            sql += " ON " + condition.generate();
        } else if (!usingColumns.isEmpty()) {
            sql += " USING (" + String.join(", ", usingColumns) + ")";
        }
        return sql;
    }
}
