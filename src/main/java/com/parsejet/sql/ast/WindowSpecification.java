package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;

public final class WindowSpecification {
    private final List<Expression> partitionBy = new ArrayList<>();
    private final List<OrderItem> orderBy = new ArrayList<>();
    private String referencedName;

    public static WindowSpecification of() {
        return new WindowSpecification();
    }

    private WindowSpecification() {
    }

    public List<Expression> partitionBy() {
        return partitionBy;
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
}
