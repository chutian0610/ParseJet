package com.parsejet.sql.ast;

public sealed class QueryBody permits SelectBody, SetOperation {
    QueryBody() {
    }

    boolean isShapeComplete() {
        return false;
    }

    void validateShape() {
        throw new IllegalStateException("unsupported query body shape");
    }
}
