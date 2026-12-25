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
        return List.copyOf(assignments);
    }

    public void addAssignment(Assignment assignment) {
        assignments.add(AstRequirements.required(assignment, "assignment"));
    }

    public void setAssignment(int index, Assignment assignment) {
        assignments.set(index, AstRequirements.required(assignment, "assignment"));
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

    public void validateCompletion() {
        validateShape();
    }

    void validateShape() {
        if (assignments.isEmpty()) {
            throw new IllegalArgumentException("assignment list must not be empty");
        }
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

    public record Assignment(String column, Expression value) {
        public Assignment {
            AstRequirements.required(column, "column");
            if (column.isBlank()) {
                throw new IllegalArgumentException("assignment column must not be blank");
            }
            AstRequirements.required(value, "value");
        }
    }
}
