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
        requireCompletedShapeTransition(expression);
        if (owner != null) {
            expression.attach(owner);
        }
        partitionBy.add(expression);
    }

    public List<OrderItem> orderBy() {
        return List.copyOf(orderBy);
    }

    public void addOrderBy(OrderItem orderItem) {
        AstRequirements.required(orderItem, "orderItem");
        requireCompletedShapeTransition(orderItem.expression());
        attachOrderExpression(orderItem);
        orderBy.add(orderItem);
    }

    public void addAllOrderBy(List<OrderItem> newOrderItems) {
        AstRequirements.requiredList(newOrderItems, "orderItems");
        newOrderItems.forEach(this::addOrderBy);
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
        for (OrderItem orderItem : orderBy) {
            attachOrderExpression(orderItem);
        }
    }

    void setPartitionBy(int index, Expression expression) {
        AstRequirements.required(expression, "expression");
        if (index < 0 || index >= partitionBy.size()) {
            throw new IndexOutOfBoundsException(index);
        }
        requireCompletedShapeTransition(expression);
        OwnershipPolicy.validateParentless(expression);
        Expression previous = partitionBy.set(index, expression);
        OwnershipPolicy.detach(previous);
        if (owner != null) {
            expression.attach(owner);
        }
    }

    void setOrderBy(int index, OrderItem orderItem) {
        AstRequirements.required(orderItem, "orderItem");
        if (index < 0 || index >= orderBy.size()) {
            throw new IndexOutOfBoundsException(index);
        }
        requireCompletedShapeTransition(orderItem.expression());
        OwnershipPolicy.validateParentless(orderItem.expression());
        OwnershipPolicy.detach(orderBy.get(index).expression());
        attachOrderExpression(orderItem);
        orderBy.set(index, orderItem);
    }

    private void attachOrderExpression(OrderItem orderItem) {
        OwnershipPolicy.validateParentless(orderItem.expression());
        if (owner != null) {
            orderItem.expression().attach(owner);
        }
    }

    List<Expression> partitionByList() {
        return partitionBy;
    }

    List<OrderItem> orderByList() {
        return orderBy;
    }

    void validateShape() {
        partitionBy.forEach(Expression::validateShape);
        orderBy.forEach(orderItem -> orderItem.expression().validateShape());
    }

    boolean isShapeComplete() {
        return partitionBy.stream().allMatch(Expression::isShapeComplete)
                && orderBy.stream().allMatch(orderItem ->
                        orderItem.expression().isShapeComplete());
    }

    private void requireCompletedShapeTransition(Expression expression) {
        if (isShapeComplete() && !expression.isShapeComplete()) {
            throw new IllegalArgumentException("window expression must remain shape-complete");
        }
    }

    void replaceOrderExpression(Expression child, Expression replacement) {
        AstRequirements.required(replacement, "expression");
        if (isShapeComplete() && !replacement.isShapeComplete()) {
            throw new IllegalArgumentException(
                    "order expression must remain shape-complete");
        }
        for (int index = 0; index < orderBy.size(); index++) {
            OrderItem orderItem = orderBy.get(index);
            if (orderItem.expression() == child) {
                OwnershipPolicy.validateParentless(replacement);
                OwnershipPolicy.detach(child);
                orderItem.expression(replacement);
                attachOrderExpression(orderItem);
                return;
            }
        }
        throw new IllegalArgumentException("expression is not a direct child");
    }
}
