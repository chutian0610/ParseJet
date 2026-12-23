package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.parsejet.sql.ast.DerivedTable;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.Join;
import com.parsejet.sql.ast.JoinKind;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SetOperation;
import org.junit.jupiter.api.Test;

class MySqlQueryFamilyTest {

    @Test
    void parsesJoinsAggregatesOrderLimitAndOffsetSyntax() {
        SqlParser parser = SqlParser.mySql84();
        Ast ast = (Ast) parser.parseSingle("""
                SELECT u.id, count(o.id) AS orders
                FROM users AS u
                JOIN orders o ON u.id = o.user_id
                WHERE u.status = 'active'
                GROUP BY u.id
                HAVING count(o.id) > 1
                ORDER BY orders DESC
                LIMIT 5, 10
                """);

        SelectBody body = selectBody(ast);
        assertEquals(JoinKind.INNER, ((Join) body.from().orElseThrow()).kind());
        assertEquals("10", assertInstanceOf(Expression.Literal.class,
                ast.asSelectStatement().query().limit().orElseThrow()).value());
        assertEquals(5, Integer.parseInt(assertInstanceOf(Expression.Literal.class,
                ast.asSelectStatement().query().offset().orElseThrow()).value()));
        assertEquals("SELECT u.id, count(o.id) AS orders FROM users AS u JOIN orders AS o"
                + " ON u.id = o.user_id WHERE u.status = 'active' GROUP BY u.id"
                + " HAVING count(o.id) > 1 ORDER BY orders DESC LIMIT 10 OFFSET 5",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void parsesCtesSubqueriesAndRepeatedNestedLists() {
        SqlParser parser = SqlParser.mySql84();
        Ast ast = (Ast) parser.parseSingle("""
                WITH monthly AS (
                  SELECT user_id, sum(amount) AS total
                  FROM payments
                  GROUP BY user_id
                ),
                ranked AS (
                  SELECT user_id, total, row_number() OVER (PARTITION BY user_id ORDER BY total DESC) rank
                  FROM monthly
                )
                SELECT totals.user_id, ranked.rank
                FROM (SELECT user_id, sum(amount) AS total FROM orders GROUP BY user_id) totals
                JOIN ranked ON totals.user_id = ranked.user_id
                WHERE totals.total > (SELECT avg(total) FROM totals)
                """);

        SelectBody body = selectBody(ast);
        assertEquals(2, ast.asSelectStatement().query().ctes().size());
        assertEquals("totals", ((DerivedTable) ((Join) body.from().orElseThrow()).left()).alias().orElseThrow());
        assertEquals("WITH monthly AS (SELECT user_id, sum(amount) AS total"
                + " FROM payments GROUP BY user_id), ranked AS (SELECT user_id, total,"
                + " row_number() OVER (PARTITION BY user_id ORDER BY total DESC) AS rank"
                + " FROM monthly) SELECT totals.user_id, ranked.rank"
                + " FROM (SELECT user_id, sum(amount) AS total FROM orders GROUP BY user_id) AS totals"
                + " JOIN ranked ON totals.user_id = ranked.user_id"
                + " WHERE totals.total > (SELECT avg(total) FROM totals)",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void parsesSetOperationsWithMySqlQuantifiers() {
        SqlParser parser = SqlParser.mySql84();
        Ast ast = (Ast) parser.parseSingle("""
                SELECT id FROM users
                UNION ALL
                SELECT user_id FROM admins
                EXCEPT DISTINCT
                SELECT id FROM archived_users
                """);

        SetOperation operation = (SetOperation) ast.asSelectStatement().query().body();
        assertEquals("EXCEPT", operation.operator());
        assertEquals("DISTINCT", operation.quantifier());
        assertEquals("SELECT id FROM users UNION ALL SELECT user_id FROM admins"
                + " EXCEPT DISTINCT SELECT id FROM archived_users",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void rejectsPostgreSqlQuotedIdentifierWithPosition() {
        SqlParser parser = SqlParser.mySql84();
        ParseError error = (ParseError) parser.parseSingle("SELECT \"pg\".identifier FROM example;");

        assertEquals(11, error.offset());
        assertEquals("unexpected token", error.reason());
        assertEquals(1, error.line().orElseThrow());
        assertEquals(12, error.column().orElseThrow());
    }

    @Test
    void rejectsInvalidExpressionWithPosition() {
        SqlParser parser = SqlParser.mySql84();
        ParseError error = (ParseError) parser.parseSingle("SELECT CASE WHEN THEN 1 END;");

        assertEquals(22, error.offset());
        assertEquals("expected THEN", error.reason());
    }

    private SelectBody selectBody(Ast ast) {
        return (SelectBody) ast.asSelectStatement().query().body();
    }
}
