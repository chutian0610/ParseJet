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
        return ctes;
    }

    public QueryBody body() {
        return body;
    }

    public List<OrderItem> orderBy() {
        return orderBy;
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

    public String generate() {
        StringBuilder sql = new StringBuilder();
        if (!ctes.isEmpty()) {
            sql.append("WITH ").append(SqlText.joinMap(ctes)).append(" ");
        }
        sql.append(body.generate());
        if (!orderBy.isEmpty()) {
            sql.append(" ORDER BY ").append(SqlText.joinOrders(orderBy));
        }
        if (limit != null) {
            sql.append(" LIMIT ").append(limit.generate());
        }
        if (offset != null) {
            sql.append(" OFFSET ").append(offset.generate());
        }
        return sql.toString();
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
