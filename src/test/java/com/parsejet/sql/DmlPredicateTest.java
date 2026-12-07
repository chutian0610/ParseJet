package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.UpdateStatement;
import org.junit.jupiter.api.Test;

class DmlPredicateTest {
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
