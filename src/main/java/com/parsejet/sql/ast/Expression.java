package com.parsejet.sql.ast;

import com.parsejet.sql.ExpressionPrecedence;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public abstract class Expression {
    private Expression parent;

    Expression() {
    }

    public abstract String generate();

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

    ExpressionPrecedence precedence() {
        if (this instanceof Binary binary) {
            return ExpressionPrecedence.forBinaryOperator(binary.operator);
        }
        if (this instanceof Unary unary) {
            return ExpressionPrecedence.forUnaryOperator(unary.operator);
        }
        if (this instanceof Predicate) {
            return ExpressionPrecedence.PREDICATE;
        }
        return ExpressionPrecedence.PRIMARY;
    }

    static String join(List<Expression> expressions) {
        return String.join(", ", expressions.stream().map(Expression::renderArgument).toList());
    }

    private String renderArgument() {
        return isStar() ? "*" : generate();
    }

    private static String renderOperand(Expression operand, ExpressionPrecedence parent, boolean groupEqual) {
        String sql = operand.generate();
        ExpressionPrecedence child = operand.precedence();
        if (child == ExpressionPrecedence.PRIMARY) {
            return sql;
        }
        if (child.groupsForRender(parent, groupEqual)) {
            return "(" + sql + ")";
        }
        return sql;
    }

    protected boolean isStar() {
        return false;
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
    }

    private static <T> T required(T value, String name) {
        return AstRequirements.required(value, name);
    }

    private static <T> List<T> requiredList(List<T> values, String name) {
        return AstRequirements.requiredList(values, name);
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

        @Override
        public String generate() {
            return switch (style) {
                case NUMERIC, BOOLEAN, NULL -> value;
                case STRING -> quote == null
                        ? value
                        : quote.character + escape(value, quote) + quote.character;
            };
        }

        private String escape(String value, QuoteStyle quote) {
            return switch (quote) {
                case SINGLE -> value.replace("\\", "\\\\").replace("'", "\\'");
                case DOUBLE -> value.replace("\\", "\\\\").replace("\"", "\\\"");
            };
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

        @Override
        public String generate() {
            return lexicalForm;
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

        @Override
        protected boolean isStar() {
            return "*".equals(name);
        }

        @Override
        public String generate() {
            String quotedName = quote == null ? name : quote + name + quote;
            return qualifier == null ? quotedName : qualifier + "." + quotedName;
        }
    }

    public static final class Function extends Expression {
        private final String name;
        private final List<Expression> arguments;
        private final WindowSpecification window;

        private Function(String name, List<Expression> arguments, WindowSpecification window) {
            this.name = name;
            this.arguments = arguments;
            this.window = window;
        }

        public String name() {
            return name;
        }

        public List<Expression> arguments() {
            return arguments;
        }

        public Optional<WindowSpecification> window() {
            return Optional.ofNullable(window);
        }

        @Override
        public String generate() {
            String sql = name + "(" + join(arguments) + ")";
            if (window != null) {
                sql += " OVER " + WindowText.render(window);
            }
            return sql;
        }
    }

    public static final class Cast extends Expression {
        private Expression operand;
        private final String typeName;

        private Cast(Expression operand, String typeName) {
            this.operand = operand;
            this.typeName = typeName;
        }

        public Expression operand() {
            return operand;
        }

        public String typeName() {
            return typeName;
        }

        public void operand(Expression operand) {
            required(operand, "operand");
            this.operand = operand;
        }

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
            if (child == operand) {
                operand = replacement;
                replacement.attach(this);
            } else {
                throw new IllegalArgumentException("expression is not a direct child");
            }
        }

        @Override
        public String generate() {
            return "CAST(" + operand.generate() + " AS " + typeName + ")";
        }
    }

    public static final class Case extends Expression {
        private Expression operand;
        private final List<WhenClause> whenClauses;
        private Expression defaultValue;

        private Case(Expression operand, List<WhenClause> whenClauses, Expression defaultValue) {
            this.operand = operand;
            this.whenClauses = whenClauses;
            this.defaultValue = defaultValue;
        }

        public Optional<Expression> operand() {
            return Optional.ofNullable(operand);
        }

        public List<WhenClause> whenClauses() {
            return whenClauses;
        }

        public Optional<Expression> defaultValue() {
            return Optional.ofNullable(defaultValue);
        }

        public void operand(Expression operand) {
            this.operand = operand;
        }

        public void defaultValue(Expression defaultValue) {
            this.defaultValue = defaultValue;
        }

        @Override
        public String generate() {
            StringBuilder sql = new StringBuilder("CASE ");
            if (operand != null) {
                sql.append(operand.generate()).append(" ");
            }
            for (WhenClause clause : whenClauses) {
                sql.append("WHEN ").append(clause.condition().generate())
                        .append(" THEN ").append(clause.result().generate()).append(" ");
            }
            if (defaultValue != null) {
                sql.append("ELSE ").append(defaultValue.generate()).append(" ");
            }
            return sql.append("END").toString();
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

        @Override
        public String generate() {
            return "(" + query.generate() + ")";
        }
    }

    public static final class Unary extends Expression {
        private final String operator;
        private Expression operand;

        private Unary(String operator, Expression operand) {
            this.operator = operator;
            this.operand = operand;
            operand.attach(this);
        }

        public String operator() {
            return operator;
        }

        public Expression operand() {
            return operand;
        }

        public void operand(Expression operand) {
        required(operand, "operand");
            this.operand = operand;
            operand.attach(this);
        }

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
            if (child == operand) {
                operand = replacement;
                replacement.attach(this);
            } else {
                throw new IllegalArgumentException("expression is not a direct child");
            }
        }

        @Override
        public String generate() {
            ExpressionPrecedence precedence = precedence();
            if (precedence == ExpressionPrecedence.NOT) {
                return operator + " " + renderOperand(operand, precedence, false);
            }
            String sql = renderOperand(operand, precedence, true);
            if (operator.equals("-") && sql.startsWith("-")) {
                return "-(" + sql + ")";
            }
            return operator + sql;
        }
    }

    public static final class Binary extends Expression {
        private Expression left;
        private final String operator;
        private Expression right;

        private Binary(Expression left, String operator, Expression right) {
            this.left = left;
            this.operator = operator;
            this.right = right;
            left.attach(this);
            right.attach(this);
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
        required(left, "left");
            this.left = left;
            left.attach(this);
        }

        public void right(Expression right) {
        required(right, "right");
            this.right = right;
            right.attach(this);
        }

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
            if (child == left) {
                left = replacement;
                replacement.attach(this);
            } else if (child == right) {
                right = replacement;
                replacement.attach(this);
            } else {
                throw new IllegalArgumentException("expression is not a direct child");
            }
        }

        @Override
        public String generate() {
            ExpressionPrecedence precedence = precedence();
            return renderOperand(left, precedence, false) + " " + operator + " "
                    + renderOperand(right, precedence, true);
        }
    }

    public static final class Predicate extends Expression {
        private final PredicateShape predicateShape;
        private final boolean negated;
        private Expression operand;
        private final List<Expression> values;
        private final Query subquery;

        private Predicate(PredicateShape predicateShape, boolean negated, Expression operand,
                          List<Expression> values, Query subquery) {
            this.predicateShape = predicateShape;
            this.negated = negated;
            this.operand = operand;
            this.values = values;
            this.subquery = subquery;
            operand.attach(this);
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

        @Override
        protected void replaceChild(Expression child, Expression replacement) {
            if (child != operand) {
                throw new IllegalArgumentException("expression is not a direct child");
            }
            required(replacement, "replacement");
            operand.attach(null);
            operand = replacement;
            operand.attach(this);
        }

        @Override
        public String generate() {
            String left = renderOperand(operand, ExpressionPrecedence.PREDICATE, false);
            String not = negated ? " NOT" : "";
            return switch (predicateShape) {
                case IN -> left + not + " IN ("
                        + (subquery == null ? join(values) : subquery.generate()) + ")";
                case BETWEEN -> left + not + " BETWEEN "
                        + renderOperand(values.get(0), ExpressionPrecedence.PREDICATE, false)
                        + " AND " + renderOperand(values.get(1), ExpressionPrecedence.PREDICATE, false);
                case LIKE -> left + not + " LIKE "
                        + renderOperand(values.get(0), ExpressionPrecedence.PREDICATE, false);
                case IS_NULL -> left + " IS " + (negated ? "NOT NULL" : "NULL");
                case COMPARISON -> throw new IllegalStateException(
                        "comparisons are represented by Binary expressions");
            };
        }
    }
}
