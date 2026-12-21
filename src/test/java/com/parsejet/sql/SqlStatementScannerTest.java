package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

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

        var bounds = scanner.scanStatementBounds(sql, 0);

        assertEquals(new SqlStatementScanner.StatementBounds(15, 23, 23), bounds);
    }

    @Test
    void classifiesSupportedStatementsAndUnsupportedCteTargets() {
        SqlStatementScanner scanner = new SqlStatementScanner(Dialect.POSTGRESQL_18);
        String supported = "SELECT 1";
        String unsupported = "WITH entries AS (SELECT 1) DELETE FROM entries";

        assertNull(scanner.classifyUnsupportedStatement(
                supported, scanner.scanStatementBounds(supported, 0)));

        var unsupportedStatement = scanner.classifyUnsupportedStatement(
                unsupported, scanner.scanStatementBounds(unsupported, 0));

        assertEquals(UnsupportedStatementFamily.OTHER_UNSUPPORTED, unsupportedStatement.family());
        assertEquals(unsupported.indexOf("DELETE"), unsupportedStatement.offset());
    }
}
