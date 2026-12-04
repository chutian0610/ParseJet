package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class SelectStatement {
    private final List<SelectItem> items = new ArrayList<>();
    private final List<String> tables = new ArrayList<>();
    private final List<Expression> whereHolder = new ArrayList<>();

    public List<SelectItem> items() {
        return items;
    }

    public List<String> tables() {
        return tables;
    }

    public Optional<Expression> where() {
        return whereHolder.stream().findFirst();
    }

    public void where(Expression expression) {
        whereHolder.clear();
        whereHolder.add(expression);
    }
}
