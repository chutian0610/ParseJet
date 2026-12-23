package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.Join;
import com.parsejet.sql.ast.JoinCriterion;
import com.parsejet.sql.ast.JoinKind;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.Table;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class RelationJoinContractTest {
    private static final List<Dialect> DIALECTS = Arrays.asList(Dialect.values());

    @Test
    void crossAndCommaJoinsRoundTripWithoutCriteria() {
        for (Dialect dialect : DIALECTS) {
            assertRoundTrip(dialect, "SELECT * FROM a CROSS JOIN b");
            assertRoundTrip(dialect, "SELECT * FROM a, b");
        }
    }

    @Test
    void mysqlAllowsBareQualifiedJoinAsCartesianProduct() {
        Ast ast = parsed(Dialect.MYSQL_8_4, "SELECT * FROM a JOIN b");
        Join join = joinFrom(ast);

        assertEquals(JoinKind.INNER, join.kind());
        assertTrue(join.criterion().isEmpty());
        assertEquals("SELECT * FROM a JOIN b",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));

        Ast explicitInner = parsed(Dialect.MYSQL_8_4, "SELECT * FROM a INNER JOIN b");
        assertEquals("SELECT * FROM a JOIN b",
                TestResultFactory.generatedSql(SqlGenerator.generate(explicitInner)));
    }

    @Test
    void postgresRejectsBareQualifiedJoinWithPositionedSyntaxError() {
        assertBareQualifiedJoinRejected(
                "SELECT * FROM a JOIN b", 22);
        assertBareQualifiedJoinRejected(
                "SELECT * FROM a INNER JOIN b", 28);
    }

    @Test
    void usingCriterionPreservesColumnsAndRoundTrips() {
        for (Dialect dialect : DIALECTS) {
            Ast ast = parsed(dialect, "SELECT * FROM a JOIN b USING (id, org_id)");
            JoinCriterion.Using using = assertInstanceOf(JoinCriterion.Using.class,
                    joinFrom(ast).criterion().orElseThrow());

            assertEquals(List.of("id", "org_id"), using.columns());
            assertEquals("SELECT * FROM a JOIN b USING (id, org_id)",
                    TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
        }
    }

    @Test
    void outerJoinKindNormalizesOptionalOuterKeyword() {
        for (Dialect dialect : DIALECTS) {
            assertRoundTrip(dialect,
                    "SELECT * FROM a LEFT OUTER JOIN b USING (id)",
                    "SELECT * FROM a LEFT JOIN b USING (id)");
            assertRoundTrip(dialect,
                    "SELECT * FROM a RIGHT JOIN b ON a.id = b.id");
            assertRoundTrip(dialect,
                    "SELECT * FROM a FULL OUTER JOIN b USING (id)",
                    "SELECT * FROM a FULL JOIN b USING (id)");
        }
    }

    @Test
    void postgresGenerationGuardsManuallyBuiltBareInnerJoin() {
        Join join = Join.of(JoinKind.INNER, Table.of("a", null), Table.of("b", null), null);
        SelectBody body = SelectBody.of(false);
        body.addItem(SelectItem.star());
        body.from(join);

        GenerationError error = assertInstanceOf(GenerationError.class, SqlGenerator.generate(
                new Ast(Dialect.POSTGRESQL_18, SelectStatement.of(Query.of(body)))));

        assertEquals("qualified JOIN requires ON or USING in PostgreSQL", error.reason());
        assertEquals(List.of("ast", "statement.select", "query", "query.body",
                "select", "from", "join"), error.constructPath());
    }

    @Test
    void joinOwnsCriterionShapeRules() {
        JoinCriterion on = JoinCriterion.on(Expression.booleanLiteral(true));
        JoinCriterion using = JoinCriterion.using(List.of("id"));

        assertThrows(IllegalArgumentException.class, () -> Join.of(
                JoinKind.COMMA, Table.of("a", null), Table.of("b", null), on));
        assertThrows(IllegalArgumentException.class, () -> Join.of(
                JoinKind.CROSS, Table.of("a", null), Table.of("b", null), using));
        assertThrows(IllegalArgumentException.class, () -> Join.of(
                JoinKind.LEFT, Table.of("a", null), Table.of("b", null), null));

        Join join = Join.of(
                JoinKind.INNER, Table.of("a", null), Table.of("b", null), null);
        join.criterion(on);
        assertEquals(on, join.criterion().orElseThrow());
        join.criterion(null);
        assertTrue(join.criterion().isEmpty());
    }

    private static void assertRoundTrip(Dialect dialect, String sql) {
        Ast ast = parsed(dialect, sql);
        assertEquals(sql, TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    private static void assertRoundTrip(
            Dialect dialect, String sql, String expectedSql) {
        Ast ast = parsed(dialect, sql);
        assertEquals(expectedSql, TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    private static void assertBareQualifiedJoinRejected(String sql, int expectedOffset) {
        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseSingle(sql));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(expectedOffset, error.offset());
        assertEquals("qualified JOIN requires ON or USING", error.reason());
    }

    private static Join joinFrom(Ast ast) {
        SelectBody body = (SelectBody) ast.asSelectStatement().query().body();
        return (Join) body.from().orElseThrow();
    }

    private static Ast parsed(Dialect dialect, String sql) {
        SqlParser parser = dialect == Dialect.POSTGRESQL_18
                ? SqlParser.postgreSql18()
                : SqlParser.mySql84();
        return (Ast) parser.parseSingle(sql);
    }
}
