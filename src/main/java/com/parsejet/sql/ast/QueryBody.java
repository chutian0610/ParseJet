package com.parsejet.sql.ast;

public sealed class QueryBody permits SelectBody, SetOperation {
    QueryBody() {
    }

}
