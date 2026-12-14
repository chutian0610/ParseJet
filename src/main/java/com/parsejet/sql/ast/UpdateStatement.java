package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class UpdateStatement implements Statement {
    private final Table target;
    private final List<Assignment> assignments = new ArrayList<>();
    private Expression where;
    private Expression limit;
    private final List<Expression> returning = new ArrayList<>();

    public static UpdateStatement of(Table target) {
        require(target, "target");
        return new UpdateStatement(target);
    }

    UpdateStatement(Table target) {
        this.target = target;
    }

    public Table target() {
        return target;
    }

    public List<Assignment> assignments() {
        return assignments;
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
        StringBuilder sql = new StringBuilder("UPDATE ").append(target.generate()).append(" SET ");
        sql.append(String.join(", ", assignments.stream()
                .map(entry -> entry.column() + " = " + entry.value().generate()).toList()));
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

    public record Assignment(String column, Expression value) {
        public Assignment {
            AstRequirements.required(column, "column");
            AstRequirements.required(value, "value");
        }
    }
}
