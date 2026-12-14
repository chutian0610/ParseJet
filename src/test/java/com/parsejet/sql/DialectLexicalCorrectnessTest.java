package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class DialectLexicalCorrectnessTest {
    private final SqlParser postgreSql = SqlParser.postgreSql18();
    private final SqlParser mySql = SqlParser.mySql84();

    @Test
    void postgreSqlSkipsLineAndNestedBlockComments() {
        String sql = "-- leading\nSELECT /* outer /* nested */ still comment */ 1 -- trailing";
        ParseResult commentResult = postgreSql.parseSingle(sql);
        Ast ast = assertInstanceOf(Ast.class, commentResult, failureDescription(commentResult));

        assertEquals("SELECT 1", TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void postgreSqlBlockCommentWithSemicolonDoesNotSplitSingleStatement() {
        Ast ast = assertInstanceOf(Ast.class,
                postgreSql.parseSingle("SELECT 1 /* contains ; semicolon */"));

        assertEquals("SELECT 1", TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void postgreSqlRejectsUnterminatedNestedBlockCommentAtOpening() {
        ParseError error = assertInstanceOf(ParseError.class,
                postgreSql.parseSingle("SELECT /* outer /* nested */"));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(7, error.offset());
        assertEquals(Optional.of(0), error.statementIndex());
    }

    @Test
    void mysqlSkipsHashBlockAndConditionalLineComments() {
        ParseResult hashResult = mySql.parseSingle("# leading\nSELECT 1 # trailing");
        Ast hash = assertInstanceOf(Ast.class, hashResult, failureDescription(hashResult));
        Ast block = assertInstanceOf(Ast.class, mySql.parseSingle("SELECT /* ordinary ; comment */ 1"),
                "MySQL block comments should be ignored");
        Ast conditional = assertInstanceOf(Ast.class, mySql.parseSingle("SELECT 1 -- trailing comment"),
                "MySQL conditional line comments should be ignored");

        assertEquals("SELECT 1", TestResultFactory.generatedSql(SqlGenerator.generate(hash)));
        assertEquals("SELECT 1", TestResultFactory.generatedSql(SqlGenerator.generate(block)));
        assertEquals("SELECT 1", TestResultFactory.generatedSql(SqlGenerator.generate(conditional)));
    }

    @Test
    void mysqlRequiresWhitespaceAfterLineCommentDashes() {
        ParseError error = assertInstanceOf(ParseError.class, mySql.parseSingle("SELECT --comment 1"));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertTrue(error.offset() >= 9);
    }

    @Test
    void mysqlRejectsUnterminatedBlockCommentAtOpening() {
        ParseError error = assertInstanceOf(ParseError.class, mySql.parseSingle("SELECT /* unterminated"));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(7, error.offset());
    }

    @Test
    void mysqlRejectsExecutableAndOptimizerCommentsAtOpening() {
        ParseError executable = assertInstanceOf(ParseError.class,
                mySql.parseSingle("SELECT /*!50000 1 */"));
        ParseError optimizer = assertInstanceOf(ParseError.class,
                mySql.parseSingle("SELECT /*+ index(example) */ 1"));

        assertEquals(ParseErrorKind.UNSUPPORTED_CONSTRUCT, executable.kind());
        assertEquals(7, executable.offset());
        assertEquals(Optional.empty(), executable.endOffset());
        assertEquals(Optional.empty(), executable.unsupportedFamily());
        assertEquals(ParseErrorKind.UNSUPPORTED_CONSTRUCT, optimizer.kind());
        assertEquals(7, optimizer.offset());
    }

    @Test
    @Timeout(5)
    void postgreSqlAcceptsAndPreservesEscapeStringLexicalForm() {
        String literal = "e'tab\\tnext\\nquote\\' octal\\101 hex\\x41 unicode\\u0041'";
        ParseResult result = postgreSql.parseSingle("SELECT " + literal);
        Ast ast = assertInstanceOf(Ast.class, result, failureDescription(result));

        assertEquals("SELECT " + literal,
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void postgreSqlRejectsInvalidEscapeAtEscapeStart() {
        ParseError error = assertInstanceOf(ParseError.class, postgreSql.parseSingle("SELECT e'bad\\q'"));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(12, error.offset(), error.reason());
    }

    @Test
    void postgreSqlRejectsUnterminatedEscapeStringAtOpening() {
        ParseError error = assertInstanceOf(ParseError.class, postgreSql.parseSingle("SELECT e'unterminated"));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(7, error.offset());
    }

    @Test
    void postgreSqlAcceptsDollarQuotedStringsAndPreservesLexicalForm() {
        String literal = "$tag$body with ; comment /* and quote ' */$tag$";
        ParseResult taggedResult = postgreSql.parseSingle("SELECT " + literal);
        Ast tagged = assertInstanceOf(Ast.class, taggedResult, failureDescription(taggedResult));
        Ast emptyTag = assertInstanceOf(Ast.class, postgreSql.parseSingle("SELECT $$body$$"));
        Ast unicodeTag = assertInstanceOf(Ast.class, postgreSql.parseSingle("SELECT $行$value$行$"));

        assertEquals("SELECT " + literal,
                TestResultFactory.generatedSql(SqlGenerator.generate(tagged)));
        assertEquals("SELECT $$body$$",
                TestResultFactory.generatedSql(SqlGenerator.generate(emptyTag)));
        assertEquals("SELECT $行$value$行$",
                TestResultFactory.generatedSql(SqlGenerator.generate(unicodeTag)));
    }

    @Test
    void postgreSqlTreatsOrdinaryStringBackslashAsLiteral() {
        String sql = "SELECT 'a\\b''c'";
        Ast ast = assertInstanceOf(Ast.class, postgreSql.parseSingle(sql));
        assertEquals(sql, TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    @Test
    void postgreSqlRejectsCurrencySymbolInDollarQuoteTag() {
        ParseError error = assertInstanceOf(ParseError.class,
                postgreSql.parseSingle("SELECT $a¢b$x$a¢b$"));
        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(7, error.offset());
    }

    @Test
    void postgreSqlRejectsUnclosedDollarQuoteAtOpening() {
        ParseError error = assertInstanceOf(ParseError.class, postgreSql.parseSingle("SELECT $tag$body"));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(7, error.offset());
    }

    @Test
    void mysqlRejectsDollarQuotedStringAtOpening() {
        ParseError error = assertInstanceOf(ParseError.class, mySql.parseSingle("SELECT $$body$$"));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(7, error.offset());
    }

    @Test
    void unterminatedOrdinaryStringsProducePositionedSyntaxErrors() {
        ParseError postgres = assertInstanceOf(ParseError.class,
                postgreSql.parseSingle("SELECT 'unterminated"));
        ParseError mysql = assertInstanceOf(ParseError.class,
                mySql.parseSingle("SELECT 'unterminated"));

        assertEquals(ParseErrorKind.SYNTAX, postgres.kind());
        assertEquals(7, postgres.offset());
        assertEquals(ParseErrorKind.SYNTAX, mysql.kind());
        assertEquals(7, mysql.offset());
    }

    @Test
    void trailingCommentAfterSingleStatementSemicolonIsIgnored() {
        Ast ast = assertInstanceOf(Ast.class, postgreSql.parseSingle("SELECT 1; -- done"));

        assertEquals("SELECT 1", TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    private String failureDescription(ParseResult result) {
        return result instanceof ParseError error ? error.reason() + " at " + error.offset() : "unexpected result";
    }
}
