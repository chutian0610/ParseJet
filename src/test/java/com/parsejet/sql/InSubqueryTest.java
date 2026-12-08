package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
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
                assertEquals(sql, SqlGenerator.generate(ast));
            }
        }
    }

    @Test
    void rejectsOnlyMySqlLimitOnTheDirectMembershipQuery() {
        String sql = "SELECT id FROM account WHERE id IN (SELECT id FROM lookup ORDER BY id LIMIT 1)";
        Ast postgres = assertInstanceOf(Ast.class, SqlParser.postgreSql18().parseSingle(sql));
        assertEquals(sql, SqlGenerator.generate(postgres));

        SqlParser mysql = SqlParser.mySql84();
        for (String mysqlSql : List.of(sql, sql.replace("id IN", "id NOT IN"))) {
            ParseError error = assertInstanceOf(ParseError.class, mysql.parseSingle(mysqlSql));
            assertEquals(mysqlSql.indexOf("LIMIT"), error.offset());
            assertEquals("LIMIT is not supported in MySQL IN subqueries", error.reason());
        }

        String nestedLimit = "SELECT id FROM account WHERE id IN "
                + "(SELECT id FROM (SELECT id FROM lookup LIMIT 1) AS limited)";
        Ast mysqlNested = assertInstanceOf(Ast.class, mysql.parseSingle(nestedLimit));
        assertEquals(nestedLimit, SqlGenerator.generate(mysqlNested));
    }

    @Test
    void exposesTheMembershipQueryForProjectionRewrites() {
        String prefix = "SELECT id FROM account WHERE id NOT IN ";
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(prefix + "(SELECT id FROM lookup)"));
            SelectBody queryBody = assertInstanceOf(SelectBody.class,
                    predicate(ast).subquery().orElseThrow().body());
            queryBody.items().set(0, SelectItem.of(Expression.identifier(null, "account_id")));

            String rewritten = SqlGenerator.generate(ast);
            assertEquals(prefix + "(SELECT account_id FROM lookup)", rewritten);
            Ast reparsed = assertInstanceOf(Ast.class, parser.parseSingle(rewritten));
            assertEquals("SELECT account_id FROM lookup", predicate(reparsed).subquery().orElseThrow().generate());
        }
    }

    @Test
    void preservesExistingExpressionLists() {
        String prefix = "SELECT id FROM account WHERE id IN ";
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            for (String list : List.of("(1, 2)", "('SELECT')", "(\"SELECT\")", "(WITH)",
                    "((SELECT id FROM lookup LIMIT 1))", "(1, (SELECT id FROM lookup))")) {
                String sql = prefix + list;
                Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(sql));
                assertTrue(predicate(ast).subquery().isEmpty(), sql);
                assertEquals(sql, SqlGenerator.generate(ast));
            }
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
