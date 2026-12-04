package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SelectStatement;
import org.junit.jupiter.api.Test;

class MySqlRoundTripTest {

    @Test
    void parsesRewritesAndGeneratesMinimalSelect() {
        SqlParser parser = SqlParser.mySql84();
        Ast ast = (Ast) parser.parseSingle("SELECT `order`.id, status FROM `order` WHERE `order`.id = 42");
        ast.asSelectStatement().items().set(0, SelectItem.identifier("`order`", "account_id"));
        ast.asSelectStatement().where(Expression.comparison(
                Expression.identifier("`order`", "account_id"),
                "=",
                Expression.numericLiteral("7")
        ));

        assertEquals("SELECT `order`.account_id, status FROM `order` WHERE `order`.account_id = 7",
                SqlGenerator.generate(ast));
    }

    @Test
    void preservesBackticksStringsEscapesAndOperator() {
        SqlParser parser = SqlParser.mySql84();
        Ast ast = (Ast) parser.parseSingle(
                "SELECT `order`.name, status FROM `order` WHERE `order`.name = \"it's O'Neill\\\\t\"");

        SelectStatement statement = ast.asSelectStatement();
        assertEquals("`order`", statement.tables().get(0));
        assertEquals("`order`", statement.items().get(0).qualifier().orElseThrow());
        assertEquals("`order`.name = \"it's O'Neill\\\\t\"",
                statement.where().orElseThrow().generate());
    }

    @Test
    void rejectsPostgreSqlQuotedIdentifier() {
        SqlParser parser = SqlParser.mySql84();
        ParseError error = (ParseError) parser.parseSingle("SELECT \"user\".account_id FROM example");

        assertEquals(7, error.offset());
        assertEquals("expected identifier", error.reason());
    }
}
