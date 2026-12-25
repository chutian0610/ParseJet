package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.DerivedTable;
import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.SetOperation;
import com.parsejet.sql.ast.Statement;
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.UpdateStatement;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class AstShapeOwnershipTest {
    @ParameterizedTest
    @MethodSource("completionShapeFailures")
    void astCompletionValidatesShapeAtTheOwningStatement(Statement statement, String reason) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new Ast(Dialect.POSTGRESQL_18, statement));

        assertEquals(reason, error.getMessage());
    }

    private static Stream<Arguments> completionShapeFailures() {
        Statement emptySelect = select();
        Statement insertWithoutSource = InsertStatement.of(Table.of("account", null));
        Statement updateWithoutAssignments = UpdateStatement.of(Table.of("account", null));

        return Stream.of(
                Arguments.arguments(emptySelect, "select item list must not be empty"),
                Arguments.arguments(insertWithoutSource,
                        "insert must define VALUES rows or a source query"),
                Arguments.arguments(updateWithoutAssignments,
                        "assignment list must not be empty"));
    }

    @Test
    void queryMutationCannotMakeACompletedBodyIncomplete() {
        Query query = Query.of(selectBody());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> query.body(SelectBody.of(false)));

        assertEquals("body must remain shape-complete", error.getMessage());
    }

    @Test
    void setOperationMutationCannotMakeACompletedSideIncomplete() {
        SetOperation operation = SetOperation.of("UNION", null, selectBody(), selectBody());

        assertThrows(IllegalArgumentException.class,
                () -> operation.left(SelectBody.of(false)));
        assertThrows(IllegalArgumentException.class,
                () -> operation.right(SelectBody.of(false)));
    }

    @Test
    void completedQueryRejectsAnIncompleteAddedCte() {
        Ast parsed = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("WITH cte AS (SELECT 1) SELECT * FROM cte"));
        Query query = parsed.asSelectStatement().query();

        assertThrows(IllegalArgumentException.class,
                () -> query.addCte(Cte.of("broken", Query.of(SelectBody.of(false)))));
    }

    @Test
    void nestedQueryShapesCompleteAtTheAstSeam() {
        var body = SelectBody.of(false);
        body.from(DerivedTable.of(Query.of(SelectBody.of(false)), "source"));
        body.addItem(SelectItem.of(Expression.numericLiteral("1")));
        assertThrows(IllegalArgumentException.class, () -> new Ast(Dialect.POSTGRESQL_18,
                SelectStatement.of(Query.of(body))));

        var derivedBody = SelectBody.of(false);
        derivedBody.from(DerivedTable.of(Query.of(SelectBody.of(false)), "source"));
        derivedBody.addItem(SelectItem.of(Expression.numericLiteral("1")));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new Ast(Dialect.POSTGRESQL_18,
                        SelectStatement.of(Query.of(derivedBody))));
        assertEquals("select item list must not be empty", error.getMessage());

        assertThrows(IllegalArgumentException.class,
                () -> new Ast(Dialect.POSTGRESQL_18,
                        SelectStatement.of(Query.of(derivedBody))));
    }

    @Test
    void completedParsedAstRejectsIncompleteAddedSubtrees() {
        Ast parsedSelect = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("SELECT 1"));
        SelectBody selectBody = (SelectBody) parsedSelect
                .asSelectStatement().query().body();

        IllegalArgumentException selectError = assertThrows(IllegalArgumentException.class,
                () -> selectBody.addItem(SelectItem.of(Expression.subquery(
                        Query.of(SelectBody.of(false))))));
        assertEquals("select item must remain shape-complete", selectError.getMessage());

        Ast parsedInsert = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("INSERT INTO account VALUES (1)"));
        InsertStatement insert = (InsertStatement) parsedInsert.asStatement();
        IllegalArgumentException insertError = assertThrows(IllegalArgumentException.class,
                () -> insert.addReturning(Expression.subquery(Query.of(SelectBody.of(false)))));
        assertEquals("returning expression must remain shape-complete",
                insertError.getMessage());

        Ast parsedUpdate = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("UPDATE account SET status = 'active' WHERE id = 1"));
        UpdateStatement update = (UpdateStatement) parsedUpdate.asStatement();
        IllegalArgumentException updateError = assertThrows(IllegalArgumentException.class,
                () -> update.setAssignment(0, new UpdateStatement.Assignment("status",
                        Expression.subquery(Query.of(SelectBody.of(false))))));
        assertEquals("assignment value must remain shape-complete", updateError.getMessage());

        Ast parsedDelete = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("DELETE FROM account WHERE id = 1"));
        DeleteStatement delete = (DeleteStatement) parsedDelete.asStatement();
        IllegalArgumentException deleteError = assertThrows(IllegalArgumentException.class,
                () -> delete.where(Expression.subquery(Query.of(SelectBody.of(false)))));
        assertEquals("where must remain shape-complete", deleteError.getMessage());
    }

    @Test
    void completedInsertSourceQueryCannotDecay() {
        Ast parsedInsert = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("INSERT INTO account (id) SELECT id FROM account"));
        InsertStatement insert = (InsertStatement) parsedInsert.asStatement();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> insert.query(Query.of(SelectBody.of(false))));

        assertEquals("source query must remain shape-complete", error.getMessage());
    }

    @Test
    void replaceWithCannotBypassCompletedExpressionGuards() {
        Ast parsedCase = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("SELECT CASE WHEN 1 THEN 2 ELSE 3 END"));
        SelectBody caseBody = (SelectBody) parsedCase
                .asSelectStatement().query().body();
        var caseExpression = (Expression.Case)
                caseBody.items().get(0).expression();

        IllegalArgumentException caseError = assertThrows(IllegalArgumentException.class,
                () -> caseExpression.defaultValue().orElseThrow().replaceWith(
                        Expression.subquery(Query.of(SelectBody.of(false)))));
        assertEquals("expression must remain shape-complete", caseError.getMessage());
        Expression priorDefaultValue = caseExpression.defaultValue().orElseThrow();
        assertTrue(priorDefaultValue.isOwnedBy(caseExpression));
        assertEquals("SELECT CASE WHEN 1 THEN 2 ELSE 3 END",
                assertInstanceOf(GeneratedSql.class,
                        SqlGenerator.generate(parsedCase)).text());

        Ast parsedWindow = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("SELECT count(1) OVER (ORDER BY 1) FROM account"));
        SelectBody windowBody = (SelectBody) parsedWindow
                .asSelectStatement().query().body();
        var function = (Expression.Function) windowBody.items().get(0).expression();
        var orderExpression = function.window().orElseThrow()
                .orderBy().get(0).expression();

        IllegalArgumentException windowError = assertThrows(IllegalArgumentException.class,
                () -> orderExpression.replaceWith(
                        Expression.subquery(Query.of(SelectBody.of(false)))));
        assertEquals("order expression must remain shape-complete", windowError.getMessage());
        assertTrue(orderExpression.isOwnedBy(function));
        assertEquals("SELECT count(1) OVER (ORDER BY 1) FROM account",
                assertInstanceOf(GeneratedSql.class,
                        SqlGenerator.generate(parsedWindow)).text());
    }

    @Test
    void astCompletionRecursesIntoDmlOwnedExpressions() {
        SelectBody castBody = SelectBody.of(false);
        castBody.addItem(SelectItem.of(Expression.cast(
                Expression.subquery(Query.of(SelectBody.of(false))), "integer")));
        assertThrows(IllegalArgumentException.class,
                () -> new Ast(Dialect.POSTGRESQL_18,
                        SelectStatement.of(Query.of(castBody))));

        InsertStatement insert = InsertStatement.of(Table.of("account", null));
        insert.addValueRow(List.of(Expression.subquery(Query.of(SelectBody.of(false)))));
        assertThrows(IllegalArgumentException.class,
                () -> new Ast(Dialect.POSTGRESQL_18, insert));

        UpdateStatement update = UpdateStatement.of(Table.of("account", null));
        update.addAssignment(new UpdateStatement.Assignment("status",
                Expression.subquery(Query.of(SelectBody.of(false)))));
        assertThrows(IllegalArgumentException.class,
                () -> new Ast(Dialect.POSTGRESQL_18, update));
    }

    @Test
    void insertSourceMutationsAreMutuallyExclusive() {
        InsertStatement withRows = InsertStatement.of(Table.of("account", null));
        withRows.addValueRow(List.of(Expression.numericLiteral("1")));
        assertThrows(IllegalArgumentException.class,
                () -> withRows.query(Query.of(selectBody())));

        InsertStatement withQuery = InsertStatement.of(Table.of("account", null));
        withQuery.query(Query.of(selectBody()));
        assertThrows(IllegalArgumentException.class,
                () -> withQuery.addValueRow(List.of(Expression.numericLiteral("1"))));
        assertThrows(IllegalArgumentException.class, () -> withQuery.query(null));
    }

    @Test
    void insertRowsAndSourceQueryRejectConflictAndEmptyRows() {
        InsertStatement statement = InsertStatement.of(Table.of("account", null));
        statement.addValueRow(List.of(Expression.numericLiteral("1")));

        assertThrows(IllegalArgumentException.class, () -> statement.query(Query.of(selectBody())));
        assertThrows(IllegalArgumentException.class,
                () -> InsertStatement.of(Table.of("account", null)).addValueRow(List.of()));
    }

    @Test
    void assignmentConstructorRejectsBlankColumns() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new UpdateStatement.Assignment("  ", Expression.numericLiteral("1")));

        assertEquals("assignment column must not be blank", error.getMessage());
    }

    @Test
    void caseAndInFactoriesRejectEmptyShape() {
        assertThrows(IllegalArgumentException.class,
                () -> Expression.caseExpression(null, List.of(), null));
        assertThrows(IllegalArgumentException.class,
                () -> Expression.in(Expression.numericLiteral("1"), List.of(), false));
    }

    @Test
    void inValuesRemainNonEmptyAndCannotMixWithASubquery() {
        var in = (Expression.Predicate) Expression.in(Expression.numericLiteral("1"),
                List.of(Expression.numericLiteral("2")), false);

        assertThrows(IllegalArgumentException.class, () -> in.removeValue(0));

        var inSubquery = (Expression.Predicate) Expression.inSubquery(
                Expression.numericLiteral("1"), Query.of(selectBody()), false);
        assertThrows(IllegalArgumentException.class,
                () -> inSubquery.addValue(Expression.numericLiteral("2")));
        assertThrows(IllegalArgumentException.class,
                () -> inSubquery.setValue(0, Expression.numericLiteral("2")));
        assertThrows(IllegalArgumentException.class, () -> inSubquery.removeValue(0));
    }

    private static SelectStatement select() {
        return SelectStatement.of(Query.of(SelectBody.of(false)));
    }

    private static SelectBody selectBody() {
        SelectBody body = SelectBody.of(false);
        body.addItem(SelectItem.of(Expression.numericLiteral("1")));
        return body;
    }
}
