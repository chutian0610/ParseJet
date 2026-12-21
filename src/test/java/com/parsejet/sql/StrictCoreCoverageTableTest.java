package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class StrictCoreCoverageTableTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("supportedStatements")
    void executesStrictCoreCoverageTable(String name, SqlParser parser,
            String sql, StatementKind kind) {
        Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(sql));

        assertEquals(kind, ast.kind());
        assertEquals(sql, TestResultFactory.sql(ast.dialect(), ast.asStatement()));
    }

    private static Stream<Arguments> supportedStatements() {
        return Stream.of(
                Arguments.of("PostgreSQL SELECT", SqlParser.postgreSql18(),
                        "SELECT id FROM account", StatementKind.SELECT),
                Arguments.of("PostgreSQL WITH SELECT", SqlParser.postgreSql18(),
                        "WITH recent AS (SELECT 1 AS id) SELECT id FROM recent",
                        StatementKind.SELECT),
                Arguments.of("PostgreSQL INSERT", SqlParser.postgreSql18(),
                        "INSERT INTO account (id) VALUES (1)", StatementKind.INSERT),
                Arguments.of("PostgreSQL UPDATE", SqlParser.postgreSql18(),
                        "UPDATE account SET name = 'Ada'", StatementKind.UPDATE),
                Arguments.of("PostgreSQL DELETE", SqlParser.postgreSql18(),
                        "DELETE FROM account WHERE id = 1", StatementKind.DELETE),
                Arguments.of("MySQL SELECT", SqlParser.mySql84(),
                        "SELECT id FROM account", StatementKind.SELECT),
                Arguments.of("MySQL WITH SELECT", SqlParser.mySql84(),
                        "WITH recent AS (SELECT 1 AS id) SELECT id FROM recent",
                        StatementKind.SELECT),
                Arguments.of("MySQL INSERT", SqlParser.mySql84(),
                        "INSERT INTO account (id) VALUES (1)", StatementKind.INSERT),
                Arguments.of("MySQL UPDATE", SqlParser.mySql84(),
                        "UPDATE account SET name = 'Ada'", StatementKind.UPDATE),
                Arguments.of("MySQL DELETE", SqlParser.mySql84(),
                        "DELETE FROM account WHERE id = 1", StatementKind.DELETE)
        );
    }
}
