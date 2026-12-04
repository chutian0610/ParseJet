package com.parsejet.sql;

public sealed interface ParseResult permits Ast, ParseError {
}
