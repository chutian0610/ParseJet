package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;

public final class InsertValueRow {
    private final List<Expression> values = new ArrayList<>();

    private InsertValueRow(List<Expression> values) {
        this.values.addAll(AstRequirements.requiredList(values, "values"));
        if (this.values.isEmpty()) {
            throw new IllegalArgumentException("insert VALUES row must not be empty");
        }
    }

    public static InsertValueRow of(List<Expression> values) {
        return new InsertValueRow(values);
    }

    public List<Expression> values() {
        return List.copyOf(values);
    }

    boolean isShapeComplete() {
        return values.stream().allMatch(Expression::isShapeComplete);
    }

    public void addValue(Expression value) {
        AstRequirements.required(value, "value");
        requireCompletedShapeTransition(!value.isShapeComplete(), "value");
        values.add(value);
    }

    public void setValue(int index, Expression value) {
        AstRequirements.required(value, "value");
        if (index < 0 || index >= values.size()) {
            throw new IndexOutOfBoundsException(index);
        }
        requireCompletedShapeTransition(!value.isShapeComplete(), "value");
        values.set(index, value);
    }

    private void requireCompletedShapeTransition(
            boolean newShapeIncomplete, String name) {
        if (isShapeComplete() && newShapeIncomplete) {
            throw new IllegalArgumentException(name + " must remain shape-complete");
        }
    }
}
