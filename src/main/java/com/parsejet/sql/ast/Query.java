package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class Query {
    private final List<Cte> ctes = new ArrayList<>();
    private QueryBody body;
    private final List<OrderItem> orderBy = new ArrayList<>();
    private Expression limit;
    private Expression offset;

    public static Query of(QueryBody body) {
        require(body, "body");
        return new Query(body);
    }

    Query(QueryBody body) {
        this.body = body;
    }

    public List<Cte> ctes() {
        return List.copyOf(ctes);
    }

    public void addCte(Cte cte) {
        AstRequirements.required(cte, "cte");
        if (isShapeComplete() && !cte.query().isShapeComplete()) {
            throw new IllegalArgumentException("cte query must be shape-complete");
        }
        ctes.add(cte);
    }

    public void addAllCtes(List<Cte> newCtes) {
        AstRequirements.requiredList(newCtes, "ctes");
        newCtes.forEach(this::addCte);
    }

    public QueryBody body() {
        return body;
    }

    public List<OrderItem> orderBy() {
        return List.copyOf(orderBy);
    }

    public void addOrderBy(OrderItem orderItem) {
        AstRequirements.required(orderItem, "orderItem");
        requireCompletedShapeTransition(!orderItem.expression().isShapeComplete(),
                "order expression");
        orderBy.add(orderItem);
    }

    public void addAllOrderBy(List<OrderItem> newOrderItems) {
        AstRequirements.requiredList(newOrderItems, "orderItems");
        newOrderItems.forEach(this::addOrderBy);
    }

    public void setOrderBy(int index, OrderItem orderItem) {
        AstRequirements.required(orderItem, "orderItem");
        requireCompletedShapeTransition(!orderItem.expression().isShapeComplete(),
                "order expression");
        if (index < 0 || index >= orderBy.size()) {
            throw new IndexOutOfBoundsException(index);
        }
        orderBy.set(index, orderItem);
    }

    public Optional<Expression> limit() {
        return Optional.ofNullable(limit);
    }

    public Optional<Expression> offset() {
        return Optional.ofNullable(offset);
    }

    public void body(QueryBody body) {
        require(body, "body");
        requireCompletedShapeTransition(!body.isShapeComplete(), "body");
        this.body = body;
    }

    public void limit(Expression limit) {
        requireCompletedShapeTransition(limit != null && !limit.isShapeComplete(), "limit");
        this.limit = limit;
    }

    public void offset(Expression offset) {
        requireCompletedShapeTransition(offset != null && !offset.isShapeComplete(), "offset");
        this.offset = offset;
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }

    boolean isShapeComplete() {
        return body.isShapeComplete()
                && ctes.stream().allMatch(cte -> cte.query().isShapeComplete())
                && orderBy.stream().allMatch(orderItem ->
                        orderItem.expression().isShapeComplete())
                && (limit == null || limit.isShapeComplete())
                && (offset == null || offset.isShapeComplete());
    }

    void validateShape() {
        body.validateShape();
        ctes.forEach(cte -> cte.query().validateShape());
        orderBy.forEach(orderItem -> orderItem.expression().validateShape());
        if (limit != null) {
            limit.validateShape();
        }
        if (offset != null) {
            offset.validateShape();
        }
    }

    private void requireCompletedShapeTransition(
            boolean newShapeIncomplete, String name) {
        if (isShapeComplete() && newShapeIncomplete) {
            throw new IllegalArgumentException(name + " must remain shape-complete");
        }
    }
}
