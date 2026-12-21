package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SetOperation;
import java.util.List;
import org.junit.jupiter.api.Test;

class InSubqueryTest {
    @Test
    void roundTripsMembershipSubqueriesInSelectAndDml() {
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            for (String sql : List.of(
                    "SELECT id FROM account WHERE id IN (SELECT id FROM lookup) AND active = 1",
                    "INSERT INTO audit (id) SELECT id FROM account WHERE id IN (SELECT id FROM lookup)",
                    "UPDATE account SET active = 0 WHERE id NOT IN "
                            + "(SELECT id FROM lookup WHERE lookup.id = account.id)",
                    "DELETE FROM account WHERE id NOT IN (SELECT id FROM lookup)")) {
                Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(sql));
                assertEquals(sql, TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
            }
        }
    }

    @Test
    void preservesCtesInMembershipSubqueries() {
        String cte = "WITH c AS (SELECT 1 AS id) ";
        String sql = "SELECT id FROM account WHERE id IN (" + cte + "SELECT id FROM c UNION ALL SELECT 2)";
        String delete = "DELETE FROM account WHERE id NOT IN (" + cte + "SELECT id FROM c)";
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(sql));
            assertEquals(sql, TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
            Query subquery = predicate(ast).subquery().orElseThrow();
            assertEquals("c", subquery.ctes().get(0).name());
            SetOperation set = assertInstanceOf(SetOperation.class, subquery.body());
            SelectBody left = assertInstanceOf(SelectBody.class, set.left());
            left.items().set(0, SelectItem.of(Expression.numericLiteral("3")));

            String rewritten = TestResultFactory.generatedSql(SqlGenerator.generate(ast));
            assertEquals("SELECT id FROM account WHERE id IN (" + cte + "SELECT 3 FROM c UNION ALL SELECT 2)",
                    rewritten);
            Ast reparsed = assertInstanceOf(Ast.class, parser.parseSingle(rewritten));
            assertEquals(rewritten, TestResultFactory.generatedSql(SqlGenerator.generate(reparsed)));

            Ast dml = assertInstanceOf(Ast.class, parser.parseSingle(delete));
            assertEquals(delete, TestResultFactory.generatedSql(SqlGenerator.generate(dml)));
        }
    }

    @Test
    void rejectsOnlyMySqlLimitOnTheDirectMembershipQuery() {
        SqlParser postgres = SqlParser.postgreSql18();
        SqlParser mysql = SqlParser.mySql84();
        for (String subquery : List.of("SELECT id FROM lookup",
                "WITH c AS (SELECT id FROM lookup) SELECT id FROM c")) {
            String sql = "SELECT id FROM account WHERE id IN (" + subquery + " ORDER BY id LIMIT 1)";
            Ast ast = assertInstanceOf(Ast.class, postgres.parseSingle(sql));
            assertEquals(sql, TestResultFactory.generatedSql(SqlGenerator.generate(ast)));

            for (String mysqlSql : List.of(sql, sql.replace("id IN", "id NOT IN"))) {
                ParseError error = assertInstanceOf(ParseError.class, mysql.parseSingle(mysqlSql));
                assertEquals(mysqlSql.indexOf("LIMIT"), error.offset());
                assertEquals("LIMIT is not supported in MySQL IN subqueries", error.reason());
            }
        }

        String nestedLimit = "SELECT id FROM account WHERE id IN "
                + "(SELECT id FROM (SELECT id FROM lookup LIMIT 1) AS limited)";
        Ast mysqlNested = assertInstanceOf(Ast.class, mysql.parseSingle(nestedLimit));
        assertEquals(nestedLimit, TestResultFactory.generatedSql(SqlGenerator.generate(mysqlNested)));
    }

    @Test
    void exposesTheMembershipQueryForProjectionRewrites() {
        String prefix = "SELECT id FROM account WHERE id NOT IN ";
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(prefix + "(SELECT id FROM lookup)"));
            SelectBody queryBody = assertInstanceOf(SelectBody.class,
                    predicate(ast).subquery().orElseThrow().body());
            queryBody.items().set(0, SelectItem.of(Expression.identifier(null, "account_id")));

            String rewritten = TestResultFactory.generatedSql(SqlGenerator.generate(ast));
            assertEquals(prefix + "(SELECT account_id FROM lookup)", rewritten);
            Ast reparsed = assertInstanceOf(Ast.class, parser.parseSingle(rewritten));
            assertEquals("SELECT account_id FROM lookup",
                    TestResultFactory.query(predicate(reparsed).subquery().orElseThrow()));
        }
    }

    @Test
    void preservesExistingExpressionLists() {
        String prefix = "SELECT id FROM account WHERE id IN ";
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            for (String list : List.of("(1, 2)", "('SELECT')", "(\"SELECT\")", "('WITH')", "(\"WITH\")",
                    "((SELECT id FROM lookup LIMIT 1))", "(1, (SELECT id FROM lookup))")) {
                String sql = prefix + list;
                Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(sql));
                assertTrue(predicate(ast).subquery().isEmpty(), sql);
                assertEquals(sql, TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
            }
        }
    }

    @Test
    void reportsMissingCteNameAfterWith() {
        String prefix = "SELECT id FROM account WHERE id IN (WITH";
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            ParseError error = assertInstanceOf(ParseError.class, parser.parseSingle(prefix + ")"));
            assertEquals(prefix.length(), error.offset());
            assertEquals("expected identifier", error.reason());
        }
    }

    @Test
    void reportsMissingProjectionAndClosingParenthesis() {
        String prefix = "SELECT id FROM account WHERE id IN (SELECT";
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            ParseError projection = assertInstanceOf(ParseError.class, parser.parseSingle(prefix + ")"));
            assertEquals(prefix.length(), projection.offset());
            assertEquals("expected expression", projection.reason());

            String unclosed = prefix + " id FROM lookup";
            ParseError closingParenthesis = assertInstanceOf(ParseError.class, parser.parseSingle(unclosed));
            assertEquals(unclosed.length(), closingParenthesis.offset());
            assertEquals("expected ) after IN subquery", closingParenthesis.reason());
        }
    }

    private static Expression.Predicate predicate(Ast ast) {
        SelectBody body = assertInstanceOf(SelectBody.class, ast.asSelectStatement().query().body());
        return assertInstanceOf(Expression.Predicate.class, body.where().orElseThrow());
    }
}
