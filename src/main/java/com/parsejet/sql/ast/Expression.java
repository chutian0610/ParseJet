package com.parsejet.sql.ast;

import com.parsejet.sql.ExpressionPrecedence;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public sealed class Expression permits Expression.Literal, Expression.PreservedLiteral,
        Expression.Identifier, Expression.Function, Expression.Cast, Expression.Case,
        Expression.Subquery, Expression.Unary, Expression.Binary, Expression.Predicate {
    private Expression parent;

    Expression() {
    }

    void validateShape() {
    }

    boolean isShapeComplete() {
        return true;
    }

    void requireCompletedShapeTransition(Expression replacement) {
        if (replacement != null && isShapeComplete() && !replacement.isShapeComplete()) {
            throw new IllegalArgumentException("expression must remain shape-complete");
        }
    }

    Optional<Expression> parent() {
        return Optional.ofNullable(parent);
    }

    public boolean hasParent() {
        return parent != null;
    }

    public boolean isOwnedBy(Expression candidate) {
        return parent == candidate;
    }

    public void replaceWith(Expression replacement) {
        required(replacement, "replacement");
        if (parent == null) {
            throw new UnsupportedOperationException("root expression cannot be replaced through replaceWith");
        }
        parent.replaceChild(this, replacement);
    }

    protected void replaceChild(Expression child, Expression replacement) {
        throw new UnsupportedOperationException("expression does not contain a replaceable child");
    }

    void attach(Expression parent) {
        this.parent = parent;
    }

    public static Expression numericLiteral(String value) {
        return new Literal(value, Literal.Style.NUMERIC, null);
    }

    public static Expression stringLiteral(String value, QuoteStyle quote) {
        required(value, "value");
        required(quote, "quote");
        return new Literal(value, Literal.Style.STRING, quote);
    }

    public static Expression preservedLiteral(String lexicalForm) {
        return new PreservedLiteral(required(lexicalForm, "lexicalForm"));
    }

    public static Expression booleanLiteral(boolean value) {
        return new Literal(String.valueOf(value), Literal.Style.BOOLEAN, null);
    }

    public static Expression nullLiteral() {
        return new Literal("NULL", Literal.Style.NULL, null);
    }

    public static Expression identifier(String qualifier, String name) {
        required(name, "name");
        return new Identifier(qualifier, name, null);
    }

    public static Expression quotedIdentifier(String name, char quote) {
        required(name, "name");
        return new Identifier(null, name, quote);
    }

    public static Expression star(List<String> qualifiers) {
        requiredList(qualifiers, "qualifiers");
        return new Identifier(String.join(".", qualifiers), "*", null);
    }

    public static Expression function(String name, List<Expression> arguments, WindowSpecification window) {
        required(name, "name");
        requiredList(arguments, "arguments");
        return new Function(name, arguments, window);
    }

    public static Expression cast(Expression operand, String typeName) {
        required(operand, "operand");
        required(typeName, "typeName");
        return new Cast(operand, typeName);
    }

    public static Expression caseExpression(Expression operand, List<WhenClause> whenClauses, Expression defaultValue) {
        requiredList(whenClauses, "whenClauses");
        if (whenClauses.isEmpty()) {
            throw new IllegalArgumentException("CASE must define WHEN clauses");
        }
        return new Case(operand, whenClauses, defaultValue);
    }

    public static Expression subquery(Query query) {
        required(query, "query");
        return new Subquery(query);
    }

    public static Expression in(Expression operand, List<Expression> values, boolean negated) {
        required(operand, "operand");
        requiredList(values, "values");
        if (values.isEmpty()) {
            throw new IllegalArgumentException("IN value list must not be empty");
        }
        return new Predicate(PredicateShape.IN, negated, operand, values, null);
    }

    public static Expression inSubquery(Expression operand, Query subquery, boolean negated) {
        required(operand, "operand");
        required(subquery, "subquery");
        return new Predicate(PredicateShape.IN, negated, operand, List.of(), subquery);
    }

    public static Expression between(Expression operand, Expression low, Expression high, boolean negated) {
        required(operand, "operand");
        required(low, "low");
        required(high, "high");
        return new Predicate(PredicateShape.BETWEEN, negated, operand, List.of(low, high), null);
    }

    public static Expression pattern(Expression operand, Expression pattern, boolean negated) {
        required(operand, "operand");
        required(pattern, "pattern");
        return new Predicate(PredicateShape.LIKE, negated, operand, List.of(pattern), null);
    }

    public static Expression unary(String operator, Expression operand) {
        required(operator, "operator");
        required(operand, "operand");
        return new Unary(operator, operand);
    }

    public static Expression binary(Expression left, String operator, Expression right) {
        required(left, "left");
        required(operator, "operator");
        required(right, "right");
        return new Binary(left, operator, right);
    }

    public static Expression isNull(Expression operand, boolean negated) {
        required(operand, "operand");
        return new Predicate(PredicateShape.IS_NULL, negated, operand, List.of(), null);
    }

    public enum PredicateShape {
        COMPARISON,
        IS_NULL,
        IN,
        BETWEEN,
        LIKE
    }

    public record WhenClause(Expression condition, Expression result) {
        public WhenClause {
            required(condition, "condition");
            required(result, "result");
        }
    }

    public enum QuoteStyle {
        SINGLE('\''),
        DOUBLE('"');

        private final char character;

        QuoteStyle(char character) {
            this.character = character;
        }

        public char character() {
            return character;
        }
    }

    private static <T> T required(T value, String name) {
        return AstRequirements.required(value, name);
    }

    private static <T> List<T> requiredList(List<T> values, String name) {
        return AstRequirements.requiredList(values, name);
    }

    protected Expression swapChild(Expression current, Expression replacement) {
        return OwnershipPolicy.swap(this, current, replacement);
    }

    protected Expression swapNullableChild(Expression current, Expression replacement) {
        return OwnershipPolicy.swapNullable(this, current, replacement);
    }

    public static final class Literal extends Expression {
        private String value;
        private final Style style;
        private final QuoteStyle quote;

        private Literal(String value, Style style, QuoteStyle quote) {
            this.value = value;
            this.style = style;
            this.quote = quote;
        }

        public String value() {
            return value;
        }

        public QuoteStyle quote() {
            return quote;
        }

        public void setValue(String value) {
            required(value, "value");
            this.value = value;
        }

        private enum Style {
            NUMERIC,
            STRING,
            BOOLEAN,
            NULL
        }
    }

    public static final class PreservedLiteral extends Expression {
        private String lexicalForm;

        private PreservedLiteral(String lexicalForm) {
            this.lexicalForm = lexicalForm;
        }

        public String lexicalForm() {
            return lexicalForm;
        }

        public void setLexicalForm(String lexicalForm) {
            required(lexicalForm, "lexicalForm");
            this.lexicalForm = lexicalForm;
        }

    }

    public static final class Identifier extends Expression {
        private final Character quote;
        private final String qualifier;
        private String name;

        private Identifier(String qualifier, String name, Character quote) {
            this.qualifier = qualifier;
            this.name = name;
            this.quote = quote;
        }

        public Optional<String> qualifier() {
            return Optional.ofNullable(qualifier);
        }

        public String name() {
            return name;
        }

        public void setName(String name) {
        required(name, "name");
            this.name = name;
        }

        public Optional<Character> quote() {
            return Optional.ofNullable(quote);
        }

    }

    public static final class Function extends Expression {
        private final String name;
        private final List<Expression> arguments = new ArrayList<>();
        private final WindowSpecification window;

        private Function(String name, List<Expression> arguments, WindowSpecification window) {
            this.name = name;
            arguments.forEach(argument ->
                    this.arguments.add(swapChild(null, argument)));
            this.window = window;
            if (window != null) {
                window.adoptBy(this);
            }
        }

        @Override
        void validateShape() {
            arguments.forEach(Expression::validateShape);
            if (window != null) {
                window.validateShape();
            }
        }

        @Override
        boolean isShapeComplete() {
            return arguments.stream().allMatch(Expression::isShapeComplete)
                    && (window == null || window.isShapeComplete());
        }

        public String name() {
            return name;
        }

        public List<Expression> arguments() {
            return List.copyOf(arguments);
        }

        public Optional<WindowSpecification> window() {
            return Optional.ofNullable(window);
        }

        public void addArgument(Expression argument) {
            requireCompletedShapeTransition(argument);
            arguments.add(swapChild(null, argument));
        }

        public void setArgument(int index, Expression argument) {
            if (index < 0 || index >= arguments.size()) {
                throw new IndexOutOfBoundsException(index);
            }
            requireCompletedShapeTransition(argument);
            arguments.set(index, swapChild(arguments.get(index), argument));
        }

        public Expression removeArgument(int index) {
            Expression argument = arguments.remove(index);
            OwnershipPolicy.detach(argument);
            return argument;
        }

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
            for (int index = 0; index < arguments.size(); index++) {
                if (arguments.get(index) == child) {
                    setArgument(index, replacement);
                    return;
                }
            }
            if (window != null) {
                var windowPartitionBy = window.partitionByList();
                for (int index = 0; index < windowPartitionBy.size(); index++) {
                    if (windowPartitionBy.get(index) == child) {
                        window.setPartitionBy(index, replacement);
                        return;
                    }
                }
            }
            if (window != null) {
                for (OrderItem orderItem : window.orderByList()) {
                    if (orderItem.expression() == child) {
                        window.replaceOrderExpression(child, replacement);
                        return;
                    }
                }
            }
            throw new IllegalArgumentException("expression is not a direct child");
        }
    }

    public static final class Cast extends Expression {
        private Expression operand;
        private final String typeName;

        private Cast(Expression operand, String typeName) {
            this.operand = swapChild(null, operand);
            this.typeName = typeName;
        }

        @Override
        void validateShape() {
            operand.validateShape();
        }

        public Expression operand() {
            return operand;
        }

        @Override
        boolean isShapeComplete() {
            return operand.isShapeComplete();
        }

        public String typeName() {
            return typeName;
        }

        public void operand(Expression operand) {
            requireCompletedShapeTransition(operand);
            this.operand = swapChild(this.operand, operand);
        }

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
            if (child == operand) {
                operand(replacement);
            } else {
                throw new IllegalArgumentException("expression is not a direct child");
            }
        }

    }

    public static final class Case extends Expression {
        private Expression operand;
        private final List<WhenClause> whenClauses = new ArrayList<>();
        private Expression defaultValue;

        private Case(Expression operand, List<WhenClause> whenClauses, Expression defaultValue) {
            setOperand(operand);
            whenClauses.forEach(this::appendWhenClause);
            setDefaultValue(defaultValue);
        }

        @Override
        void validateShape() {
            if (operand != null) {
                operand.validateShape();
            }
            for (WhenClause clause : whenClauses) {
                clause.condition().validateShape();
                clause.result().validateShape();
            }
            if (defaultValue != null) {
                defaultValue.validateShape();
            }
        }

        @Override
        boolean isShapeComplete() {
            return (operand == null || operand.isShapeComplete())
                    && whenClauses.stream().allMatch(clause ->
                            clause.condition().isShapeComplete()
                                    && clause.result().isShapeComplete())
                    && (defaultValue == null || defaultValue.isShapeComplete());
        }

        public Optional<Expression> operand() {
            return Optional.ofNullable(operand);
        }

        public List<WhenClause> whenClauses() {
            return List.copyOf(whenClauses);
        }

        public Optional<Expression> defaultValue() {
            return Optional.ofNullable(defaultValue);
        }

        public void operand(Expression operand) {
            requireCompletedShapeTransition(operand);
            setOperand(operand);
        }

        public void defaultValue(Expression defaultValue) {
            requireCompletedShapeTransition(defaultValue);
            setDefaultValue(defaultValue);
        }

        public void addWhenClause(WhenClause whenClause) {
            required(whenClause, "whenClause");
            requireCompletedShapeTransition(whenClause.condition());
            requireCompletedShapeTransition(whenClause.result());
            appendWhenClause(whenClause);
        }

        private void appendWhenClause(WhenClause whenClause) {
            OwnershipPolicy.validateParentless(whenClause.condition());
            OwnershipPolicy.validateParentless(whenClause.result());
            whenClauses.add(whenClause);
            whenClause.condition().attach(this);
            whenClause.result().attach(this);
        }

        public void setWhenClause(int index, WhenClause whenClause) {
            if (index < 0 || index >= whenClauses.size()) {
                throw new IndexOutOfBoundsException(index);
            }
            required(whenClause, "whenClause");
            requireCompletedShapeTransition(whenClause.condition());
            requireCompletedShapeTransition(whenClause.result());
            OwnershipPolicy.validateParentless(whenClause.condition());
            OwnershipPolicy.validateParentless(whenClause.result());
            WhenClause oldClause = whenClauses.set(index, whenClause);
            OwnershipPolicy.detach(oldClause.condition());
            OwnershipPolicy.detach(oldClause.result());
            whenClause.condition().attach(this);
            whenClause.result().attach(this);
        }

        public void setWhenCondition(int index, Expression condition) {
            checkWhenClauseIndex(index);
            required(condition, "condition");
            requireCompletedShapeTransition(condition);
            OwnershipPolicy.validateParentless(condition);
            WhenClause oldClause = whenClauses.get(index);
            whenClauses.set(index, new WhenClause(condition, oldClause.result()));
            OwnershipPolicy.detach(oldClause.condition());
            OwnershipPolicy.detach(oldClause.result());
            condition.attach(this);
            oldClause.result().attach(this);
        }

        public void setWhenResult(int index, Expression result) {
            checkWhenClauseIndex(index);
            required(result, "result");
            requireCompletedShapeTransition(result);
            OwnershipPolicy.validateParentless(result);
            WhenClause oldClause = whenClauses.get(index);
            whenClauses.set(index, new WhenClause(oldClause.condition(), result));
            OwnershipPolicy.detach(oldClause.condition());
            OwnershipPolicy.detach(oldClause.result());
            oldClause.condition().attach(this);
            result.attach(this);
        }

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
            if (operand == child) {
                operand(replacement);
                return;
            }
            if (defaultValue == child) {
                defaultValue(replacement);
                return;
            }
            for (int index = 0; index < whenClauses.size(); index++) {
                WhenClause clause = whenClauses.get(index);
                if (clause.condition() == child) {
                    setWhenCondition(index, replacement);
                    return;
                }
                if (clause.result() == child) {
                    setWhenResult(index, replacement);
                    return;
                }
            }
            throw new IllegalArgumentException("expression is not a direct child");
        }

        private void setOperand(Expression operand) {
            this.operand = swapNullableChild(this.operand, operand);
        }

        private void setDefaultValue(Expression defaultValue) {
            this.defaultValue = swapNullableChild(this.defaultValue, defaultValue);
        }

        private void checkWhenClauseIndex(int index) {
            if (index < 0 || index >= whenClauses.size()) {
                throw new IndexOutOfBoundsException(index);
            }
        }

    }

    public static final class Subquery extends Expression {
        private final Query query;

        private Subquery(Query query) {
            this.query = query;
        }

        @Override
        void validateShape() {
            query.validateShape();
        }

        @Override
        boolean isShapeComplete() {
            return query.isShapeComplete();
        }

        public Query query() {
            return query;
        }

    }

    public static final class Unary extends Expression {
        private final String operator;
        private Expression operand;

        private Unary(String operator, Expression operand) {
            this.operator = operator;
            this.operand = swapChild(null, operand);
        }

        @Override
        void validateShape() {
            operand.validateShape();
        }

        @Override
        boolean isShapeComplete() {
            return operand.isShapeComplete();
        }

        public String operator() {
            return operator;
        }

        public Expression operand() {
            return operand;
        }

        public void operand(Expression operand) {
            requireCompletedShapeTransition(operand);
            this.operand = swapChild(this.operand, operand);
        }

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
            requireCompletedShapeTransition(replacement);
            if (child == operand) {
                operand(replacement);
            } else {
                throw new IllegalArgumentException("expression is not a direct child");
            }
        }

    }

    public static final class Binary extends Expression {
        private Expression left;
        private final String operator;
        private Expression right;

        private Binary(Expression left, String operator, Expression right) {
            this.left = swapChild(null, left);
            this.operator = operator;
            this.right = swapChild(null, right);
        }

        @Override
        void validateShape() {
            left.validateShape();
            right.validateShape();
        }

        @Override
        boolean isShapeComplete() {
            return left.isShapeComplete() && right.isShapeComplete();
        }

        public Expression left() {
            return left;
        }

        public String operator() {
            return operator;
        }

        public Expression right() {
            return right;
        }

        public void left(Expression left) {
            requireCompletedShapeTransition(left);
            this.left = swapChild(this.left, left);
        }

        public void right(Expression right) {
            requireCompletedShapeTransition(right);
            this.right = swapChild(this.right, right);
        }

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
            if (child == left) {
                left(replacement);
            } else if (child == right) {
                right(replacement);
            } else {
                throw new IllegalArgumentException("expression is not a direct child");
            }
        }

    }

    public static final class Predicate extends Expression {
        private final PredicateShape predicateShape;
        private final boolean negated;
        private Expression operand;
        private final List<Expression> values = new ArrayList<>();
        private final Query subquery;

        private Predicate(PredicateShape predicateShape, boolean negated, Expression operand,
                          List<Expression> values, Query subquery) {
            this.predicateShape = predicateShape;
            this.negated = negated;
            values.forEach(this::appendValue);
            this.subquery = subquery;
            setOperandInternal(operand);
        }

        @Override
        void validateShape() {
            operand.validateShape();
            if (subquery != null) {
                subquery.validateShape();
            }
            values.forEach(Expression::validateShape);
        }

        @Override
        boolean isShapeComplete() {
            return operand.isShapeComplete()
                    && (subquery == null || subquery.isShapeComplete())
                    && values.stream().allMatch(Expression::isShapeComplete);
        }

        public Expression operand() {
            return operand;
        }

        public String kind() {
            return switch (predicateShape) {
                case IN -> "IN";
                case BETWEEN -> "BETWEEN";
                case LIKE -> "LIKE";
                case IS_NULL -> "IS NULL";
                case COMPARISON -> throw new IllegalStateException(
                        "comparisons are represented by Binary expressions");
            };
        }

        public PredicateShape predicateShape() {
            return predicateShape;
        }

        public boolean negated() {
            return negated;
        }

        public List<Expression> values() {
            return List.copyOf(values);
        }

        /** Returns the query used directly as an IN or NOT IN operand, if present. */
        public Optional<Query> subquery() {
            return Optional.ofNullable(subquery);
        }

        public void addValue(Expression value) {
            requireMutableValues();
            requireCompletedShapeTransition(value);
            appendValue(value);
        }

        private void appendValue(Expression value) {
            values.add(swapChild(null, value));
        }

        public void setValue(int index, Expression value) {
            requireNoInSubqueryWithValues();
            if (index < 0 || index >= values.size()) {
                throw new IndexOutOfBoundsException(index);
            }
            requireCompletedShapeTransition(value);
            values.set(index, swapChild(values.get(index), value));
        }

        public Expression removeValue(int index) {
            requireMutableValues();
            if (values.size() == 1) {
                throw new IllegalArgumentException("IN value list must not be empty");
            }
            Expression value = values.remove(index);
            OwnershipPolicy.detach(value);
            return value;
        }

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
            requireCompletedShapeTransition(replacement);
            if (child == operand) {
                this.operand = swapChild(this.operand, replacement);
                return;
            }
            for (int index = 0; index < values.size(); index++) {
                if (values.get(index) == child) {
                    setValue(index, replacement);
                    return;
                }
            }
            throw new IllegalArgumentException("expression is not a direct child");
        }

        private void setOperandInternal(Expression operand) {
            this.operand = swapChild(null, operand);
        }

        private void requireMutableValues() {
            if (predicateShape != PredicateShape.IN) {
                throw new IllegalArgumentException("fixed-shape predicate values cannot change arity");
            }
            requireNoInSubqueryWithValues();
        }

        private void requireNoInSubqueryWithValues() {
            if (subquery != null) {
                throw new IllegalArgumentException(
                        "IN cannot combine a source query with values");
            }
        }

    }
}
