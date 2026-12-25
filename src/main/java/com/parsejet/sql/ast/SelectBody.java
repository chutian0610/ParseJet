package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class SelectBody extends QueryBody {
    private final List<SelectItem> items = new ArrayList<>();
    private final boolean distinct;
    private Relation from;
    private Expression where;
    private final List<Expression> groupBy = new ArrayList<>();
    private Expression having;
    private final Map<String, WindowSpecification> windows = new LinkedHashMap<>();

    public static SelectBody of(boolean distinct) {
        return new SelectBody(distinct);
    }

    SelectBody(boolean distinct) {
        this.distinct = distinct;
    }

    public boolean distinct() {
        return distinct;
    }

    public List<SelectItem> items() {
        return List.copyOf(items);
    }

    public void addItem(SelectItem item) {
        items.add(AstRequirements.required(item, "item"));
    }

    public void addAllItems(List<SelectItem> newItems) {
        AstRequirements.requiredList(newItems, "items");
        newItems.forEach(this::addItem);
    }

    public void setItem(int index, SelectItem item) {
        items.set(index, AstRequirements.required(item, "item"));
    }

    public Optional<Relation> from() {
        return Optional.ofNullable(from);
    }

    public Optional<Expression> where() {
        return Optional.ofNullable(where);
    }

    public List<Expression> groupBy() {
        return List.copyOf(groupBy);
    }

    public void addGroupBy(Expression expression) {
        groupBy.add(AstRequirements.required(expression, "expression"));
    }

    public Optional<Expression> having() {
        return Optional.ofNullable(having);
    }

    public Map<String, WindowSpecification> windows() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(windows));
    }

    public void putWindow(String name, WindowSpecification window) {
        windows.put(AstRequirements.required(name, "name"),
                AstRequirements.required(window, "window"));
    }

    public void from(Relation from) {
        this.from = from;
    }

    public void where(Expression where) {
        this.where = where;
    }

    public void having(Expression having) {
        this.having = having;
    }

    @Override
    boolean isShapeComplete() {
        return !items.isEmpty();
    }

    @Override
    void validateShape() {
        if (items.isEmpty()) {
            throw new IllegalArgumentException("select item list must not be empty");
        }
        for (SelectItem item : items) {
            if (!item.isStar()) {
                item.expression().validateShape();
            }
        }
        if (from != null) {
            validateRelationShape(from);
        }
        if (where != null) {
            where.validateShape();
        }
        groupBy.forEach(Expression::validateShape);
        if (having != null) {
            having.validateShape();
        }
        windows.values().forEach(WindowSpecification::validateShape);
    }

    private void validateRelationShape(Relation relation) {
        if (relation instanceof DerivedTable derivedTable) {
            derivedTable.query().validateShape();
        } else if (relation instanceof Join join) {
            validateRelationShape(join.left());
            validateRelationShape(join.right());
            if (join.criterion().orElse(null) instanceof JoinCriterion.On on) {
                on.expression().validateShape();
            }
        }
    }
}
