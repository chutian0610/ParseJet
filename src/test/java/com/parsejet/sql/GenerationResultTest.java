package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.UpdateStatement;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class GenerationResultTest {
    @Test
    void exposesGeneratedSqlThroughStructuredResult() {
        Ast ast = assertInstanceOf(Ast.class, SqlParser.postgreSql18().parseSingle("SELECT 1"));

        GenerationResult result = SqlGenerator.generate(ast);

        assertEquals("SELECT 1", assertInstanceOf(GeneratedSql.class, result).text());
    }

    @ParameterizedTest
    @MethodSource("dialectViolations")
    void returnsStructuredErrorsForDialectViolations(
            Ast ast, String reason, List<String> constructPath) {
        GenerationResult result = SqlGenerator.generate(ast);

        GenerationError error = assertInstanceOf(GenerationError.class, result);

        assertEquals(reason, error.reason());
        assertEquals(ast.dialect(), error.dialect());
        assertEquals(constructPath, error.constructPath());
        assertThrows(UnsupportedOperationException.class,
                () -> error.constructPath().add("mutation"));
    }

    private static Stream<Arguments> dialectViolations() {
        Ast mysqlInsert = assertInstanceOf(Ast.class, SqlParser.mySql84()
                .parseSingle("INSERT INTO account (id) VALUES (1)"));
        ((InsertStatement) mysqlInsert.asStatement()).returning()
                .add(Expression.identifier(null, "id"));
        Ast mysqlUpdate = assertInstanceOf(Ast.class, SqlParser.mySql84()
                .parseSingle("UPDATE account SET status = 'open' WHERE id = 7"));
        ((UpdateStatement) mysqlUpdate.asStatement()).returning()
                .add(Expression.identifier(null, "id"));
        Ast mysqlDelete = assertInstanceOf(Ast.class, SqlParser.mySql84()
                .parseSingle("DELETE FROM account WHERE id = 7"));
        ((DeleteStatement) mysqlDelete.asStatement()).returning()
                .add(Expression.identifier(null, "id"));
        Ast postgresUpdate = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("UPDATE account SET status = 'open' WHERE id = 7"));
        ((UpdateStatement) postgresUpdate.asStatement())
                .limit(Expression.numericLiteral("1"));
        Ast postgresDelete = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("DELETE FROM account WHERE id = 7"));
        ((DeleteStatement) postgresDelete.asStatement())
                .limit(Expression.numericLiteral("1"));

        return Stream.of(
                Arguments.arguments(mysqlInsert, "RETURNING is only supported by PostgreSQL",
                        List.of("ast", "statement.insert", "returning[0]")),
                Arguments.arguments(mysqlUpdate, "RETURNING is only supported by PostgreSQL",
                        List.of("ast", "statement.update", "returning[0]")),
                Arguments.arguments(mysqlDelete, "RETURNING is only supported by PostgreSQL",
                        List.of("ast", "statement.delete", "returning[0]")),
                Arguments.arguments(postgresUpdate, "LIMIT is only supported by MySQL",
                        List.of("ast", "statement.update", "limit")),
                Arguments.arguments(postgresDelete, "LIMIT is only supported by MySQL",
                        List.of("ast", "statement.delete", "limit")));
    }

    @Test
    void rejectsNullAstAsAnApiContractFailure() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> SqlGenerator.generate(null));

        assertEquals("ast must not be null", error.getMessage());
    }

    @ParameterizedTest
    @MethodSource("malformedAsts")
    void returnsStructuredErrorsForMalformedReachableAsts(
            Ast ast, String reason, List<String> constructPath) {
        GenerationResult result = SqlGenerator.generate(ast);

        GenerationError error = assertInstanceOf(GenerationError.class, result);
        assertEquals(reason, error.reason());
        assertEquals(Dialect.POSTGRESQL_18, error.dialect());
        assertEquals(constructPath, error.constructPath());
    }

    private static Stream<Arguments> malformedAsts() {
        Ast select = assertInstanceOf(Ast.class,
                SqlParser.postgreSql18().parseSingle("SELECT 1 FROM account"));
        ((SelectBody) select.asSelectStatement().query().body()).items().clear();
        Ast nestedCte = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("WITH c AS (SELECT 1) SELECT * FROM c"));
        ((SelectBody) ((SelectBody) nestedCte.asSelectStatement().query().body())
                .ctes().get(0).query().body()).items().clear();
        Ast nullSelectItem = assertInstanceOf(Ast.class,
                SqlParser.postgreSql18().parseSingle("SELECT 1"));
        ((SelectBody) nullSelectItem.asSelectStatement().query().body())
                .items().set(0, null);
        Ast insert = assertInstanceOf(Ast.class,
                SqlParser.postgreSql18().parseSingle("INSERT INTO account (id) VALUES (1)"));
        ((InsertStatement) insert.asStatement()).values().clear();
        Ast insertValuesAndQuery = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("INSERT INTO account (id) VALUES (1)"));
        ((InsertStatement) insertValuesAndQuery.asStatement()).query(Query.of(SelectBody.of(false)));
        Ast duplicateCtes = assertInstanceOf(Ast.class, SqlParser.postgreSql18()
                .parseSingle("WITH c AS (SELECT 1) SELECT * FROM c"));
        ((SelectBody) duplicateCtes.asSelectStatement().query().body()).items().clear();
        SelectBody duplicateCteBody = SelectBody.of(false);
        duplicateCteBody.items().add(SelectItem.star());
        duplicateCtes.asSelectStatement().query().ctes()
                .add(Cte.of("d", Query.of(duplicateCteBody)));
        Ast update = assertInstanceOf(Ast.class,
                SqlParser.postgreSql18().parseSingle("UPDATE account SET status = 'open' WHERE id = 7"));
        ((UpdateStatement) update.asStatement()).assignments().clear();
        Ast nullAssignment = assertInstanceOf(Ast.class,
                SqlParser.postgreSql18().parseSingle("UPDATE account SET status = 'open'"));
        ((UpdateStatement) nullAssignment.asStatement()).assignments().add(null);

        return Stream.of(
                Arguments.arguments(select, "select item list must not be empty",
                        List.of("ast", "statement.select", "query", "query.body",
                                "select", "items")),
                Arguments.arguments(nestedCte, "select item list must not be empty",
                        List.of("ast", "statement.select", "query", "query.body",
                                "select", "ctes[0]", "query.body", "select", "items")),
                Arguments.arguments(nullSelectItem, "select item must not be null",
                        List.of("ast", "statement.select", "query", "query.body",
                                "select", "items[0]")),
                Arguments.arguments(insert, "insert must define VALUES rows or a source query",
                        List.of("ast", "statement.insert")),
                Arguments.arguments(insertValuesAndQuery,
                        "insert must define either VALUES rows or a source query",
                        List.of("ast", "statement.insert", "values-or-query")),
                Arguments.arguments(duplicateCtes,
                        "query and body cannot both define CTEs",
                        List.of("ast", "statement.select", "query", "query.ctes")),
                Arguments.arguments(update, "assignment list must not be empty",
                        List.of("ast", "statement.update", "assignments")),
                Arguments.arguments(nullAssignment, "assignment must not be null",
                        List.of("ast", "statement.update", "assignments[1]")));
    }
}
