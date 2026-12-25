package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.UpdateStatement;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class AstShapeOwnershipCharacterizationTest {
    @ParameterizedTest
    @MethodSource("generationShapeFailures")
    void generationOwnsShapeFailuresBeforeTheOwnershipMigration(
            Ast ast, String reason, List<String> constructPath) {
        GenerationResult result = SqlGenerator.generate(ast);

        GenerationError error = assertInstanceOf(GenerationError.class, result);

        assertEquals(reason, error.reason());
        assertEquals(constructPath, error.constructPath());
    }

    private static Stream<Arguments> generationShapeFailures() {
        Ast emptySelect = new Ast(Dialect.POSTGRESQL_18,
                SelectStatement.of(Query.of(SelectBody.of(false))));
        Ast insertWithoutSource = new Ast(Dialect.POSTGRESQL_18,
                InsertStatement.of(Table.of("account", null)));
        Ast emptyValuesRow = new Ast(Dialect.POSTGRESQL_18,
                InsertStatement.of(Table.of("account", null)));
        ((InsertStatement) emptyValuesRow.asStatement()).addValueRow(List.of());
        Ast updateWithoutAssignments = new Ast(Dialect.POSTGRESQL_18,
                UpdateStatement.of(Table.of("account", null)));
        Ast blankAssignmentColumn = new Ast(Dialect.POSTGRESQL_18,
                UpdateStatement.of(Table.of("account", null)));
        ((UpdateStatement) blankAssignmentColumn.asStatement()).addAssignment(
                new UpdateStatement.Assignment("  ", Expression.numericLiteral("1")));
        Ast emptyCase = shape(Expression.caseExpression(null, List.of(), null));
        Ast emptyInList = shape(Expression.in(Expression.numericLiteral("1"), List.of(), false));

        return Stream.of(
                Arguments.arguments(emptySelect, "select item list must not be empty",
                        List.of("ast", "statement.select", "query", "query.body",
                                "select", "items")),
                Arguments.arguments(insertWithoutSource,
                        "insert must define VALUES rows or a source query",
                        List.of("ast", "statement.insert")),
                Arguments.arguments(emptyValuesRow, "insert VALUES row must not be empty",
                        List.of("ast", "statement.insert", "values[0]")),
                Arguments.arguments(updateWithoutAssignments,
                        "assignment list must not be empty",
                        List.of("ast", "statement.update", "assignments")),
                Arguments.arguments(blankAssignmentColumn,
                        "assignment column must not be blank",
                        List.of("ast", "statement.update", "assignments[0]")),
                Arguments.arguments(emptyCase, "CASE must define WHEN clauses",
                        List.of("ast", "statement.select", "query", "query.body",
                                "select", "items[0]", "whenClauses")),
                Arguments.arguments(emptyInList, "IN value list must not be empty",
                        List.of("ast", "statement.select", "query", "query.body",
                                "select", "items[0]", "predicate.values")));
    }

    private static Ast shape(Expression expression) {
        var body = SelectBody.of(false);
        body.addItem(com.parsejet.sql.ast.SelectItem.of(expression));
        return new Ast(Dialect.POSTGRESQL_18,
                SelectStatement.of(Query.of(body)));
    }
}
