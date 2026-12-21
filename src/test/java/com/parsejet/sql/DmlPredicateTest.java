package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.UpdateStatement;
import java.util.List;
import org.junit.jupiter.api.Test;

class DmlPredicateTest {
    @Test
    void preservesUnicodePredicateDispatch() {
        Ast ast = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("SELECT x FROM t WHERE x \u0130N 'a'"));

        assertEquals("SELECT x FROM t WHERE x LIKE 'a'",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void generatesParsedDmlWithItsOwnDialect() {
        String sql = "UPDATE account SET id = 7 LIMIT 1";
        Ast parsed = assertInstanceOf(Ast.class, SqlParser.mySql84().parseSingle(sql));

        assertEquals(sql, TestResultFactory.generatedSql(SqlGenerator.generate(parsed)));
    }

    @Test
    void keepsBetweenBoundsSeparateFromLogicalAndInSelectAndUpdate() {
        String predicate = "score BETWEEN 1 AND 5 AND name LIKE 'A%'";
        Ast select = assertInstanceOf(Ast.class,
                SqlParser.postgreSql18().parseSingle("SELECT score FROM account WHERE " + predicate));
        Ast update = assertInstanceOf(Ast.class,
                SqlParser.mySql84().parseSingle("UPDATE account SET status = 'open' WHERE " + predicate));

        SelectBody selectBody = assertInstanceOf(SelectBody.class, select.asSelectStatement().query().body());
        UpdateStatement updateStatement = assertInstanceOf(UpdateStatement.class, update.asStatement());
        for (Expression where : List.of(selectBody.where().orElseThrow(),
                updateStatement.where().orElseThrow())) {
            Expression.Binary conjunction = assertInstanceOf(Expression.Binary.class, where);
            assertEquals("AND", conjunction.operator());
            assertEquals("score BETWEEN 1 AND 5", TestResultFactory.expression(conjunction.left()));
            assertEquals("name LIKE 'A%'", TestResultFactory.expression(conjunction.right()));
        }
    }

    @Test
    void reportsMissingBetweenSeparatorInSelect() {
        String sql = "SELECT score FROM account WHERE score BETWEEN 1";
        ParseError error = assertInstanceOf(ParseError.class, SqlParser.postgreSql18().parseSingle(sql));

        assertEquals(sql.length(), error.offset());
        assertEquals("expected AND", error.reason());
    }

    @Test
    void preservesMySqlReturningErrorsAfterDmlLimit() {
        String update = "UPDATE account SET status = 'open' LIMIT 1 RETURNING id";
        String delete = "DELETE FROM account LIMIT 1 RETURNING id";

        ParseError updateError = assertInstanceOf(ParseError.class, SqlParser.mySql84().parseSingle(update));
        ParseError deleteError = assertInstanceOf(ParseError.class, SqlParser.mySql84().parseSingle(delete));

        assertEquals(update.indexOf("RETURNING"), updateError.offset());
        assertEquals("unexpected token", updateError.reason());
        assertEquals(delete.indexOf("RETURNING"), deleteError.offset());
        assertEquals("RETURNING is only supported by PostgreSQL", deleteError.reason());
    }

    @Test
    void parsesPositivePostfixPredicatesInsideDmlValues() {
        Ast ast = (Ast) SqlParser.mySql84().parseSingle(
                "INSERT INTO account (id, status) "
                        + "SELECT id, status FROM source "
                        + "WHERE id IN (1, 2) AND score BETWEEN 1 AND 5 AND name LIKE 'A%'");

        assertEquals("INSERT INTO account (id, status) SELECT id, status FROM source "
                        + "WHERE id IN (1, 2) AND score BETWEEN 1 AND 5 AND name LIKE 'A%'",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void doesNotLoseDmlWherePredicateWhenOperatorIsIncomplete() {
        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseSingle(
                        "UPDATE account SET status = 'closed' WHERE id IN"));

        assertEquals(48, error.offset());
        assertEquals("expected ( after IN", error.reason());
    }

    @Test
    void roundTripsNegatedPredicatesInSelectAndDml() {
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            String predicate = "id NOT IN (1, 2) AND score NOT BETWEEN 1 AND 5 OR name NOT LIKE 'A%'";
            String select = "SELECT id FROM account WHERE " + predicate;
            String update = "UPDATE account SET status = 'closed' WHERE " + predicate;
            for (String sql : List.of(select, update)) {
                Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(sql.replace("NOT", "nOt")));
                assertEquals(sql, TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
            }
        }
    }

    @Test
    void keepsLogicalAndOutsideNegatedBetween() {
        Ast ast = assertInstanceOf(Ast.class, SqlParser.postgreSql18().parseSingle(
                "SELECT score FROM account WHERE score NOT BETWEEN 1 AND 5 AND active = 1 OR id NOT IN (2)"));
        SelectBody body = assertInstanceOf(SelectBody.class, ast.asSelectStatement().query().body());
        Expression.Binary disjunction = assertInstanceOf(Expression.Binary.class, body.where().orElseThrow());
        assertEquals("OR", disjunction.operator());
        assertEquals("id NOT IN (2)", TestResultFactory.expression(disjunction.right()));
        Expression.Binary conjunction = assertInstanceOf(Expression.Binary.class, disjunction.left());
        assertEquals("AND", conjunction.operator());
        assertEquals("score NOT BETWEEN 1 AND 5", TestResultFactory.expression(conjunction.left()));
        assertEquals("active = 1", TestResultFactory.expression(conjunction.right()));
    }

    @Test
    void preservesPrefixNotOverAPositivePredicate() {
        String sql = "SELECT id FROM account WHERE NOT id IN (1, 2)";
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(sql));
            SelectBody body = assertInstanceOf(SelectBody.class, ast.asSelectStatement().query().body());
            Expression.Unary not = assertInstanceOf(Expression.Unary.class, body.where().orElseThrow());
            assertEquals("NOT", not.operator());
        assertEquals("id IN (1, 2)", TestResultFactory.expression(not.operand()));
            assertEquals(sql, TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
        }
    }

