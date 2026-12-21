package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.Statement;
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.UpdateStatement;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class DmlCoverageTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("coverage")
    void executesDeclaredDmlCoverage(String name, DmlCase dmlCase) {
        if (dmlCase.expectAst()) {
            assertAst(dmlCase);
        } else {
            assertError(dmlCase);
        }
    }

    private static void assertAst(DmlCase dmlCase) {
        Ast ast = (Ast) dmlCase.parser().parseSingle(dmlCase.sql());

        assertEquals(dmlCase.normalized(),
                TestResultFactory.sql(ast.dialect(), ast.asStatement()));
        dmlCase.rewrite().accept(ast);
        assertEquals(dmlCase.rewritten(),
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }

    private static void assertError(DmlCase dmlCase) {
        ParseError error = assertInstanceOf(
                ParseError.class, dmlCase.parser().parseSingle(dmlCase.sql()));

        assertEquals(dmlCase.offset(), error.offset());
        assertEquals(dmlCase.reason(), error.reason());
    }

    private static Stream<org.junit.jupiter.params.provider.Arguments> coverage() {
        return Stream.of(
                org.junit.jupiter.params.provider.Arguments.of(
                        "PostgreSQL INSERT VALUES",
                        new DmlCase(
                                SqlParser.postgreSql18(),
                                "INSERT INTO account (id, name) VALUES (1, 'Ada'), (2, NULL)",
                                insert(
                                        Table.of("account", null),
                                        List.of("id", "name"),
                                        List.of(
                                                List.of(Expression.numericLiteral("1"),
                                                        Expression.stringLiteral("Ada",
                                                                Expression.QuoteStyle.SINGLE)),
                                                List.of(Expression.numericLiteral("2"),
                                                        Expression.nullLiteral()))),
                                "INSERT INTO account (id, name) VALUES (1, 'Ada'), (2, NULL)",
                                ast -> ((InsertStatement) ast.asStatement())
                                        .setColumn(1, "full_name"),
                                "INSERT INTO account (id, full_name) VALUES (1, 'Ada'), (2, NULL)")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "PostgreSQL INSERT SELECT",
                        new DmlCase(
                                SqlParser.postgreSql18(),
                                "INSERT INTO audit (id, name) SELECT id, name FROM account",
                                insertFromSelect(Table.of("audit", null), List.of("id", "name")),
                                "INSERT INTO audit (id, name) SELECT id, name FROM account",
                                ast -> {
                                    SelectBody body = (SelectBody) ((InsertStatement) ast.asStatement())
                                            .query().orElseThrow().body();
                                    body.setItem(1,
                                            SelectItem.of(Expression.identifier(null, "full_name")));
                                },
                                "INSERT INTO audit (id, name) SELECT id, full_name FROM account")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "PostgreSQL UPDATE RETURNING",
                        new DmlCase(
                                SqlParser.postgreSql18(),
                                "UPDATE account SET status = 'active' WHERE id = 7 RETURNING id",
                                update(
                                        Table.of("account", null),
                                        List.of(new UpdateStatement.Assignment("status", Expression.stringLiteral("active",
        Expression.QuoteStyle.SINGLE))),
                                        Expression.binary(
                                                Expression.identifier(null, "id"), "=",
                                                Expression.numericLiteral("7")),
                                        List.of(Expression.identifier(null, "id"))),
                                "UPDATE account SET status = 'active' WHERE id = 7 RETURNING id",
                                ast -> ((UpdateStatement) ast.asStatement())
                                        .where(Expression.nullLiteral()),
                                "UPDATE account SET status = 'active' WHERE NULL RETURNING id")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "PostgreSQL DELETE RETURNING",
                        new DmlCase(
                                SqlParser.postgreSql18(),
                                "DELETE FROM account WHERE status = 'closed' RETURNING id",
                                delete(
                                        Table.of("account", null),
                                        Expression.binary(
                                                Expression.identifier(null, "status"), "=",
                                                Expression.stringLiteral("closed",
                                                        Expression.QuoteStyle.SINGLE)),
                                        List.of(Expression.identifier(null, "id"))),
                                "DELETE FROM account WHERE status = 'closed' RETURNING id",
                                ast -> {
                                    DeleteStatement statement = (DeleteStatement) ast.asStatement();
                                    statement.returning(List.of(
                                            Expression.identifier(null, "full_name")));
                                },
                                "DELETE FROM account WHERE status = 'closed' RETURNING full_name")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MySQL INSERT VALUES",
                        new DmlCase(
                                SqlParser.mySql84(),
                                "INSERT INTO `order` (id, name) VALUES (1, 'Ada')",
                                insert(
                                        Table.of("`order`", null),
                                        List.of("id", "name"),
                                        List.of(List.of(Expression.numericLiteral("1"),
                                                Expression.stringLiteral("Ada",
                                                        Expression.QuoteStyle.SINGLE)))),
                                "INSERT INTO `order` (id, name) VALUES (1, 'Ada')",
                                ast -> ((InsertStatement) ast.asStatement()).setValueRow(0,
                                        List.of(Expression.numericLiteral("42"),
                                                Expression.stringLiteral("Ada",
                                                        Expression.QuoteStyle.SINGLE))),
                                "INSERT INTO `order` (id, name) VALUES (42, 'Ada')")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MySQL INSERT without column list",
                        new DmlCase(
                                SqlParser.mySql84(),
                                "INSERT INTO `order` VALUES (1, 'Ada')",
                                insert(Table.of("`order`", null), List.of(), List.of(
                                        List.of(Expression.numericLiteral("1"),
                                                Expression.stringLiteral("Ada",
                                                        Expression.QuoteStyle.SINGLE)))),
                                "INSERT INTO `order` VALUES (1, 'Ada')",
                                ast -> ((InsertStatement) ast.asStatement()).setValueRow(0,
                                        List.of(Expression.numericLiteral("1"),
                                                Expression.nullLiteral())),
                                "INSERT INTO `order` VALUES (1, NULL)")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MySQL UPDATE without LIMIT",
                        new DmlCase(
                                SqlParser.mySql84(),
                                "UPDATE `order` SET status = 'open' WHERE id = 7",
                                update(
                                        Table.of("`order`", null),
                                        List.of(new UpdateStatement.Assignment("status",
                                                Expression.stringLiteral("open",
                                                        Expression.QuoteStyle.SINGLE))),
                                        Expression.binary(
                                                Expression.identifier(null, "id"), "=",
                                                Expression.numericLiteral("7")),
                                        List.of()),
                                "UPDATE `order` SET status = 'open' WHERE id = 7",
                                ast -> ((UpdateStatement) ast.asStatement()).setAssignment(0,
                                        new UpdateStatement.Assignment("status",
                                                Expression.nullLiteral())),
                                "UPDATE `order` SET status = NULL WHERE id = 7")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MySQL DELETE without LIMIT",
                        new DmlCase(
                                SqlParser.mySql84(),
                                "DELETE FROM `order` WHERE status = 'closed'",
                                delete(
                                        Table.of("`order`", null),
                                        Expression.binary(
                                                Expression.identifier(null, "status"), "=",
                                                Expression.stringLiteral("closed",
                                                        Expression.QuoteStyle.SINGLE)),
                                        List.of()),
                                "DELETE FROM `order` WHERE status = 'closed'",
                                ast -> ((DeleteStatement) ast.asStatement()).where(
                                        Expression.binary(
                                                Expression.identifier(null, "id"), ">",
                                                Expression.numericLiteral("0"))),
                                "DELETE FROM `order` WHERE id > 0")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MySQL UPDATE LIMIT",
                        new DmlCase(
                                SqlParser.mySql84(),
                                "UPDATE `order` SET status = 'open' WHERE id = 7 LIMIT 1",
                                update(
                                        Table.of("`order`", null),
                                        List.of(new UpdateStatement.Assignment("status", Expression.stringLiteral("open",
        Expression.QuoteStyle.SINGLE))),
                                        Expression.binary(
                                                Expression.identifier(null, "id"), "=",
                                                Expression.numericLiteral("7")),
                                        List.of()),
                                "UPDATE `order` SET status = 'open' WHERE id = 7 LIMIT 1",
                                ast -> ((UpdateStatement) ast.asStatement()).setAssignment(0,
                                        new UpdateStatement.Assignment("status",
                                                Expression.nullLiteral())),
                                "UPDATE `order` SET status = NULL WHERE id = 7 LIMIT 1")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MySQL DELETE LIMIT",
                        new DmlCase(
                                SqlParser.mySql84(),
                                "DELETE FROM `order` WHERE status = 'closed' LIMIT 1",
                                delete(
                                        Table.of("`order`", null),
                                        Expression.binary(
                                                Expression.identifier(null, "status"), "=",
                                                Expression.stringLiteral("closed",
                                                        Expression.QuoteStyle.SINGLE)),
                                        List.of()),
                                "DELETE FROM `order` WHERE status = 'closed' LIMIT 1",
                                ast -> ((DeleteStatement) ast.asStatement()).where(
                                        Expression.binary(
                                                Expression.identifier(null, "id"), ">",
                                                Expression.numericLiteral("0"))),
                                "DELETE FROM `order` WHERE id > 0 LIMIT 1")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MySQL rejects PostgreSQL RETURNING INSERT",
                        DmlCase.error(
                                SqlParser.mySql84(),
                                "INSERT INTO account (id) VALUES (1) RETURNING id",
                                "INSERT INTO account (id) VALUES (1) ".length(),
                                "RETURNING is only supported by PostgreSQL")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MySQL rejects PostgreSQL RETURNING UPDATE",
                        DmlCase.error(
                                SqlParser.mySql84(),
                                "UPDATE account SET status = 'open' WHERE id = 7 RETURNING id",
                                "UPDATE account SET status = 'open' WHERE id = 7 ".length(),
                                "RETURNING is only supported by PostgreSQL")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MySQL rejects PostgreSQL RETURNING DELETE",
                        DmlCase.error(
                                SqlParser.mySql84(),
                                "DELETE FROM account WHERE id = 7 RETURNING id",
                                "DELETE FROM account WHERE id = 7 ".length(),
                                "RETURNING is only supported by PostgreSQL")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "PostgreSQL rejects MySQL UPDATE LIMIT",
                        DmlCase.error(
                                SqlParser.postgreSql18(),
                                "UPDATE account SET status = 'open' WHERE id = 7 LIMIT 1",
                                "UPDATE account SET status = 'open' WHERE id = 7 ".length(),
                                "LIMIT is only supported by MySQL")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "PostgreSQL rejects MySQL DELETE LIMIT",
                        DmlCase.error(
                                SqlParser.postgreSql18(),
                                "DELETE FROM account WHERE id = 7 LIMIT 1",
                                "DELETE FROM account WHERE id = 7 ".length(),
                                "LIMIT is only supported by MySQL")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "PostgreSQL rejects INSERT ON CONFLICT",
                        DmlCase.error(
                                SqlParser.postgreSql18(),
                                "INSERT INTO account (id) VALUES (1) ON CONFLICT DO NOTHING",
                                "INSERT INTO account (id) VALUES (1) ".length(),
                                "INSERT clause")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MySQL rejects INSERT ON DUPLICATE KEY UPDATE",
                        DmlCase.error(
                                SqlParser.mySql84(),
                                "INSERT INTO account (id) VALUES (1) "
                                        + "ON DUPLICATE KEY UPDATE name = 'Ada'",
                                "INSERT INTO account (id) VALUES (1) ".length(),
                                "INSERT clause")));
    }

    private static InsertStatement insert(Table table,
                                          List<String> columns,
                                          List<List<Expression>> values) {
        InsertStatement statement = InsertStatement.of(table);
        statement.addAllColumns(columns);
        statement.addAllValueRows(values);
        return statement;
    }

    private static InsertStatement insertFromSelect(Table table, List<String> columns) {
        InsertStatement statement = insert(table, columns, List.of());
        SelectBody select = SelectBody.of(false);
        select.addItem(SelectItem.of(Expression.identifier(null, "id")));
        select.addItem(SelectItem.of(Expression.identifier(null, "name")));
        select.from(Table.of("account", null));
        statement.query(Query.of(select));
        return statement;
    }

    private static UpdateStatement update(Table target,
                                          List<UpdateStatement.Assignment> assignments,
                                          Expression where,
                                          List<Expression> returning) {
        UpdateStatement statement = UpdateStatement.of(target);
        assignments.forEach(statement::addAssignment);
        statement.where(where);
        statement.returning(returning);
        return statement;
    }

    private static DeleteStatement delete(Table target,
                                          Expression where,
                                          List<Expression> returning) {
        DeleteStatement statement = DeleteStatement.of(target);
        statement.where(where);
        statement.returning(returning);
        return statement;
    }

    @Test
    void reportsOffsetForExtraDmlInput() {
        ParseError error = (ParseError) SqlParser.postgreSql18()
                .parseSingle("INSERT INTO account (id) VALUES (1); SELECT 1;");

        assertEquals(37, error.offset());
        assertEquals("single statement parser rejects additional statements", error.reason());
    }

    private record DmlCase(SqlParser parser,
                           String sql,
                           Statement expected,
                           String rewritten,
                           java.util.function.Consumer<Ast> rewrite,
                           int offset,
                           String reason) {
        private DmlCase(SqlParser parser,
                        String sql,
                        Statement expected,
                        String normalized,
                        java.util.function.Consumer<Ast> rewrite,
                        String rewritten) {
            this(parser, sql, expected, rewritten, rewrite, -1, normalized);
        }

        private String normalized() {
            return reason;
        }

        private static DmlCase error(SqlParser parser,
                                     String sql,
                                     int offset,
                                     String reason) {
            return new DmlCase(parser, sql, null, null, ast -> {
            }, offset, reason);
        }

        private boolean expectAst() {
            return expected != null;
        }
    }
}
