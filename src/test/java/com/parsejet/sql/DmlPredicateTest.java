package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.UpdateStatement;
import org.junit.jupiter.api.Test;

class DmlPredicateTest {
    @Test
    void preservesUnicodePredicateDispatch() {
        Ast ast = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("SELECT x FROM t WHERE x \u0130N 'a'"));

        assertEquals("SELECT x FROM t WHERE x LIKE 'a'", SqlGenerator.generate(ast));
    }

    @Test
    void generatesDmlFromManuallyConstructedAstWithoutDialect() {
        String sql = "UPDATE account SET id = 7 LIMIT 1";
        Ast parsed = assertInstanceOf(Ast.class, SqlParser.mySql84().parseSingle(sql));

        assertEquals(sql, SqlGenerator.generate(new Ast(null, parsed.asStatement())));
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
        for (Expression where : java.util.List.of(selectBody.where().orElseThrow(),
                updateStatement.where().orElseThrow())) {
            Expression.Binary conjunction = assertInstanceOf(Expression.Binary.class, where);
            assertEquals("AND", conjunction.operator());
            assertEquals("score BETWEEN 1 AND 5", conjunction.left().generate());
            assertEquals("name LIKE 'A%'", conjunction.right().generate());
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
                SqlGenerator.generate(ast));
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
    void documentsExistingNotPredicateLimitWithoutSilentPredicateLoss() {
        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseSingle(
                        "UPDATE account SET status = 'closed' WHERE id NOT IN (1, 2)"));

        assertEquals(46, error.offset());
        assertEquals("unexpected token", error.reason());
    }

    @Test
    void rejectsDialectOnlyClauseAddedAfterParse() {
        Ast ast = (Ast) SqlParser.mySql84().parseSingle(
                "UPDATE account SET status = 'open' WHERE id = 7");
        ((UpdateStatement) ast.asStatement()).returning()
                .add(Expression.identifier(null, "id"));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> SqlGenerator.generate(ast));

        assertEquals("RETURNING is only supported by PostgreSQL", error.getMessage());
    }
}
