package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.UpdateStatement;
import java.util.List;
import org.junit.jupiter.api.Test;

class GenerationTraversalContractTest {
    @Test
    void returningDialectViolationWinsOverInsertShapeViolation() {
        InsertStatement statement = InsertStatement.of(Table.of("account", null));
        statement.addReturning(Expression.identifier(null, "id"));

        GenerationError error = assertInstanceOf(GenerationError.class,
                SqlGenerator.generate(new Ast(Dialect.MYSQL_8_4, statement)));

        assertEquals("RETURNING is only supported by PostgreSQL", error.reason());
        assertEquals(List.of("ast", "statement.insert", "returning[0]"), error.constructPath());
    }

    @Test
    void unsupportedLimitWinsOverUpdateShapeViolation() {
        UpdateStatement statement = UpdateStatement.of(Table.of("account", null));
        statement.limit(Expression.numericLiteral("1"));

        GenerationError error = assertInstanceOf(GenerationError.class,
                SqlGenerator.generate(new Ast(Dialect.POSTGRESQL_18, statement)));

        assertEquals("LIMIT is only supported by MySQL", error.reason());
        assertEquals(List.of("ast", "statement.update", "limit"), error.constructPath());
    }

    @Test
    void postgresAcceptsReturningBeforeValidatingInsertShape() {
        InsertStatement statement = InsertStatement.of(Table.of("account", null));
        statement.addReturning(Expression.identifier(null, "id"));

        GenerationError error = assertInstanceOf(GenerationError.class,
                SqlGenerator.generate(new Ast(Dialect.POSTGRESQL_18, statement)));

        assertEquals("insert must define VALUES rows or a source query", error.reason());
        assertEquals(List.of("ast", "statement.insert"), error.constructPath());
    }

    @Test
    void returningDialectViolationWinsOverDeleteDialectViolation() {
        DeleteStatement statement = DeleteStatement.of(Table.of("account", null));
        statement.limit(Expression.numericLiteral("1"));
        statement.addReturning(Expression.identifier(null, "id"));

        GenerationError error = assertInstanceOf(GenerationError.class,
                SqlGenerator.generate(new Ast(Dialect.MYSQL_8_4, statement)));

        assertEquals("RETURNING is only supported by PostgreSQL", error.reason());
        assertEquals(List.of("ast", "statement.delete", "returning[0]"), error.constructPath());
    }
}
