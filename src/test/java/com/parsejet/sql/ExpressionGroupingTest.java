package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectBody;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExpressionGroupingTest {
    @Test
    void preservesArithmeticPrecedenceAndAssociativity() {
        for (SqlParser parser : parsers()) {
            for (String sql : List.of(
                    "SELECT 5 * (1 - 2)",
                    "SELECT (5 + 1) * 2",
                    "SELECT 8 / (4 * 2)",
                    "SELECT 5 - (1 - 2)",
                    "SELECT -(5 + 1)",
                    "SELECT -(-5)",
                    "SELECT -5 + 2",
                    "SELECT 1 + 2 * 3",
                    "SELECT 8 / 4 / 2")) {
                assertRoundTrip(parser, sql, sql);
            }
        }
    }

    @Test
    void keepsParenthesesAroundGroupedBooleanAndPredicateOperands() {
        for (SqlParser parser : parsers()) {
            for (String sql : List.of(
                    "SELECT x FROM t WHERE (a OR b) AND c",
                    "SELECT x FROM t WHERE NOT (a AND b)",
                    "SELECT x FROM t WHERE NOT a AND b",
                    "SELECT x FROM t WHERE (x = 1) IN (true, false)",
                    "SELECT x FROM t WHERE flag BETWEEN (x = 1) AND (x = 2)",
                    "SELECT x FROM t WHERE x NOT IN (1, 2) AND x < 5")) {
                assertRoundTrip(parser, sql, sql);
            }
        }
    }

    @Test
    void honorsDialectPrecedenceForMixedOperators() {
        String pipes = "SELECT a || b AND c";
        assertRoundTrip(SqlParser.postgreSql18(), pipes, "SELECT (a || b) AND c");
        assertRoundTrip(SqlParser.mySql84(), pipes, "SELECT a || (b AND c)");

        assertRoundTrip(SqlParser.postgreSql18(), "SELECT a = b IN (1)", "SELECT a = (b IN (1))");
        assertRoundTrip(SqlParser.mySql84(), "SELECT a = b IN (1)", "SELECT (a = b) IN (1)");
        assertRoundTrip(SqlParser.mySql84(), "SELECT flag BETWEEN x = 1 AND x = 2",
                "SELECT flag BETWEEN (x = 1) AND (x = 2)");
    }

    @Test
    void generatesGroupingIntroducedByAnAstRewrite() {
        for (SqlParser parser : parsers()) {
            Ast ast = assertInstanceOf(Ast.class, parser.parseSingle("SELECT 5 * 9"));
            SelectBody select = assertInstanceOf(SelectBody.class, ast.asSelectStatement().query().body());
            Expression.Binary product = assertInstanceOf(Expression.Binary.class, select.items().get(0).expression());
            product.right().replaceWith(Expression.binary(
                    Expression.numericLiteral("1"), "-", Expression.numericLiteral("2")));

            String rewritten = TestResultFactory.generatedSql(SqlGenerator.generate(ast));
            assertEquals("SELECT 5 * (1 - 2)", rewritten);
            assertRoundTrip(parser, rewritten, rewritten);
        }
    }

    @Test
    void keepsNegatedSignedLiteralIntroducedByAnAstRewrite() {
        for (SqlParser parser : parsers()) {
            Ast ast = assertInstanceOf(Ast.class, parser.parseSingle("SELECT -9"));
            SelectBody select = assertInstanceOf(SelectBody.class, ast.asSelectStatement().query().body());
            Expression.Unary negation = assertInstanceOf(Expression.Unary.class, select.items().get(0).expression());
            negation.operand().replaceWith(Expression.numericLiteral("-5"));

            String rewritten = TestResultFactory.generatedSql(SqlGenerator.generate(ast));
            assertEquals("SELECT -(-5)", rewritten);
            assertRoundTrip(parser, rewritten, rewritten);
        }
    }

    private static List<SqlParser> parsers() {
        return List.of(SqlParser.postgreSql18(), SqlParser.mySql84());
    }

    private static void assertRoundTrip(SqlParser parser, String input, String expected) {
        Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(input));
        String generated = TestResultFactory.generatedSql(SqlGenerator.generate(ast));
        assertEquals(expected, generated);
        Ast reparsed = assertInstanceOf(Ast.class, parser.parseSingle(generated));
        assertEquals(generated, TestResultFactory.generatedSql(SqlGenerator.generate(reparsed)));
    }
}
