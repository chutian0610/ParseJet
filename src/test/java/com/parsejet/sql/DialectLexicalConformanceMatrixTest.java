package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class DialectLexicalConformanceMatrixTest {
    @ParameterizedTest(name = "{0}: {2}")
    @MethodSource("approvedForms")
    void approvedLexicalFormsTokenizeAndRoundTrip(LexicalForm row) {
        Ast ast = assertInstanceOf(Ast.class, parser(row.dialect()).parseSingle(row.sql()),
                row.approvedRule());
        assertEquals(row.generatedSql(),
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)), row.approvedRule());
    }

    @ParameterizedTest(name = "{0}: {2}")
    @MethodSource("rejectedForms")
    void rejectedLexicalFormsProduceStableErrors(LexicalError row) {
        ParseError error = assertInstanceOf(ParseError.class,
                parser(row.dialect()).parseSingle(row.sql()), row.approvedRule());
        assertEquals(row.expectedKind(), error.kind(), row.approvedRule());
        assertEquals(row.offset(), error.offset(), row.approvedRule());
        assertEquals(Optional.empty(), error.endOffset(), row.approvedRule());
        assertEquals(Optional.of(0), error.statementIndex(), row.approvedRule());
        assertEquals(Optional.empty(), error.unsupportedFamily(), row.approvedRule());
    }

    private static SqlParser parser(Dialect dialect) {
        return dialect == Dialect.POSTGRESQL_18
                ? SqlParser.postgreSql18()
                : SqlParser.mySql84();
    }

    private static Stream<LexicalForm> approvedForms() {
        String lexicalRules = "Lexical comments and dollar quotes";
        return Stream.of(
                new LexicalForm(lexicalRules + " / PostgreSQL line comments", Dialect.POSTGRESQL_18,
                        "-- leading ; comment\nSELECT 1 -- trailing", "SELECT 1"),
                new LexicalForm(lexicalRules + " / PostgreSQL line comment at input end",
                        Dialect.POSTGRESQL_18,
                        "SELECT 1 -- trailing without newline", "SELECT 1"),
                new LexicalForm(lexicalRules + " / PostgreSQL nested block comments", Dialect.POSTGRESQL_18,
                        "SELECT /* outer /* nested ; still */ outer ; */ 1", "SELECT 1"),
                new LexicalForm(lexicalRules + " / MySQL hash and block comments", Dialect.MYSQL_8_4,
                        "# leading ; comment\nSELECT /* ordinary ; comment */ 1", "SELECT 1"),
                new LexicalForm(lexicalRules + " / MySQL hash comment at input end",
                        Dialect.MYSQL_8_4,
                        "SELECT 1 # trailing without newline", "SELECT 1"),
                new LexicalForm(lexicalRules + " / MySQL conditional line comment whitespace",
                        Dialect.MYSQL_8_4,
                        "SELECT 1 -- ; trailing comment", "SELECT 1"),
                new LexicalForm(lexicalRules + " / MySQL conditional line comment control character",
                        Dialect.MYSQL_8_4,
                        "SELECT 1 --\ttrailing comment", "SELECT 1"),
                new LexicalForm(lexicalRules + " / PostgreSQL standard strings", Dialect.POSTGRESQL_18,
                        "SELECT 'a;b''c\\d'", "SELECT 'a;b''c\\d'"),
                new LexicalForm(lexicalRules + " / PostgreSQL escape strings", Dialect.POSTGRESQL_18,
                        "SELECT E'a\\tb\\n''q\\' octal\\101\\x41\\u0041'",
                        "SELECT E'a\\tb\\n''q\\' octal\\101\\x41\\u0041'"),
                new LexicalForm(lexicalRules + " / PostgreSQL dollar quote lexical body",
                        Dialect.POSTGRESQL_18,
                        "SELECT $tag$a;b /* quote ' */$tag$",
                        "SELECT $tag$a;b /* quote ' */$tag$"),
                new LexicalForm(lexicalRules + " / PostgreSQL ASCII dollar quote tags",
                        Dialect.POSTGRESQL_18,
                        "SELECT $pg$single ASCII body$pg$", "SELECT $pg$single ASCII body$pg$"),
                new LexicalForm(lexicalRules + " / PostgreSQL empty dollar quote tags", Dialect.POSTGRESQL_18,
                        "SELECT $$a;b /* quote ' */$$", "SELECT $$a;b /* quote ' */$$"),
                new LexicalForm(lexicalRules + " / PostgreSQL dollar quote dollar terminator",
                        Dialect.POSTGRESQL_18,
                        "SELECT $tag$$tag$", "SELECT $tag$$tag$"),
                new LexicalForm(lexicalRules + " / PostgreSQL dollar quote tag repertoire", Dialect.POSTGRESQL_18,
                        "SELECT $行_tag2$value;$行_tag2$", "SELECT $行_tag2$value;$行_tag2$"));
    }

    private static Stream<LexicalError> rejectedForms() {
        String lexicalRules = "Lexical comments and dollar quotes";
        return Stream.of(
                new LexicalError(lexicalRules + " / PostgreSQL unterminated nested comments",
                        Dialect.POSTGRESQL_18,
                        "SELECT /* outer /* nested */", ParseErrorKind.SYNTAX, 7),
                new LexicalError(lexicalRules + " / MySQL unterminated block comments", Dialect.MYSQL_8_4,
                        "SELECT /* unterminated", ParseErrorKind.SYNTAX, 7),
                new LexicalError(lexicalRules + " / MySQL conditional line comment whitespace",
                        Dialect.MYSQL_8_4,
                        "SELECT --comment 1", ParseErrorKind.SYNTAX, 17),
                new LexicalError(lexicalRules + " / MySQL executable comments", Dialect.MYSQL_8_4,
                        "SELECT /*!50000 1 */", ParseErrorKind.UNSUPPORTED_CONSTRUCT, 7),
                new LexicalError(lexicalRules + " / MySQL executable comments without version",
                        Dialect.MYSQL_8_4,
                        "SELECT /*! 1 */", ParseErrorKind.UNSUPPORTED_CONSTRUCT, 7),
                new LexicalError(lexicalRules + " / MySQL executable comments with short version",
                        Dialect.MYSQL_8_4,
                        "SELECT /*!1234 1 */", ParseErrorKind.UNSUPPORTED_CONSTRUCT, 7),
                new LexicalError(lexicalRules + " / MySQL executable comments with long version",
                        Dialect.MYSQL_8_4,
                        "SELECT /*!123456 1 */", ParseErrorKind.UNSUPPORTED_CONSTRUCT, 7),
                new LexicalError(lexicalRules + " / MySQL truncated executable comments", Dialect.MYSQL_8_4,
                        "SELECT /*!", ParseErrorKind.UNSUPPORTED_CONSTRUCT, 7),
                new LexicalError(lexicalRules + " / MySQL optimizer hints", Dialect.MYSQL_8_4,
                        "SELECT /*+ index(example) */ 1", ParseErrorKind.UNSUPPORTED_CONSTRUCT, 7),
                new LexicalError(lexicalRules + " / MySQL truncated optimizer hints", Dialect.MYSQL_8_4,
                        "SELECT /*+", ParseErrorKind.UNSUPPORTED_CONSTRUCT, 7),
                new LexicalError(lexicalRules + " / PostgreSQL unterminated standard strings",
                        Dialect.POSTGRESQL_18,
                        "SELECT 'unterminated", ParseErrorKind.SYNTAX, 7),
                new LexicalError(lexicalRules + " / PostgreSQL invalid E string escapes", Dialect.POSTGRESQL_18,
                        "SELECT e'bad\\q'", ParseErrorKind.SYNTAX, 12),
                new LexicalError(lexicalRules + " / PostgreSQL short E string Unicode escapes",
                        Dialect.POSTGRESQL_18,
                        "SELECT e'bad\\u00'", ParseErrorKind.SYNTAX, 12),
                new LexicalError(lexicalRules + " / PostgreSQL unterminated E strings", Dialect.POSTGRESQL_18,
                        "SELECT E'unterminated", ParseErrorKind.SYNTAX, 7),
                new LexicalError(lexicalRules + " / PostgreSQL Unicode escape strings", Dialect.POSTGRESQL_18,
                        "SELECT U&'value'", ParseErrorKind.SYNTAX, 9),
                new LexicalError(lexicalRules + " / PostgreSQL unclosed dollar quotes", Dialect.POSTGRESQL_18,
                        "SELECT $tag$body", ParseErrorKind.SYNTAX, 7),
                new LexicalError(lexicalRules + " / PostgreSQL mismatched dollar quote tags",
                        Dialect.POSTGRESQL_18,
                        "SELECT $tag$body$other$", ParseErrorKind.SYNTAX, 7),
                new LexicalError(lexicalRules + " / PostgreSQL dollar quote tag digit start",
                        Dialect.POSTGRESQL_18,
                        "SELECT $1body$1$", ParseErrorKind.SYNTAX, 7),
                new LexicalError(lexicalRules + " / PostgreSQL dollar quote tag punctuation start",
                        Dialect.POSTGRESQL_18,
                        "SELECT $-body$-$", ParseErrorKind.SYNTAX, 7),
                new LexicalError(lexicalRules + " / PostgreSQL dollar quote tag currency symbol",
                        Dialect.POSTGRESQL_18,
                        "SELECT $a¢b$x$a¢b$", ParseErrorKind.SYNTAX, 7),
                new LexicalError(lexicalRules + " / MySQL empty dollar quotes", Dialect.MYSQL_8_4,
                        "SELECT $$body$$", ParseErrorKind.SYNTAX, 7),
                new LexicalError(lexicalRules + " / MySQL tagged dollar quotes", Dialect.MYSQL_8_4,
                        "SELECT $tag$body$tag$", ParseErrorKind.SYNTAX, 7),
                new LexicalError(lexicalRules + " / MySQL Unicode dollar quote tags", Dialect.MYSQL_8_4,
                        "SELECT $行$value$行$", ParseErrorKind.SYNTAX, 7));
    }

    private record LexicalForm(String approvedRule, Dialect dialect, String sql, String generatedSql) {
    }

    private record LexicalError(
            String approvedRule,
            Dialect dialect,
            String sql,
            ParseErrorKind expectedKind,
            int offset
    ) {
    }
}
