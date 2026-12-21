package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;

public final class WindowSpecification {
    private final List<Expression> partitionBy = new ArrayList<>();
    private final List<OrderItem> orderBy = new ArrayList<>();
    private String referencedName;
    private Expression.Function owner;

    public static WindowSpecification of() {
        return new WindowSpecification();
    }

    private WindowSpecification() {
    }

    public List<Expression> partitionBy() {
        return List.copyOf(partitionBy);
    }

    public void addPartitionBy(Expression expression) {
        AstRequirements.required(expression, "expression");
        if (expression.parent().isPresent()) {
            throw new IllegalArgumentException("expression already has a parent");
        }
        if (owner != null) {
            expression.attach(owner);
        }
        partitionBy.add(expression);
    }

    public List<OrderItem> orderBy() {
        return orderBy;
    }

    public String referencedName() {
        return referencedName;
    }

    public void referencedName(String referencedName) {
        this.referencedName = referencedName;
    }

    void adoptBy(Expression.Function owner) {
        this.owner = owner;
        for (Expression expression : partitionBy) {
            if (expression.parent().isPresent()) {
                throw new IllegalArgumentException("window partitionBy expression already has a parent");
            }
            expression.attach(owner);
        }
    }

    void setPartitionBy(int index, Expression expression) {
        AstRequirements.required(expression, "expression");
        if (index < 0 || index >= partitionBy.size()) {
            throw new IndexOutOfBoundsException(index);
        }
        if (expression.parent().isPresent()) {
            throw new IllegalArgumentException("expression already has a parent");
        }
        Expression previous = partitionBy.set(index, expression);
        if (previous != null) {
            previous.attach(null);
        }
        if (owner != null) {
            expression.attach(owner);
        }
    }

    List<Expression> partitionByList() {
        return partitionBy;
    }
}
