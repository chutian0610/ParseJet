package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.DerivedTable;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.Join;
import com.parsejet.sql.ast.JoinKind;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SetOperation;
import org.junit.jupiter.api.Test;

class PostgreSqlQueryFamilyTest {

    @Test
    void parsesJoinsSubqueriesAggregatesOrderByAndLimit() {
        SqlParser parser = SqlParser.postgreSql18();
        Ast ast = (Ast) parser.parseSingle("""
                SELECT u.id, count(o.id) AS orders
                FROM users AS u
                JOIN orders o ON u.id = o.user_id
                WHERE u.status = 'active'
                GROUP BY u.id
                HAVING count(o.id) > 1
                ORDER BY orders DESC NULLS LAST
                LIMIT 10 OFFSET 5
                """);

        SelectBody body = selectBody(ast);
        assertEquals(JoinKind.INNER, ((Join) body.from().orElseThrow()).kind());
        assertEquals(1, body.groupBy().size());
        assertTrue(body.having().isPresent());
        assertEquals("SELECT u.id, count(o.id) AS orders FROM users AS u JOIN orders AS o"
                + " ON u.id = o.user_id WHERE u.status = 'active' GROUP BY u.id"
                + " HAVING count(o.id) > 1 ORDER BY orders DESC NULLS LAST LIMIT 10 OFFSET 5",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void parsesDerivedTableAndScalarSubquery() {
        SqlParser parser = SqlParser.postgreSql18();
        Ast ast = (Ast) parser.parseSingle("""
                SELECT totals.user_id, (SELECT max(amount) FROM payments) AS largest
                FROM (SELECT user_id, sum(amount) AS total FROM orders GROUP BY user_id) totals
                WHERE totals.total > (SELECT avg(total) FROM totals)
                """);

        SelectBody body = selectBody(ast);
        DerivedTable derived = (DerivedTable) body.from().orElseThrow();
        assertEquals("totals", derived.alias().orElseThrow());
        assertEquals("SELECT totals.user_id, (SELECT max(amount) FROM payments) AS largest"
                        + " FROM (SELECT user_id, sum(amount) AS total FROM orders"
                        + " GROUP BY user_id) AS totals"
                        + " WHERE totals.total > (SELECT avg(total) FROM totals)",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void parsesCteWindowAndRewritesProjection() {
        SqlParser parser = SqlParser.postgreSql18();
        Ast ast = (Ast) parser.parseSingle("""
                WITH monthly AS (
                  SELECT user_id, sum(amount) AS total
                  FROM payments
                  GROUP BY user_id
                )
                SELECT user_id, total, row_number() OVER (PARTITION BY user_id ORDER BY total DESC) rank
                FROM monthly
                """);

        Query query = ast.asSelectStatement().query();
        SelectBody body = selectBody(ast);
        assertEquals(1, ast.asSelectStatement().query().ctes().size());
        body.setItem(1, SelectItem.of(Expression.identifier(null, "ranking")));
        assertEquals("WITH monthly AS (SELECT user_id, sum(amount) AS total"
                + " FROM payments GROUP BY user_id)"
                + " SELECT user_id, ranking, row_number() OVER"
                + " (PARTITION BY user_id ORDER BY total DESC) AS rank FROM monthly",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void parsesSetOperationsWithPrecedenceAndDuplicates() {
        SqlParser parser = SqlParser.postgreSql18();
        Ast ast = (Ast) parser.parseSingle("""
                SELECT id FROM users
                UNION ALL
                SELECT user_id FROM admins
                EXCEPT
                SELECT id FROM archived_users
                """);

        SetOperation operation = (SetOperation) ast.asSelectStatement().query().body();
        assertEquals("EXCEPT", operation.operator());
        SetOperation union = (SetOperation) operation.left();
        assertEquals("UNION", union.operator());
        assertEquals("ALL", union.quantifier());
        assertEquals("SELECT id FROM users UNION ALL SELECT user_id FROM admins"
                + " EXCEPT SELECT id FROM archived_users",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void reportsPositionForUnsupportedConstruct() {
        SqlParser parser = SqlParser.postgreSql18();
        ParseError error = (ParseError) parser.parseSingle("SELECT id FROM example TABLESAMPLE BERNOULLI(10);");

        assertEquals(35, error.offset());
        assertEquals("unexpected token", error.reason());
        assertEquals(1, error.line().orElseThrow());
        assertEquals(36, error.column().orElseThrow());
    }

    @Test
    void reportsPositionForIncompleteExpression() {
        SqlParser parser = SqlParser.postgreSql18();
        ParseError error = (ParseError) parser.parseSingle("SELECT CASE WHEN THEN 1 END;");

        assertEquals(22, error.offset());
        assertEquals("expected THEN", error.reason());
    }

    private SelectBody selectBody(Ast ast) {
        return (SelectBody) ast.asSelectStatement().query().body();
    }
}
