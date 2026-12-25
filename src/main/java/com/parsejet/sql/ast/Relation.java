package com.parsejet.sql.ast;

public sealed class Relation permits Table, DerivedTable, Join {
    Relation() {
    }

    boolean isShapeComplete() {
        throw new IllegalStateException("unsupported relation shape");
    }
}
