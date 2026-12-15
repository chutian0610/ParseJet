package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;

class UnsupportedStatementClassificationTest {
    @ParameterizedTest
    @MethodSource("unsupportedStatements")
    void classifiesFirstKeywordsCaseInsensitively(String sql, UnsupportedStatementFamily family) {
        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseSingle(sql));

        assertEquals(ParseErrorKind.UNSUPPORTED_STATEMENT, error.kind());
        assertEquals(0, error.offset());
        assertEquals(Optional.of(sql.length()), error.endOffset());
        assertEquals(Optional.of(0), error.statementIndex());
        assertEquals(Optional.of(family), error.unsupportedFamily());
    }

    @Test
    void unknownFirstKeywordRemainsASyntaxFailure() {
        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseSingle("CRÉATE TABLE example (id INT)"));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(Optional.empty(), error.endOffset());
        assertEquals(Optional.empty(), error.unsupportedFamily());
    }

    @Test
    void withTopLevelDmlIsAnUnsupportedStatementAtTheStatementKeyword() {
        String sql = "WITH c AS (SELECT 1) DELETE FROM example";

        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseSingle(sql));

        assertEquals(ParseErrorKind.UNSUPPORTED_STATEMENT, error.kind());
        assertEquals(sql.indexOf("DELETE"), error.offset());
        assertEquals(Optional.of(sql.length()), error.endOffset());
        assertEquals(Optional.of(UnsupportedStatementFamily.OTHER_UNSUPPORTED),
                error.unsupportedFamily());
    }

    @Test
    void unsupportedStatementStopsTheBatchAtTheCorrectIndex() {
        String sql = "SELECT 1; DROP TABLE example";

        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll(sql));

        assertEquals(ParseErrorKind.UNSUPPORTED_STATEMENT, error.kind());
        assertEquals(10, error.offset());
        assertEquals(Optional.of(sql.length()), error.endOffset());
        assertEquals(Optional.of(1), error.statementIndex());
        assertEquals(Optional.of(UnsupportedStatementFamily.DDL), error.unsupportedFamily());
    }

    @Test
    void postgresUnicodeStringsAreOpaqueForBoundaryScanning() {
        String sql = "CREATE TABLE example (value U&'a;b'); SELECT 1";

        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll(sql));

        assertEquals(ParseErrorKind.UNSUPPORTED_STATEMENT, error.kind());
        assertEquals(Optional.of(sql.indexOf(");") + 1), error.endOffset());
        assertEquals(Optional.of(0), error.statementIndex());
    }

    @Test
    void malformedLexicalInputInsideUnsupportedStatementsDoesNotCreateSyntaxErrors() {
        String sql = "CREATE TABLE example (value 'unterminated; SELECT 1";

        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll(sql));

        assertEquals(ParseErrorKind.UNSUPPORTED_STATEMENT, error.kind());
        assertEquals(Optional.of(sql.length()), error.endOffset());
        assertEquals(Optional.of(0), error.statementIndex());
    }

    @Test
    void malformedMySqlDollarInputInsideUnsupportedStatementsDoesNotCreateSyntaxErrors() {
        String sql = "CALL $;$; SELECT 1";

        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.mySql84().parseAll(sql));

        assertEquals(ParseErrorKind.UNSUPPORTED_STATEMENT, error.kind());
        assertEquals(Optional.of(sql.length()), error.endOffset());
        assertEquals(Optional.of(0), error.statementIndex());
    }

    @Test
    void executableCommentsInsideSupportedStatementsAreUnsupportedConstructs() {
        String sql = "SELECT /*!50000 1 */; SELECT 1";

        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.mySql84().parseAll(sql));

        assertEquals(ParseErrorKind.UNSUPPORTED_CONSTRUCT, error.kind());
        assertEquals(7, error.offset());
        assertEquals(Optional.empty(), error.endOffset());
        assertEquals(Optional.empty(), error.unsupportedFamily());
        assertEquals(Optional.of(0), error.statementIndex());
    }

    private static Stream<Arguments> unsupportedStatements() {
        return Stream.of(
                Arguments.of("CREATE TABLE example (id INT)", UnsupportedStatementFamily.DDL),
                Arguments.of("ALTER TABLE example ADD COLUMN id INT", UnsupportedStatementFamily.DDL),
                Arguments.of("DROP TABLE example", UnsupportedStatementFamily.DDL),
                Arguments.of("TRUNCATE TABLE example", UnsupportedStatementFamily.DDL),
                Arguments.of("RENAME TABLE example TO renamed", UnsupportedStatementFamily.DDL),
                Arguments.of("COMMENT ON TABLE example IS 'example'", UnsupportedStatementFamily.DDL),
                Arguments.of("BEGIN TRANSACTION", UnsupportedStatementFamily.TRANSACTION_CONTROL),
                Arguments.of("START TRANSACTION", UnsupportedStatementFamily.TRANSACTION_CONTROL),
                Arguments.of("COMMIT", UnsupportedStatementFamily.TRANSACTION_CONTROL),
                Arguments.of("ROLLBACK", UnsupportedStatementFamily.TRANSACTION_CONTROL),
                Arguments.of("SAVEPOINT example", UnsupportedStatementFamily.TRANSACTION_CONTROL),
                Arguments.of("RELEASE SAVEPOINT example", UnsupportedStatementFamily.TRANSACTION_CONTROL),
                Arguments.of("SET search_path = public", UnsupportedStatementFamily.SESSION_CONTROL),
                Arguments.of("RESET search_path", UnsupportedStatementFamily.SESSION_CONTROL),
                Arguments.of("USE example", UnsupportedStatementFamily.SESSION_CONTROL),
                Arguments.of("SHOW search_path", UnsupportedStatementFamily.SESSION_CONTROL),
                Arguments.of("GRANT SELECT ON example TO reader", UnsupportedStatementFamily.PRIVILEGE_CONTROL),
                Arguments.of("REVOKE SELECT ON example FROM reader", UnsupportedStatementFamily.PRIVILEGE_CONTROL),
                Arguments.of("EXPLAIN SELECT 1", UnsupportedStatementFamily.UTILITY),
                Arguments.of("ANALYZE example", UnsupportedStatementFamily.UTILITY),
                Arguments.of("VACUUM example", UnsupportedStatementFamily.UTILITY),
                Arguments.of("CHECKPOINT", UnsupportedStatementFamily.UTILITY),
                Arguments.of("CALL procedure_name()", UnsupportedStatementFamily.UTILITY),
                Arguments.of("COPY example FROM '/tmp/example.csv'", UnsupportedStatementFamily.UTILITY),
                Arguments.of("LOCK TABLE example", UnsupportedStatementFamily.UTILITY),
                Arguments.of("KILL 1", UnsupportedStatementFamily.UTILITY),
                Arguments.of("LISTEN example", UnsupportedStatementFamily.UTILITY),
                Arguments.of("NOTIFY example", UnsupportedStatementFamily.UTILITY),
                Arguments.of("DESCRIBE example", UnsupportedStatementFamily.UTILITY),
                Arguments.of("DESC example", UnsupportedStatementFamily.UTILITY)
        );
    }
}
