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
        AstRequirements.required(assignment, "assignment");
        requireCompletedShapeTransition(!assignment.value().isShapeComplete(),
                "assignment value");
        assignments.add(assignment);
    }

    public void setAssignment(int index, Assignment assignment) {
        AstRequirements.required(assignment, "assignment");
        requireCompletedShapeTransition(!assignment.value().isShapeComplete(),
                "assignment value");
        assignments.set(index, assignment);
    }

    public Optional<Expression> where() {
        return Optional.ofNullable(where);
    }

    public void where(Expression where) {
        requireCompletedShapeTransition(where != null && !where.isShapeComplete(), "where");
        this.where = where;
    }

    public Optional<Expression> limit() {
        return Optional.ofNullable(limit);
    }

    public void limit(Expression limit) {
        requireCompletedShapeTransition(limit != null && !limit.isShapeComplete(), "limit");
        this.limit = limit;
    }

    public List<Expression> returning() {
        return List.copyOf(returning);
    }

    public void validateCompletion() {
        validateShape();
    }

    boolean isShapeComplete() {
        return !assignments.isEmpty()
                && assignments.stream().allMatch(assignment ->
                        assignment.value().isShapeComplete())
                && (where == null || where.isShapeComplete())
                && (limit == null || limit.isShapeComplete())
                && returning.stream().allMatch(Expression::isShapeComplete);
    }

    void validateShape() {
        if (assignments.isEmpty()) {
            throw new IllegalArgumentException("assignment list must not be empty");
        }
        assignments.forEach(assignment -> assignment.value().validateShape());
        if (where != null) {
            where.validateShape();
        }
        if (limit != null) {
            limit.validateShape();
        }
        returning.forEach(Expression::validateShape);
    }

    public void addReturning(Expression expression) {
        AstRequirements.required(expression, "expression");
        requireCompletedShapeTransition(!expression.isShapeComplete(), "returning expression");
        returning.add(expression);
    }

    public void returning(List<Expression> expressions) {
        AstRequirements.requiredList(expressions, "expressions");
        requireCompletedShapeTransition(expressions.stream()
                .anyMatch(expression -> !expression.isShapeComplete()),
                "returning expressions");
        returning.clear();
        returning.addAll(expressions);
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }

    private void requireCompletedShapeTransition(
            boolean newShapeIncomplete, String name) {
        if (isShapeComplete() && newShapeIncomplete) {
            throw new IllegalArgumentException(name + " must remain shape-complete");
        }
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
