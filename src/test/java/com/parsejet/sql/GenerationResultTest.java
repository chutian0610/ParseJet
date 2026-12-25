package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.InsertStatement;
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
        ((InsertStatement) mysqlInsert.asStatement())
                .addReturning(Expression.identifier(null, "id"));
        Ast mysqlUpdate = assertInstanceOf(Ast.class, SqlParser.mySql84()
                .parseSingle("UPDATE account SET status = 'open' WHERE id = 7"));
        ((UpdateStatement) mysqlUpdate.asStatement())
                .addReturning(Expression.identifier(null, "id"));
        Ast mysqlDelete = assertInstanceOf(Ast.class, SqlParser.mySql84()
                .parseSingle("DELETE FROM account WHERE id = 7"));
        ((DeleteStatement) mysqlDelete.asStatement())
                .addReturning(Expression.identifier(null, "id"));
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

}
