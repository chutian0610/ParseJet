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
        OwnershipPolicy.validateParentless(expression);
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
            OwnershipPolicy.validateParentless(expression);
            expression.attach(owner);
        }
    }

    void setPartitionBy(int index, Expression expression) {
        AstRequirements.required(expression, "expression");
        if (index < 0 || index >= partitionBy.size()) {
            throw new IndexOutOfBoundsException(index);
        }
        OwnershipPolicy.validateParentless(expression);
        Expression previous = partitionBy.set(index, expression);
        OwnershipPolicy.detach(previous);
        if (owner != null) {
            expression.attach(owner);
        }
    }

    List<Expression> partitionByList() {
        return partitionBy;
    }
}
