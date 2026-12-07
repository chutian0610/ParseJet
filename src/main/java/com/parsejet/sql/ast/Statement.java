package com.parsejet.sql.ast;

public sealed interface Statement permits SelectStatement, InsertStatement, UpdateStatement, DeleteStatement {
    String generate();
}
