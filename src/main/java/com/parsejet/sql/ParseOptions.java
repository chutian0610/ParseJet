package com.parsejet.sql;

import java.util.Objects;

public final class ParseOptions {
    private static final int MAXIMUM_INPUT_LENGTH = 1_000_000;
    private static final int MAXIMUM_NESTING_DEPTH = 100;
    private static final int MAXIMUM_STATEMENTS = 1_000;

    private final int maxInputLength;
    private final int maxNestingDepth;
    private final int maxStatements;

    private ParseOptions(Builder builder) {
        this.maxInputLength = builder.maxInputLength;
        this.maxNestingDepth = builder.maxNestingDepth;
        this.maxStatements = builder.maxStatements;
    }

    public static Builder builder() {
        return new Builder();
    }

    public int maxInputLength() {
        return maxInputLength;
    }

    public int maxNestingDepth() {
        return maxNestingDepth;
    }

    public int maxStatements() {
        return maxStatements;
    }

    public static final class Builder {
        private int maxInputLength = 1_000_000;
        private int maxNestingDepth = 100;
        private int maxStatements = 64;

        private Builder() {
        }

        public Builder maxInputLength(int value) {
            requireInclusiveRange("maxInputLength", value, 1, MAXIMUM_INPUT_LENGTH);
            this.maxInputLength = value;
            return this;
        }

        public Builder maxNestingDepth(int value) {
            requireInclusiveRange("maxNestingDepth", value, 1, MAXIMUM_NESTING_DEPTH);
            this.maxNestingDepth = value;
            return this;
        }

        public Builder maxStatements(int value) {
            requireInclusiveRange("maxStatements", value, 1, MAXIMUM_STATEMENTS);
            this.maxStatements = value;
            return this;
        }

        public ParseOptions build() {
            return new ParseOptions(this);
        }

        private static void requireInclusiveRange(String name, int value, int minimum, int maximum) {
            Objects.requireNonNull(name);
            if (value < minimum || value > maximum) {
                throw new IllegalArgumentException(name + " must be between " + minimum + " and " + maximum);
            }
        }
    }
}
