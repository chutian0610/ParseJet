package com.parsejet.sql.ast;

public sealed class Relation permits Table, DerivedTable, Join {
    Relation() {
    }

}
