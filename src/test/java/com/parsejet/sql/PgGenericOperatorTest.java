package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.parsejet.sql.ast.Expression;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PgGenericOperatorTest {
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "SELECT data -> 'key', SELECT data -> 'key'",
            "SELECT data ->> 'key', SELECT data ->> 'key'",
            "SELECT a & b, SELECT a & b",
            "SELECT a | b, SELECT a | b",
            "SELECT a # b, SELECT a # b",
            "SELECT a << b, SELECT a << b",
            "SELECT a >> b, SELECT a >> b",
            "SELECT a ~ b, SELECT a ~ b",
            "SELECT a !~ b, SELECT a !~ b",
            "SELECT a @> b, SELECT a @> b",
            "SELECT a && b, SELECT a && b",
            "SELECT a -|- b, SELECT a -|- b"
    })
    void pgGenericOperatorsRoundTrip(String input, String expected) {
        var parser = SqlParser.postgreSql18();
        var ast = assertInstanceOf(Ast.class, parser.parseSingle(input));

        assertEquals(expected, TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void hashArrowOperatorsRoundTripWithArrays() {
        var parser = SqlParser.postgreSql18();
        var ast = assertInstanceOf(Ast.class,
                parser.parseSingle("SELECT data #> '{a,b}'"));
        assertEquals("SELECT data #> '{a,b}'",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));

        ast = assertInstanceOf(Ast.class,
                parser.parseSingle("SELECT data #>> '{a,b}'"));
        assertEquals("SELECT data #>> '{a,b}'",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void caseInsensitiveRegexOperatorsRoundTrip() {
        var parser = SqlParser.postgreSql18();
        var ast = assertInstanceOf(Ast.class,
                parser.parseSingle("SELECT name ~* 'pattern'"));
        assertEquals("SELECT name ~* 'pattern'",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));

        ast = assertInstanceOf(Ast.class,
                parser.parseSingle("SELECT name !~* 'pattern'"));
        assertEquals("SELECT name !~* 'pattern'",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void containmentOperatorsRoundTrip() {
        var parser = SqlParser.postgreSql18();
        var ast = assertInstanceOf(Ast.class,
                parser.parseSingle("SELECT range <@ other_range"));
        assertEquals("SELECT range <@ other_range",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void pgGenericPrecedenceSitsBetweenAdditiveAndPredicate() {
        var parser = SqlParser.postgreSql18();
        var ast = assertInstanceOf(Ast.class,
                parser.parseSingle("SELECT (data -> 'key') + 1 = 'value'"));

        assertEquals("SELECT (data -> 'key') + 1 = 'value'",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void pgGenericOperatorsAreLeftAssociative() {
        var parser = SqlParser.postgreSql18();
        var ast = assertInstanceOf(Ast.class,
                parser.parseSingle("SELECT data -> 'a' -> 'b'"));

        assertEquals("SELECT data -> 'a' -> 'b'",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void unaryBitwiseNotParsesAndRenders() {
        var parser = SqlParser.postgreSql18();
        var ast = assertInstanceOf(Ast.class, parser.parseSingle("SELECT ~flags"));

        assertEquals("SELECT ~flags",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void mysqlRejectsPgGenericOperators() {
        var parser = SqlParser.mySql84();

        for (String operator : List.of("&", "|", "<<", ">>", "->", "->>",
                "~", "!~", "@>", "&&", "-|-")) {
            var result = parser.parseSingle("SELECT a " + operator + " b");
            var error = assertInstanceOf(ParseError.class, result);
            assertEquals(ParseErrorKind.UNSUPPORTED_CONSTRUCT, error.kind());
            assertEquals(Optional.of(operator + " operator is only supported by PostgreSQL"),
                    Optional.of(error.reason()));
        }
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "&", "|", "#", "<<", ">>", "->", "->>", "#>", "#>>",
            "~", "~*", "!~", "!~*", "@>", "<@", "&&", "-|-"
    })
    void everyLexedGenericOperatorRoundTripsAndBindsLooserThanAdditive(String operator) {
        String input = "SELECT a " + operator + " b + 1";
        var parser = SqlParser.postgreSql18();
        var ast = assertInstanceOf(Ast.class, parser.parseSingle(input));

        assertEquals("SELECT a " + operator + " b + 1",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));

        var grouped = assertInstanceOf(Ast.class, parser.parseSingle(
                "SELECT (a " + operator + " b) + 1"));
        assertEquals("SELECT (a " + operator + " b) + 1",
                TestResultFactory.generatedSql(SqlGenerator.generate(grouped)));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "&", "|", "<<", ">>", "->", "->>",
            "~", "~*", "!~", "!~*", "@>", "<@", "&&", "-|-"
    })
    void everyLexedGenericOperatorIsRejectedByMySQL(String operator) {
        var error = assertInstanceOf(ParseError.class,
                SqlParser.mySql84().parseSingle("SELECT a " + operator + " b"));

        assertEquals(ParseErrorKind.UNSUPPORTED_CONSTRUCT, error.kind());
        assertEquals(operator + " operator is only supported by PostgreSQL", error.reason());
    }
}