    @Test
    void reportsErrorsAtTheIncompletePredicateOrUnrecognizedNot() {
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            String prefix = "SELECT id FROM account WHERE ";
            assertEndError(parser, prefix + "id NOT IN", "expected ( after IN");
            assertEndError(parser, prefix + "score NOT BETWEEN 1", "expected AND");
            assertEndError(parser, prefix + "name NOT LIKE", "expected expression");

            for (String predicate : List.of("id NOT foo", "id NOT \"IN\"")) {
                String sql = prefix + predicate;
                ParseError error = assertInstanceOf(ParseError.class, parser.parseSingle(sql));
                assertEquals(sql.indexOf("NOT"), error.offset());
                assertEquals("unexpected token", error.reason());
            }
        }
    }

    private static void assertEndError(SqlParser parser, String sql, String reason) {
        ParseError error = assertInstanceOf(ParseError.class, parser.parseSingle(sql));
        assertEquals(sql.length(), error.offset());
        assertEquals(reason, error.reason());
    }

    @Test
    void rewritesTheLeftOperandOfANegatedPredicate() {
        SqlParser parser = SqlParser.postgreSql18();
        Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(
                "SELECT id FROM account WHERE \"id\" + 1 NOT IN (1, 2)"));
        SelectBody body = assertInstanceOf(SelectBody.class, ast.asSelectStatement().query().body());
        Expression.Predicate predicate = assertInstanceOf(Expression.Predicate.class, body.where().orElseThrow());
        Expression originalOperand = predicate.operand();
        assertEquals("\"id\" + 1", TestResultFactory.expression(originalOperand));

        Expression replacement = Expression.quotedIdentifier("account_id", '"');
        originalOperand.replaceWith(replacement);
        assertSame(replacement, predicate.operand());
        assertTrue(replacement.isOwnedBy(predicate));
        assertFalse(originalOperand.hasParent());

        String rewritten = TestResultFactory.generatedSql(SqlGenerator.generate(ast));
        assertEquals("SELECT id FROM account WHERE \"account_id\" NOT IN (1, 2)", rewritten);
        Ast reparsed = assertInstanceOf(Ast.class, parser.parseSingle(rewritten));
        assertEquals(rewritten, TestResultFactory.generatedSql(SqlGenerator.generate(reparsed)));
    }

    @Test
    void rejectsDialectOnlyClauseAddedAfterParse() {
        Ast ast = (Ast) SqlParser.mySql84().parseSingle(
                "UPDATE account SET status = 'open' WHERE id = 7");
        ((UpdateStatement) ast.asStatement()).returning()
                .add(Expression.identifier(null, "id"));

        GenerationError error = assertInstanceOf(GenerationError.class,
                SqlGenerator.generate(ast));

        assertEquals("RETURNING is only supported by PostgreSQL", error.reason());
        assertEquals(Dialect.MYSQL_8_4, error.dialect());
        assertEquals(List.of("ast", "statement.update", "returning[0]"), error.constructPath());
    }
}
