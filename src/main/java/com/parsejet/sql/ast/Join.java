package com.parsejet.sql.ast;

import java.util.Optional;

public final class Join extends Relation {
    private final JoinKind kind;
    private Relation left;
    private Relation right;
    private JoinCriterion criterion;

    public static Join of(
            JoinKind kind, Relation left, Relation right, JoinCriterion criterion) {
        require(kind, "kind");
        require(left, "left");
        require(right, "right");
        return new Join(kind, left, right, criterion);
    }

    Join(JoinKind kind, Relation left, Relation right, JoinCriterion criterion) {
        this.kind = kind;
        this.left = left;
        this.right = right;
        setCriterion(criterion);
    }

    public JoinKind kind() {
        return kind;
    }

    public Relation left() {
        return left;
    }

    public Relation right() {
        return right;
    }

    public Optional<JoinCriterion> criterion() {
        return Optional.ofNullable(criterion);
    }

    public void criterion(JoinCriterion criterion) {
        setCriterion(criterion);
    }

    public void left(Relation left) {
        require(left, "left");
        this.left = left;
    }

    public void right(Relation right) {
        require(right, "right");
        this.right = right;
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }

    private void setCriterion(JoinCriterion criterion) {
        if (kind == JoinKind.COMMA || kind == JoinKind.CROSS) {
            if (criterion != null) {
                throw new IllegalArgumentException(kind.label() + " join must not have a criterion");
            }
            this.criterion = null;
            return;
        }
        if (kind != JoinKind.INNER && criterion == null) {
            throw new IllegalArgumentException(kind.label() + " join requires a criterion");
        }
        this.criterion = criterion;
    }
}
