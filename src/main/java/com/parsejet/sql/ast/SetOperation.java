package com.parsejet.sql.ast;

public final class SetOperation extends QueryBody {
    private final String operator;
    private final String quantifier;
    private QueryBody left;
    private QueryBody right;

    public static SetOperation of(String operator, String quantifier, QueryBody left, QueryBody right) {
        require(operator, "operator");
        require(left, "left");
        require(right, "right");
        return new SetOperation(operator, quantifier, left, right);
    }

    SetOperation(String operator, String quantifier, QueryBody left, QueryBody right) {
        this.operator = operator;
        this.quantifier = quantifier;
        this.left = left;
        this.right = right;
    }

    public String operator() {
        return operator;
    }

    public String quantifier() {
        return quantifier;
    }

    public QueryBody left() {
        return left;
    }

    public QueryBody right() {
        return right;
    }

    public void left(QueryBody left) {
        require(left, "left");
        this.left = left;
    }

    public void right(QueryBody right) {
        require(right, "right");
        this.right = right;
    }

    @Override
    public String generate() {
        String quantifierText = quantifier == null ? "" : " " + quantifier;
        return left.generate() + " " + operator + quantifierText + " " + right.generate();
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
