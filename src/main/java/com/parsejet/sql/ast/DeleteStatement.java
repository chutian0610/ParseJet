package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class DeleteStatement implements Statement {
    private final Table target;
    private Expression where;
    private Expression limit;
    private final List<Expression> returning = new ArrayList<>();

    public static DeleteStatement of(Table target) {
        require(target, "target");
        return new DeleteStatement(target);
    }

    DeleteStatement(Table target) {
        this.target = target;
    }

    public Table target() {
        return target;
    }

    public Optional<Expression> where() {
        return Optional.ofNullable(where);
    }

    public void where(Expression where) {
        this.where = where;
    }

    public Optional<Expression> limit() {
        return Optional.ofNullable(limit);
    }

    public void limit(Expression limit) {
        this.limit = limit;
    }

    public List<Expression> returning() {
        return List.copyOf(returning);
    }

    public void addReturning(Expression expression) {
        returning.add(AstRequirements.required(expression, "expression"));
    }

    public void returning(List<Expression> expressions) {
        AstRequirements.requiredList(expressions, "expressions");
        returning.clear();
        returning.addAll(expressions);
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
