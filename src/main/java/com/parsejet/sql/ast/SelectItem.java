package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class SelectItem {
    private final List<String> starQualifiers = new ArrayList<>();
    private Expression expression;
    private String alias;

    private SelectItem() {
    }

    public static SelectItem star() {
        return new SelectItem();
    }

    public static SelectItem star(List<String> qualifiers) {
        AstRequirements.requiredList(qualifiers, "qualifiers");
        SelectItem item = new SelectItem();
        item.starQualifiers.addAll(qualifiers);
        return item;
    }

    public static SelectItem of(Expression expression) {
        AstRequirements.required(expression, "expression");
        SelectItem item = new SelectItem();
        item.expression = expression;
        return item;
    }

    public static SelectItem of(Expression expression, String alias) {
        SelectItem item = of(expression);
        item.alias = alias;
        return item;
    }

    public boolean isStar() {
        return expression == null;
    }

    public List<String> starQualifiers() {
        return starQualifiers;
    }

    public Expression expression() {
        if (expression == null) {
            throw new IllegalStateException("star select item has no expression");
        }
        return expression;
    }

    public Optional<String> alias() {
        return Optional.ofNullable(alias);
    }

    public void alias(String alias) {
        this.alias = alias;
    }

    public String generate() {
        if (isStar()) {
            String qualifierText = String.join(".", starQualifiers);
            return starQualifiers.isEmpty() ? "*" : qualifierText + ".*";
        }
        String expressionText = expression.generate();
        return alias == null ? expressionText : expressionText + " AS " + alias;
    }

}
