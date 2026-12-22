package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class TestResultFactoryTest {
    @Test
    void generatedSqlReturnsSuccessfulText() {
        assertEquals("SELECT 1", TestResultFactory.generatedSql(
                new GeneratedSql("SELECT 1")));
    }

    @Test
    void generatedSqlFailureExposesStructuredError() {
        GenerationError error = new GenerationError(
                "RETURNING is only supported by PostgreSQL",
                List.of("ast", "statement.insert", "returning[0]"),
                Dialect.MYSQL_8_4);

        AssertionError failure = assertThrows(AssertionError.class,
                () -> TestResultFactory.generatedSql(error));

        assertTrue(failure.getMessage().contains(error.reason()));
        assertTrue(failure.getMessage().contains(error.constructPath().toString()));
    }
}
