package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.SelectStatement;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class MultiStatementParsingTest {
    @Test
    void parsesOrderedStatementsWithStableBoundaries() {
        String sql = "SELECT 1; SELECT 2";

        MultiStatementResult result = SqlParser.postgreSql18().parseAll(sql);

        MultiStatementAst ast = assertInstanceOf(MultiStatementAst.class, result);
        List<ParsedStatement> statements = ast.statements();
        assertEquals(2, statements.size());

        ParsedStatement first = statements.get(0);
        assertEquals(0, first.statementIndex());
        Ast firstAst = first.ast();
        assertEquals(Dialect.POSTGRESQL_18, firstAst.dialect());
        assertEquals(StatementKind.SELECT, firstAst.kind());
        assertEquals(0, first.startOffset());
        assertEquals(8, first.endOffset());
        assertInstanceOf(SelectStatement.class, firstAst.asStatement());

        ParsedStatement second = statements.get(1);
        assertEquals(1, second.statementIndex());
        assertEquals(Dialect.POSTGRESQL_18, second.ast().dialect());
        assertEquals(StatementKind.SELECT, second.ast().kind());
        assertEquals(10, second.startOffset());
        assertEquals(18, second.endOffset());
    }

    @Test
    void derivesStatementMetadataOnlyThroughTheAst() {
        String sql = "INSERT INTO audit (id) VALUES (1); DELETE FROM audit WHERE id = 1";

        MultiStatementAst ast = assertInstanceOf(MultiStatementAst.class,
                SqlParser.postgreSql18().parseAll(sql));

        Ast insertAst = ast.statements().get(0).ast();
        Ast deleteAst = ast.statements().get(1).ast();
        assertEquals(StatementKind.INSERT, insertAst.kind());
        assertInstanceOf(InsertStatement.class, insertAst.asStatement());
        assertEquals(StatementKind.DELETE, deleteAst.kind());
        assertInstanceOf(DeleteStatement.class, deleteAst.asStatement());
    }

    @Test
    void commentOnlyInputReportsAnEmptyStatementAtCommentOpening() {
        String sql = " /* PostgreSQL comment */";

        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll(sql));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(1, error.offset());
        assertEquals(Optional.of(0), error.statementIndex());
    }

    @Test
    void secondStatementFailureReportsTheCorrectStatementIndex() {
        String sql = "SELECT 1; SELECT 2 FROM";

        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll(sql));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(23, error.offset());
        assertEquals(Optional.of(1), error.statementIndex());
    }

    @Test
    void statementLimitReturnsAResourceFailureAtTheRejectedStatement() {
        ParseOptions options = ParseOptions.builder().maxStatements(1).build();
        String sql = "SELECT 1; SELECT 2";

        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll(sql, options));

        assertEquals(ParseErrorKind.RESOURCE_LIMIT, error.kind());
        assertEquals(10, error.offset());
        assertEquals(Optional.of(1), error.statementIndex());
    }

    @Test
    void semicolonsInsidePostgreSqlLexicalFormsDoNotSplitStatements() {
        String sql = "SELECT 'a;b' AS a, $tag$;$tag$ AS b; SELECT 2";

        MultiStatementAst ast = assertInstanceOf(MultiStatementAst.class,
                SqlParser.postgreSql18().parseAll(sql));

        assertEquals(2, ast.statements().size());
        assertEquals(StatementKind.SELECT, ast.statements().get(0).ast().kind());
        assertEquals(0, ast.statements().get(0).startOffset());
        assertEquals(35, ast.statements().get(0).endOffset());
        assertEquals(37, ast.statements().get(1).startOffset());
        assertEquals(45, ast.statements().get(1).endOffset());
    }

    @Test
    void commentsBetweenStatementsDoNotConsumeIndexes() {
        String sql = "SELECT 1; /* between */ SELECT 2";

        MultiStatementAst ast = assertInstanceOf(MultiStatementAst.class,
                SqlParser.postgreSql18().parseAll(sql));

        assertEquals(2, ast.statements().size());
        assertEquals(0, ast.statements().get(0).statementIndex());
        assertEquals(1, ast.statements().get(1).statementIndex());
        assertEquals(24, ast.statements().get(1).startOffset());
        assertEquals(32, ast.statements().get(1).endOffset());
    }

    @Test
    void trailingWhitespaceCommentsAndTerminatorAreExcludedFromBoundaries() {
        String sql = "SELECT 1   /* trailing */ ;";

        MultiStatementAst ast = assertInstanceOf(MultiStatementAst.class,
                SqlParser.postgreSql18().parseAll(sql));

        assertEquals(1, ast.statements().size());
        assertEquals(0, ast.statements().get(0).startOffset());
        assertEquals(8, ast.statements().get(0).endOffset());
    }

    @Test
    void emptyInputReportsAnEmptyStatement() {
        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll(""));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(0, error.offset());
        assertEquals(Optional.of(0), error.statementIndex());
    }

    @Test
    void rejectsNullSqlAndOptionsAsApiContractFailures() {
        assertThrows(IllegalArgumentException.class, () -> SqlParser.postgreSql18().parseAll(null));
        assertThrows(IllegalArgumentException.class, () -> SqlParser.postgreSql18().parseAll(null,
                ParseOptions.builder().build()));
        assertThrows(IllegalArgumentException.class, () -> SqlParser.postgreSql18().parseAll("SELECT 1", null));
    }

    @Test
    void extraAndConsecutiveSemicolonsAreSyntaxFailures() {
        ParseError extra = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll("SELECT 1;; SELECT 2"));
        assertEquals(ParseErrorKind.SYNTAX, extra.kind());
        assertEquals(9, extra.offset());
        assertEquals(Optional.of(1), extra.statementIndex());

        ParseError consecutive = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll("SELECT 1; ; SELECT 2"));
        assertEquals(ParseErrorKind.SYNTAX, consecutive.kind());
        assertEquals(10, consecutive.offset());
        assertEquals(Optional.of(1), consecutive.statementIndex());
    }

    @Test
    void extraTokensWithinStatementBoundaryAreSyntaxFailures() {
        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll("SELECT 1 SELECT 2"));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(16, error.offset());
        assertEquals(Optional.of(0), error.statementIndex());
    }

    @Test
    void lexicalFailureDuringBoundaryScanStopsAtTheCorrectIndex() {
        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll("SELECT 1; SELECT $tag$unterminated"));

        assertEquals(ParseErrorKind.SYNTAX, error.kind());
        assertEquals(17, error.offset());
        assertEquals(Optional.of(1), error.statementIndex());
    }

    @Test
    @Timeout(5)
    void inputLimitReturnsAResourceFailureForTheWholeBatch() {
        ParseOptions options = ParseOptions.builder().maxInputLength(10).build();

        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.postgreSql18().parseAll("SELECT 12345", options));

        assertEquals(ParseErrorKind.RESOURCE_LIMIT, error.kind());
        assertEquals(0, error.offset());
        assertEquals(Optional.of(0), error.statementIndex());
    }

    @Test
    void unsupportedConstructFailureStopsTheBatchAtTheCorrectIndex() {
        String sql = "UPDATE account SET status = 'open' RETURNING id; SELECT 1";

        ParseError error = assertInstanceOf(ParseError.class,
                SqlParser.mySql84().parseAll(sql));

        assertEquals("RETURNING is only supported by PostgreSQL", error.reason());
        assertEquals(35, error.offset());
        assertEquals(Optional.of(0), error.statementIndex());
    }

    @Test
    void nestingDepthResetsForEachStatement() {
        ParseOptions options = ParseOptions.builder().maxNestingDepth(4).build();
        String sql = "SELECT (SELECT 1); SELECT (SELECT 2)";

        MultiStatementAst ast = assertInstanceOf(MultiStatementAst.class,
                SqlParser.postgreSql18().parseAll(sql, options));

        assertEquals(2, ast.statements().size());
    }
}
