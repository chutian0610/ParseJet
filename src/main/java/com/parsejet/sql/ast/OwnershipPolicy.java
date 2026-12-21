package com.parsejet.sql.ast;

final class OwnershipPolicy {
    private OwnershipPolicy() {
    }

    static void validateParentless(Expression child) {
        AstRequirements.required(child, "child");
        if (child.parent().isPresent()) {
            throw new IllegalArgumentException("expression already has a parent");
        }
    }

    static void detach(Expression child) {
        if (child != null) {
            child.attach(null);
        }
    }

    static Expression swap(Expression owner, Expression current, Expression replacement) {
        AstRequirements.required(replacement, "replacement");
        validateParentless(replacement);
        detach(current);
        replacement.attach(owner);
        return replacement;
    }

    static Expression swapNullable(Expression owner, Expression current, Expression replacement) {
        if (replacement == null) {
            detach(current);
            return null;
        }
        return swap(owner, current, replacement);
    }
}
