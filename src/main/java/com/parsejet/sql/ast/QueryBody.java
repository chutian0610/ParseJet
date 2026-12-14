package com.parsejet.sql.ast;

public abstract class QueryBody {
    QueryBody() {
    }

    public abstract String generate();
}
