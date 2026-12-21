package com.parsejet.sql;

import com.parsejet.sql.SqlLexer.Lexer;

final class ParserCore {
    private final ParserCursor cursor;
    private final StatementGrammar statements;

    ParserCore(Lexer lexer, Dialect dialect, int maxNestingDepth) {
        this.cursor = new ParserCursor(lexer, dialect, maxNestingDepth);
        ExpressionGrammar expressions = new ExpressionGrammar(cursor);
        QueryGrammar queries = new QueryGrammar(cursor, expressions);
        expressions.linkQuerySubparser(queries::parseQuery);
        this.statements = new StatementGrammar(cursor, queries, expressions);
    }

    ParserCursor cursor() {
        return cursor;
    }

    StatementGrammar statements() {
        return statements;
    }
}
