package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.Join;
import com.parsejet.sql.ast.SelectBody;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class RelationJoinContractCharacterizationTest {
    private static final List<Dialect> DIALECTS = Arrays.asList(Dialect.values());
    private static final String GENERATION_ERROR =
            "join must define an ON condition or USING columns";
    private static final List<String> GENERATION_PATH = List.of(
            "ast", "statement.select", "query", "query.body", "select", "from", "join");

    @Test
    void predicateLessJoinsParseButFailGeneration() {
        for (Dialect dialect : DIALECTS) {
            assertParsedJoinFailsGeneration(dialect,
                    "SELECT * FROM a JOIN b", "JOIN");
            assertParsedJoinFailsGeneration(dialect,
                    "SELECT * FROM a INNER JOIN b", "INNER JOIN");
            assertParsedJoinFailsGeneration(dialect,
                    "SELECT * FROM a CROSS JOIN b", "CROSS JOIN");
            assertParsedJoinFailsGeneration(dialect,
                    "SELECT * FROM a, b", ",");
        }
    }

    @Test
    void currentUsingColumnIsDroppedBeforeGeneration() {
        for (Dialect dialect : DIALECTS) {
            Ast ast = parsed(dialect, "SELECT * FROM a JOIN b USING (id)");
            Join join = joinFrom(ast);

            assertEquals("JOIN", join.type());
            assertTrue(join.condition().isEmpty());
            assertTrue(join.usingColumns().isEmpty());
            assertGenerationError(ast);
        }
    }

    @Test
    void onJoinsAreTheOnlyRoundTrippableJoinShape() {
        for (Dialect dialect : DIALECTS) {
            Ast ast = parsed(dialect, "SELECT * FROM a JOIN b ON a.id = b.id");
            Join join = joinFrom(ast);

            assertEquals("JOIN", join.type());
            assertTrue(join.condition().isPresent());
            assertEquals(List.of(), join.usingColumns());
            assertEquals("SELECT * FROM a JOIN b ON a.id = b.id",
                    TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
        }
    }

    @Test
    void currentParserRejectsInvalidInnerOuterKeywordSequence() {
        for (Dialect dialect : DIALECTS) {
            ParseError error = assertInstanceOf(ParseError.class, parser(dialect)
                    .parseSingle("SELECT * FROM a INNER OUTER JOIN b"));

            assertEquals(ParseErrorKind.SYNTAX, error.kind());
            assertEquals(22, error.offset());
            assertEquals("expected JOIN", error.reason());
        }
    }

    @Test
    void chainedUsingIsRejectedByParser() {
        for (Dialect dialect : DIALECTS) {
            ParseError error = assertInstanceOf(ParseError.class, parser(dialect)
                    .parseSingle("SELECT * FROM a JOIN b USING (x) JOIN c USING (y)"));

            assertEquals(ParseErrorKind.SYNTAX, error.kind());
            assertEquals(33, error.offset());
            assertEquals("unexpected token", error.reason());
        }
    }

    private static void assertParsedJoinFailsGeneration(
            Dialect dialect, String sql, String expectedType) {
        Ast ast = parsed(dialect, sql);
        assertEquals(expectedType, joinFrom(ast).type());
        assertGenerationError(ast);
    }

    private static void assertGenerationError(Ast ast) {
        GenerationError error = assertInstanceOf(GenerationError.class,
                SqlGenerator.generate(ast));
        assertEquals(GENERATION_ERROR, error.reason());
        assertEquals(GENERATION_PATH, error.constructPath());
    }

    private static Join joinFrom(Ast ast) {
        SelectBody body = (SelectBody) ast.asSelectStatement().query().body();
        return (Join) body.from().orElseThrow();
    }

    private static Ast parsed(Dialect dialect, String sql) {
        return (Ast) parser(dialect).parseSingle(sql);
    }

    private static SqlParser parser(Dialect dialect) {
        return dialect == Dialect.POSTGRESQL_18
                ? SqlParser.postgreSql18()
                : SqlParser.mySql84();
    }
}
