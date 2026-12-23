package com.parsejet.sql.ast;

import java.util.List;
import java.util.Objects;

public sealed interface JoinCriterion permits JoinCriterion.On, JoinCriterion.Using {
    static JoinCriterion on(Expression expression) {
        return new On(expression);
    }

    static JoinCriterion using(List<String> columns) {
        return new Using(columns);
    }

    final class On implements JoinCriterion {
        private final Expression expression;

        private On(Expression expression) {
            AstRequirements.required(expression, "expression");
            this.expression = expression;
        }

        public Expression expression() {
            return expression;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof On criterion && expression.equals(criterion.expression);
        }

        @Override
        public int hashCode() {
            return Objects.hash(expression);
        }

        @Override
        public String toString() {
            return "On[expression=" + expression + "]";
        }
    }

    final class Using implements JoinCriterion {
        private final List<String> columns;

        private Using(List<String> columns) {
            AstRequirements.requiredList(columns, "columns");
            if (columns.isEmpty()) {
                throw new IllegalArgumentException("columns must not be empty");
            }
            this.columns = List.copyOf(columns);
        }

        public List<String> columns() {
            return List.copyOf(columns);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Using criterion && columns.equals(criterion.columns);
        }

        @Override
        public int hashCode() {
            return Objects.hash(columns);
        }

        @Override
        public String toString() {
            return "Using[columns=" + columns + "]";
        }
    }
}
