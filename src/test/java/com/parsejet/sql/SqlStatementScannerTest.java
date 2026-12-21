package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

class SqlStatementScannerTest {
    @Test
    void statementScannerRemainsPackagePrivate() {
        assertFalse(Modifier.isPublic(SqlStatementScanner.class.getModifiers()));
    }

    @Test
    void scansBoundsIncludingLexicalPrefixesAndTerminators() {
        SqlStatementScanner scanner = new SqlStatementScanner(Dialect.POSTGRESQL_18);
        String sql = "  /* prefix */ SELECT 1; SELECT 2";

        var result = scanner.scanAll(sql);
        var success = assertInstanceOf(SqlStatementScanner.StatementScanResult.Success.class, result);

        assertEquals(2, success.plans().size());
        var first = success.plans().get(0);
        assertEquals(15, first.startOffset());
        assertEquals(23, first.endOffset());
        assertEquals(23, first.terminatorOffset());
        assertEquals("SELECT 1", first.statementText());
    }

    @Test
    void classifiesSupportedStatementsAndUnsupportedCteTargets() {
        SqlStatementScanner scanner = new SqlStatementScanner(Dialect.POSTGRESQL_18);
        String supported = "SELECT 1";
        String unsupported = "WITH entries AS (SELECT 1) DELETE FROM entries";

        var supportedResult = assertInstanceOf(
                SqlStatementScanner.StatementScanResult.Success.class, scanner.scanAll(supported));
        assertNull(supportedResult.plans().get(0).unsupportedFamily());

        var unsupportedResult = assertInstanceOf(
                SqlStatementScanner.StatementScanResult.Success.class, scanner.scanAll(unsupported));
        var plan = unsupportedResult.plans().get(0);

        assertEquals(UnsupportedStatementFamily.OTHER_UNSUPPORTED, plan.unsupportedFamily());
        assertEquals(unsupported.indexOf("DELETE"), plan.unsupportedOffset());
    }

    @Test
    void emptyInputProducesErrorWithZeroOffset() {
        SqlStatementScanner scanner = new SqlStatementScanner(Dialect.POSTGRESQL_18);

        var result = scanner.scanAll("");

        var failure = assertInstanceOf(SqlStatementScanner.StatementScanResult.Failure.class, result);
        assertEquals(ParseErrorKind.SYNTAX, failure.error().kind());
        assertEquals(0, failure.error().offset());
    }

    @Test
    void emptyStatementWithTerminatorProducesError() {
        SqlStatementScanner scanner = new SqlStatementScanner(Dialect.POSTGRESQL_18);
        String sql = "SELECT 1;; SELECT 2";

        var result = scanner.scanAll(sql);

        var failure = assertInstanceOf(SqlStatementScanner.StatementScanResult.Failure.class, result);
        assertEquals("empty statement", failure.error().reason());
    }

    @Test
    void trailingWhitespaceAfterLastStatementIsNotAnError() {
        SqlStatementScanner scanner = new SqlStatementScanner(Dialect.POSTGRESQL_18);
        String sql = "SELECT 1  ";

        var result = scanner.scanAll(sql);

        var success = assertInstanceOf(SqlStatementScanner.StatementScanResult.Success.class, result);
        assertEquals(1, success.plans().size());
    }
}
