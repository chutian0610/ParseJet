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

    public void addValue(Expression value) {
        values.add(AstRequirements.required(value, "value"));
    }

    public void setValue(int index, Expression value) {
        values.set(index, AstRequirements.required(value, "value"));
    }
}
