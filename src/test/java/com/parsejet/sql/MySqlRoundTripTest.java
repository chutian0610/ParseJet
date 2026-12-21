package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.SelectStatement;
import org.junit.jupiter.api.Test;

class MySqlRoundTripTest {

    @Test
    void parsesRewritesAndGeneratesMinimalSelect() {
        SqlParser parser = SqlParser.mySql84();
        Ast ast = (Ast) parser.parseSingle("SELECT `order`.id, status FROM `order` WHERE `order`.id = 42");
        SelectBody body = (SelectBody) ast.asSelectStatement().query().body();
        body.items().set(0, SelectItem.of(Expression.identifier("`order`", "account_id")));
        body.where(Expression.binary(
                Expression.identifier("`order`", "account_id"),
                "=",
                Expression.numericLiteral("7")
        ));

        assertEquals("SELECT `order`.account_id, status FROM `order` WHERE `order`.account_id = 7",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void preservesBackticksStringsEscapesAndOperator() {
        SqlParser parser = SqlParser.mySql84();
        Ast ast = (Ast) parser.parseSingle(
                "SELECT `order`.name, status FROM `order` WHERE `order`.name = \"it's O'Neill\\\\t\"");

        SelectStatement statement = ast.asSelectStatement();
        SelectBody selectBody = (SelectBody) statement.query().body();
        Table table = (Table) selectBody.from().orElseThrow();
        assertEquals("`order`", table.name());
        Expression where = selectBody.items().get(0).expression();
        assertEquals("`order`", ((Expression.Identifier) where).qualifier().orElseThrow());
        assertEquals("`order`.name = \"it's O'Neill\\\\t\"",
                TestResultFactory.expression(selectBody.where().orElseThrow()));
    }

    @Test
    void rejectsPostgreSqlQuotedIdentifier() {
        SqlParser parser = SqlParser.mySql84();
        ParseError error = (ParseError) parser.parseSingle("SELECT \"user\".account_id FROM example");

        assertEquals(13, error.offset());
        assertEquals("unexpected token", error.reason());
    }
}
