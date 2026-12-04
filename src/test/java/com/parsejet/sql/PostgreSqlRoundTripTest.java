package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SelectStatement;
import org.junit.jupiter.api.Test;

class PostgreSqlRoundTripTest {

    @Test
    void parsesRewritesAndGeneratesMinimalSelect() {
        SqlParser parser = SqlParser.postgreSql18();
        Ast ast = (Ast) parser.parseSingle("SELECT user.id, status FROM user WHERE user.id = 42");
        ast.asSelectStatement().items().set(0, SelectItem.identifier("user", "account_id"));
        ast.asSelectStatement().where(Expression.comparison(
                Expression.identifier("user", "account_id"),
                "=",
                Expression.numericLiteral("7")
        ));

        assertEquals("SELECT user.account_id, status FROM user WHERE user.account_id = 7",
                SqlGenerator.generate(ast));
    }

    @Test
    void reportsOffsetForUnsupportedCreateTable() {
        SqlParser parser = SqlParser.postgreSql18();
        ParseError error = (ParseError) parser.parseSingle("CREATE TABLE example (id bigint);");

        assertEquals(0, error.offset());
        assertEquals("unsupported statement type", error.reason());
    }

    @Test
    void reportsOffsetForSyntaxError() {
        SqlParser parser = SqlParser.postgreSql18();
        ParseError error = (ParseError) parser.parseSingle("SELECT * FROM WHERE;");

        assertEquals(14, error.offset());
        assertEquals("expected identifier", error.reason());
        assertEquals(1, error.line().orElseThrow());
        assertEquals(15, error.column().orElseThrow());
    }

    @Test
    void calculatesLineAndColumnFromOffset() {
        SqlParser parser = SqlParser.postgreSql18();
        ParseError error = (ParseError) parser.parseSingle("SELECT\n* FROM WHERE;");

        assertEquals(14, error.offset());
        assertEquals(2, error.line().orElseThrow());
        assertEquals(8, error.column().orElseThrow());
    }

    @Test
    void replacesWhereChildThroughParent() {
        SqlParser parser = SqlParser.postgreSql18();
        Ast ast = (Ast) parser.parseSingle("SELECT status FROM user WHERE status = 42");
        Expression root = ast.asSelectStatement().where().orElseThrow();

        if (root instanceof Expression.BinaryExpression binary) {
            binary.right().replaceWith(Expression.numericLiteral("7"));
        }

        assertEquals("SELECT status FROM user WHERE status = 7",
                SqlGenerator.generate(ast));
    }

    @Test
    void preservesQuotedIdentifierLiteralOperatorAndClauses() {
        SqlParser parser = SqlParser.postgreSql18();
        Ast ast = (Ast) parser.parseSingle(
                "SELECT \"user\".account_id, status FROM \"user\" WHERE \"user\".account_id = 7");

        SelectStatement statement = ast.asSelectStatement();
        assertEquals("\"user\"", statement.tables().get(0));
        assertEquals("\"user\"", statement.items().get(0).qualifier().orElseThrow());
        assertEquals("\"user\".account_id = 7", statement.where().orElseThrow().generate());
    }

    @Test
    void rejectsExtraInputInSingleStatementEntry() {
        SqlParser parser = SqlParser.postgreSql18();
        ParseError error = (ParseError) parser.parseSingle("SELECT 1; SELECT 2;");

        assertEquals(10, error.offset());
        assertEquals("single statement parser rejects additional statements", error.reason());
    }

    @Test
    void rejectsInvalidExpression() {
        SqlParser parser = SqlParser.postgreSql18();
        ParseError error = (ParseError) parser.parseSingle("SELECT 1 WHERE = 2");

        assertEquals(15, error.offset());
        assertEquals("expected expression", error.reason());
    }
}
