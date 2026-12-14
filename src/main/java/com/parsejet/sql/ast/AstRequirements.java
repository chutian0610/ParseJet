package com.parsejet.sql.ast;

import java.util.List;
import java.util.Objects;

final class AstRequirements {
    private AstRequirements() {
    }

    static <T> T required(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        return value;
    }

    static <T> List<T> requiredList(List<T> values, String name) {
        required(values, name);
        if (values.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException(name + " must not contain null");
        }
        return values;
    }
}
