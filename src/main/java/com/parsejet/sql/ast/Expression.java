package com.parsejet.sql.ast;

import java.util.Optional;

public abstract class Expression {
    private Expression parent;

    public abstract String generate();

    public Optional<Expression> parent() {
        return Optional.ofNullable(parent);
    }

    public void replaceWith(Expression replacement) {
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
        return new Literal(value);
    }

    public static Expression stringLiteral(String value, QuoteStyle quote) {
        return new Literal(value, Literal.Style.STRING, quote);
    }

    public static Expression identifier(String qualifier, String name) {
        return new Identifier(qualifier, name);
    }

    public static Expression quotedIdentifier(String name, char quote) {
        return new Identifier(null, name, quote);
    }

    public static Expression comparison(Expression left, String operator, Expression right) {
        return new BinaryExpression(left, operator, right);
    }

    public static final class Literal extends Expression {
        private String value;
        private final Style style;
        private final QuoteStyle quote;

        private Literal(String value) {
            this(value, Style.NUMERIC, null);
        }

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
            this.value = value;
        }

        @Override
        public String generate() {
            return switch (style) {
                case NUMERIC -> value;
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
            STRING
        }
    }

    public enum QuoteStyle {
        SINGLE('\''),
        DOUBLE('"');

        private final char character;

        QuoteStyle(char character) {
            this.character = character;
        }

        char character() {
            return character;
        }
    }

    public static final class Identifier extends Expression {
        private final Character quote;
        private final String qualifier;
        private String name;

        private Identifier(String qualifier, String name) {
            this(qualifier, name, null);
        }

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
            this.name = name;
        }

        public java.util.Optional<Character> quote() {
            return java.util.Optional.ofNullable(quote);
        }

        @Override
        public String generate() {
            String quotedName = quote == null ? name : quote + name + quote;
            return qualifier == null ? quotedName : qualifier + "." + quotedName;
        }
    }

    public static final class BinaryExpression extends Expression {
        private Expression left;
        private String operator;
        private Expression right;

        private BinaryExpression(Expression left, String operator, Expression right) {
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
            return left.generate() + " " + operator + " " + right.generate();
        }
    }
}
