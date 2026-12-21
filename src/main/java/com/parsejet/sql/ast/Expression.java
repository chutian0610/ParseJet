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

    public Optional<Expression> parent() {
        return Optional.ofNullable(parent);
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

    protected void attach(Expression parent) {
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
        return new Case(operand, whenClauses, defaultValue);
    }

    public static Expression subquery(Query query) {
        required(query, "query");
        return new Subquery(query);
    }

    public static Expression in(Expression operand, List<Expression> values, boolean negated) {
        required(operand, "operand");
        requiredList(values, "values");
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

    private static void detachChild(Expression child) {
        if (child != null) {
            child.attach(null);
        }
    }

    private static Expression adoptChild(Expression replacement) {
        required(replacement, "replacement");
        if (replacement.parent().isPresent()) {
            throw new IllegalArgumentException("expression already has a parent");
        }
        return replacement;
    }

    protected Expression swapChild(Expression current, Expression replacement) {
        required(replacement, "replacement");
        adoptChild(replacement);
        detachChild(current);
        replacement.attach(this);
        return replacement;
    }

    protected Expression swapNullableChild(Expression current, Expression replacement) {
        if (replacement == null) {
            detachChild(current);
            return null;
        }
        return swapChild(current, replacement);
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
            arguments.forEach(this::addArgument);
            this.window = window;
            if (window != null) {
                window.adoptBy(this);
            }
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
            arguments.add(swapChild(null, argument));
        }

        public void setArgument(int index, Expression argument) {
            if (index < 0 || index >= arguments.size()) {
                throw new IndexOutOfBoundsException(index);
            }
            arguments.set(index, swapChild(arguments.get(index), argument));
        }

        public Expression removeArgument(int index) {
            Expression argument = arguments.remove(index);
            argument.attach(null);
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

        public Expression operand() {
            return operand;
        }

        public String typeName() {
            return typeName;
        }

        public void operand(Expression operand) {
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
            whenClauses.forEach(this::addWhenClause);
            setDefaultValue(defaultValue);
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
            setOperand(operand);
        }

        public void defaultValue(Expression defaultValue) {
            setDefaultValue(defaultValue);
        }

        public void addWhenClause(WhenClause whenClause) {
            required(whenClause, "whenClause");
            whenClause = adoptWhenClause(whenClause);
            whenClause.condition().attach(this);
            whenClause.result().attach(this);
            whenClauses.add(whenClause);
        }

        public void setWhenClause(int index, WhenClause whenClause) {
            if (index < 0 || index >= whenClauses.size()) {
                throw new IndexOutOfBoundsException(index);
            }
            required(whenClause, "whenClause");
            whenClause = adoptWhenClause(whenClause);
            WhenClause oldClause = whenClauses.set(index, whenClause);
            detachChild(oldClause.condition());
            detachChild(oldClause.result());
            whenClause.condition().attach(this);
            whenClause.result().attach(this);
        }

        public void setWhenCondition(int index, Expression condition) {
            checkWhenClauseIndex(index);
            condition = adoptChild(condition);
            WhenClause oldClause = whenClauses.get(index);
            detachChild(oldClause.condition());
            detachChild(oldClause.result());
            setWhenClause(index, new WhenClause(condition, oldClause.result()));
        }

        public void setWhenResult(int index, Expression result) {
            checkWhenClauseIndex(index);
            result = adoptChild(result);
            WhenClause oldClause = whenClauses.get(index);
            detachChild(oldClause.condition());
            detachChild(oldClause.result());
            setWhenClause(index, new WhenClause(oldClause.condition(), result));
        }

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
            if (operand == child) {
                setOperand(replacement);
                return;
            }
            if (defaultValue == child) {
                setDefaultValue(replacement);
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

        private WhenClause adoptWhenClause(WhenClause whenClause) {
            adoptChild(whenClause.condition());
            adoptChild(whenClause.result());
            return whenClause;
        }

    }

    public static final class Subquery extends Expression {
        private final Query query;

        private Subquery(Query query) {
            this.query = query;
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

        public String operator() {
            return operator;
        }

        public Expression operand() {
            return operand;
        }

        public void operand(Expression operand) {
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

    public static final class Binary extends Expression {
        private Expression left;
        private final String operator;
        private Expression right;

        private Binary(Expression left, String operator, Expression right) {
            this.left = swapChild(null, left);
            this.operator = operator;
            this.right = swapChild(null, right);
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
            this.left = swapChild(this.left, left);
        }

        public void right(Expression right) {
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
            appendValue(value);
        }

        private void appendValue(Expression value) {
            values.add(swapChild(null, value));
        }

        public void setValue(int index, Expression value) {
            if (index < 0 || index >= values.size()) {
                throw new IndexOutOfBoundsException(index);
            }
            values.set(index, swapChild(values.get(index), value));
        }

        public Expression removeValue(int index) {
            requireMutableValues();
            Expression value = values.remove(index);
            value.attach(null);
            return value;
        }

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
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
        }

    }
}
