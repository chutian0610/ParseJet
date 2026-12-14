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
        return returning;
    }

    public void returning(List<Expression> expressions) {
        AstRequirements.requiredList(expressions, "expressions");
        returning.clear();
        returning.addAll(expressions);
    }

    @Override
    public String generate() {
        StringBuilder sql = new StringBuilder("DELETE FROM ").append(target.generate());
        if (where != null) {
            sql.append(" WHERE ").append(where.generate());
        }
        if (limit != null) {
            sql.append(" LIMIT ").append(limit.generate());
        }
        return SqlText.appendReturning(sql, returning);
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
