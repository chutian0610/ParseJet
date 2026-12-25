package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.DerivedTable;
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
        body.addItem(SelectItem.of(Expression.subquery(Query.of(SelectBody.of(false)))));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new Ast(Dialect.POSTGRESQL_18, SelectStatement.of(Query.of(body))));

        assertEquals("select item list must not be empty", error.getMessage());

        var derivedBody = SelectBody.of(false);
        derivedBody.addItem(SelectItem.of(Expression.numericLiteral("1")));
        derivedBody.from(DerivedTable.of(Query.of(SelectBody.of(false)), "source"));

        assertThrows(IllegalArgumentException.class,
                () -> new Ast(Dialect.POSTGRESQL_18,
                        SelectStatement.of(Query.of(derivedBody))));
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
