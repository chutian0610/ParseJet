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
        ctes.add(AstRequirements.required(cte, "cte"));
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
        orderBy.add(AstRequirements.required(orderItem, "orderItem"));
    }

    public void addAllOrderBy(List<OrderItem> newOrderItems) {
        AstRequirements.requiredList(newOrderItems, "orderItems");
        newOrderItems.forEach(this::addOrderBy);
    }

    public void setOrderBy(int index, OrderItem orderItem) {
        AstRequirements.required(orderItem, "orderItem");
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
        this.body = body;
    }

    public void limit(Expression limit) {
        this.limit = limit;
    }

    public void offset(Expression offset) {
        this.offset = offset;
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
