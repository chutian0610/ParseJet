package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.Table;
import org.junit.jupiter.api.Test;

class PostgreSqlRoundTripTest {

    @Test
    void parsesRewritesAndGeneratesMinimalSelect() {
        SqlParser parser = SqlParser.postgreSql18();
        Ast ast = (Ast) parser.parseSingle("SELECT user.id, status FROM user WHERE user.id = 42");
        SelectBody body = (SelectBody) ast.asSelectStatement().query().body();
        body.items().set(0, SelectItem.of(Expression.identifier("user", "account_id")));
        body.where(Expression.binary(
                Expression.identifier("user", "account_id"),
                "=",
                Expression.numericLiteral("7")
        ));

        assertEquals("SELECT user.account_id, status FROM user WHERE user.account_id = 7",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void reportsOffsetForUnsupportedCreateTable() {
        SqlParser parser = SqlParser.postgreSql18();
        ParseError error = (ParseError) parser.parseSingle("CREATE TABLE example (id bigint);");

        assertEquals(ParseErrorKind.UNSUPPORTED_STATEMENT, error.kind());
        assertEquals(0, error.offset());
        assertEquals("DDL statements are not supported by the strict core", error.reason());
        assertEquals(Optional.of(UnsupportedStatementFamily.DDL), error.unsupportedFamily());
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
        Expression root = ((SelectBody) ast.asSelectStatement().query().body()).where().orElseThrow();

        if (root instanceof Expression.Binary binary) {
            binary.right().replaceWith(Expression.numericLiteral("7"));
        }

        assertEquals("SELECT status FROM user WHERE status = 7",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void preservesQuotedIdentifierLiteralOperatorAndClauses() {
        SqlParser parser = SqlParser.postgreSql18();
        Ast ast = (Ast) parser.parseSingle(
                "SELECT \"user\".account_id, status FROM \"user\" WHERE \"user\".account_id = 7");

        SelectStatement statement = ast.asSelectStatement();
        SelectBody selectBody = (SelectBody) statement.query().body();
        Table table = (Table) selectBody.from().orElseThrow();
        assertEquals("\"user\"", table.name());
        Expression where = selectBody.items().get(0).expression();
        assertEquals("\"user\"", ((Expression.Identifier) where).qualifier().orElseThrow());
        assertEquals("\"user\".account_id = 7",
                TestResultFactory.expression(selectBody.where().orElseThrow()));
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
