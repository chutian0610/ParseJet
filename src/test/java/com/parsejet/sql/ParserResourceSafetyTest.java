package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class ParserResourceSafetyTest {

    @Test
    @Timeout(10)
    void concurrentParsersDoNotShareCallState() throws Exception {
        SqlParser postgreSql = SqlParser.postgreSql18();
        SqlParser mySql = SqlParser.mySql84();
        List<CompletableFuture<ParseResult>> futures = IntStream.range(0, 200)
                .mapToObj(index -> CompletableFuture.supplyAsync(() -> {
                    SqlParser parser = index % 2 == 0 ? postgreSql : mySql;
                    String quotedUser = index % 2 == 0 ? "\"user\"" : "`user`";
                    return parser.parseSingle("SELECT " + quotedUser + ".id, status FROM " + quotedUser
                            + " WHERE user.id = " + index);
                }))
                .toList();

        for (int index = 0; index < futures.size(); index++) {
            ParseResult result = futures.get(index).get(5, TimeUnit.SECONDS);
            Ast ast = assertInstanceOf(Ast.class, result);
            assertEquals(index % 2 == 0 ? "SELECT \"" + "user" + "\".id, status FROM \"user\" WHERE user.id = " + index
                            : "SELECT `user`.id, status FROM `user` WHERE user.id = " + index,
                    TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
        }
    }

    @Test
    void rejectsExcessiveNestingWithoutStackOverflow() {
        SqlParser parser = SqlParser.postgreSql18();
        String sql = "SELECT " + "+".repeat(500) + "1";
        ParseError error = assertInstanceOf(ParseError.class, parser.parseSingle(sql));

        assertEquals(ParseErrorKind.RESOURCE_LIMIT, error.kind());
        assertEquals("maximum nesting depth exceeded", error.reason());
        assertEquals(106, error.offset());
    }

    @Test
    void rejectsExcessiveInput() {
        SqlParser parser = SqlParser.postgreSql18();
        String sql = "SELECT " + "a".repeat(1_000_000);
        ParseError error = assertInstanceOf(ParseError.class, parser.parseSingle(sql));

        assertEquals(ParseErrorKind.RESOURCE_LIMIT, error.kind());
        assertEquals(0, error.offset());
        assertEquals("input exceeds maximum supported length", error.reason());
    }

    @Test
    @Timeout(5)
    void longRepeatedListRemainsLinear() {
        SqlParser parser = SqlParser.postgreSql18();
        String sql = "SELECT " + IntStream.rangeClosed(1, 10_000)
                .mapToObj(String::valueOf)
                .reduce((left, right) -> left + ", " + right)
                .orElseThrow();
        Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(sql));

        assertEquals(10_000, ((com.parsejet.sql.ast.SelectBody) ast.asSelectStatement().query().body())
                .items().size());
    }

    @Test
    @Timeout(5)
    void nestedQueriesAreRejectedAtResourceBoundary() {
        SqlParser parser = SqlParser.postgreSql18();
        StringBuilder sql = new StringBuilder("SELECT ");
        sql.append("(SELECT ".repeat(120));
        sql.append("1");
        sql.append(")".repeat(120));
        ParseError error = assertInstanceOf(ParseError.class, parser.parseSingle(sql.toString()));

        assertEquals(ParseErrorKind.RESOURCE_LIMIT, error.kind());
        assertEquals("maximum nesting depth exceeded", error.reason());
    }
}
