package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class SqlParserContractTest {
    @Test
    void sqlLexerRemainsPackagePrivate() {
        assertFalse(Modifier.isPublic(SqlLexer.class.getModifiers()));
    }

    @Test
    void parseSingleWithoutOptionsUsesBoundedDefaults() {
        Ast ast = assertInstanceOf(Ast.class, SqlParser.postgreSql18().parseSingle("SELECT 1"));

        assertEquals("SELECT 1", TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    @Timeout(5)
    void explicitInputLimitReturnsPositionedResourceFailure() {
        ParseOptions options = ParseOptions.builder()
                .maxInputLength(10)
                .build();
        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseSingle("SELECT 12345", options));

        assertEquals(ParseErrorKind.RESOURCE_LIMIT, error.kind());
        assertEquals(0, error.offset());
        assertEquals(Optional.of(0), error.statementIndex());
        assertEquals(Optional.empty(), error.endOffset());
        assertEquals(Optional.empty(), error.unsupportedFamily());
    }

    @Test
    @Timeout(5)
    void explicitNestingLimitReturnsPositionedResourceFailure() {
        ParseOptions options = ParseOptions.builder()
                .maxNestingDepth(2)
                .build();
        String sql = "SELECT " + "(SELECT ".repeat(4) + "1" + ")".repeat(4);
        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseSingle(sql, options));

        assertEquals(ParseErrorKind.RESOURCE_LIMIT, error.kind());
        assertTrue(error.offset() > 0);
        assertEquals(Optional.of(0), error.statementIndex());
    }

    @Test
    void defaultNestingLimitReturnsResourceFailure() {
        String sql = "SELECT " + "(SELECT ".repeat(120) + "1" + ")".repeat(120);
        ParseError error = assertInstanceOf(ParseError.class, SqlParser.postgreSql18().parseSingle(sql));

        assertEquals(ParseErrorKind.RESOURCE_LIMIT, error.kind());
    }

    @Test
    void parseSingleIgnoresStatementCountOption() {
        ParseOptions options = ParseOptions.builder()
                .maxStatements(1)
                .build();

        assertEquals("SELECT 1", TestResultFactory.generatedSql(SqlGenerator.generate(
                assertInstanceOf(Ast.class, SqlParser.postgreSql18().parseSingle("SELECT 1", options)))));
    }

    @Test
    void validatesParseOptionsRanges() {
        assertThrows(IllegalArgumentException.class,
                () -> ParseOptions.builder().maxInputLength(0));
        assertThrows(IllegalArgumentException.class,
                () -> ParseOptions.builder().maxInputLength(1_000_001));
        assertThrows(IllegalArgumentException.class,
                () -> ParseOptions.builder().maxNestingDepth(0));
        assertThrows(IllegalArgumentException.class,
                () -> ParseOptions.builder().maxNestingDepth(101));
        assertThrows(IllegalArgumentException.class,
                () -> ParseOptions.builder().maxStatements(0));
        assertThrows(IllegalArgumentException.class,
                () -> ParseOptions.builder().maxStatements(1_001));
    }

    @Test
    void rejectsNullSqlAndOptionsAsApiContractFailures() {
        assertThrows(IllegalArgumentException.class, () -> SqlParser.postgreSql18().parseSingle(null));
        assertThrows(IllegalArgumentException.class, () -> SqlParser.postgreSql18().parseSingle(null,
                ParseOptions.builder().build()));
        assertThrows(IllegalArgumentException.class, () -> SqlParser.postgreSql18().parseSingle("SELECT 1", null));
    }

    @Test
    void rejectsBlankParseDiagnostics() {
        assertThrows(IllegalArgumentException.class,
                () -> TestResultFactory.syntaxError("SELECT 1", 0, " "));
    }

    @Test
    void classifiesEmptyStatementAsSyntaxFailure() {
        ParseError error = assertInstanceOf(ParseError.class, SqlParser.postgreSql18().parseSingle(""));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(0, error.offset());
        assertEquals(Optional.of(0), error.statementIndex());
        assertEquals(Optional.empty(), error.endOffset());
        assertEquals(Optional.empty(), error.unsupportedFamily());
    }

    @Test
    void classifiesSecondStatementAsSyntaxFailure() {
        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseSingle("SELECT 1; SELECT 2;"));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(10, error.offset());
        assertEquals(Optional.of(0), error.statementIndex());
    }

    @Test
    void countsLineBreaksAcrossCrlfAndLoneCr() {
        SqlParser parser = SqlParser.postgreSql18();

        ParseError crlf = assertInstanceOf(ParseError.class,
                parser.parseSingle("SELECT 1\r\nWHERE = 2;"));
        assertEquals(16, crlf.offset());
        assertEquals(2, crlf.line().orElseThrow());
        assertEquals(7, crlf.column().orElseThrow());

        ParseError loneCr = assertInstanceOf(ParseError.class,
                parser.parseSingle("SELECT 1\rWHERE = 2;"));
        assertEquals(15, loneCr.offset());
        assertEquals(2, loneCr.line().orElseThrow());
        assertEquals(7, loneCr.column().orElseThrow());
    }

    @Test
    void columnsCountUtf16CodeUnits() {
        String sql = "SELECT \uD83D\uDE0A WHERE = 2";
        ParseError error = assertInstanceOf(ParseError.class, SqlParser.postgreSql18().parseSingle(sql));

        assertEquals(16, error.offset());
        assertEquals(1, error.line().orElseThrow());
        assertEquals(17, error.column().orElseThrow());
    }
}
