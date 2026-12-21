package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SetOperation;
import java.util.List;
import org.junit.jupiter.api.Test;

class CteSetOperationTest {
    @Test
    void keepsSingleSelectCtesOnTheQuery() {
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            String sql = "WITH c AS (SELECT 1 AS id) SELECT id FROM c";
            Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(sql));
            Query query = ast.asSelectStatement().query();
            SelectBody body = assertInstanceOf(SelectBody.class, query.body());

            assertEquals(List.of("c"), query.ctes().stream().map(Cte::name).toList());
            assertEquals(sql, TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
            assertEquals(sql, TestResultFactory.query(query));
            assertEquals("SELECT id FROM c", TestResultFactory.queryBody(body));
        }
    }

    @Test
    void preservesWithBeforeASetOperation() {
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            for (String operator : List.of("UNION ALL", "INTERSECT", "EXCEPT")) {
                String sql = "WITH c AS (SELECT 1 AS id) SELECT id FROM c " + operator + " SELECT 2";
                Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(sql));
                assertEquals(sql, TestResultFactory.generatedSql(SqlGenerator.generate(ast)),
                        ast.dialect().name());
            }
        }
    }

    @Test
    void rewritesOneOfSeveralCtesOnTheWholeSetQuery() {
        String suffix = ", d AS (SELECT id FROM c) SELECT id FROM c UNION ALL SELECT id FROM d ORDER BY id";
        for (SqlParser parser : List.of(SqlParser.postgreSql18(), SqlParser.mySql84())) {
            Ast ast = assertInstanceOf(Ast.class, parser.parseSingle("WITH c AS (SELECT 1 AS id)" + suffix));
            Query query = ast.asSelectStatement().query();
            assertInstanceOf(SetOperation.class, query.body());
            assertEquals(List.of("c", "d"), query.ctes().stream().map(Cte::name).toList());
            SelectBody cteBody = assertInstanceOf(SelectBody.class, query.ctes().get(0).query().body());
            cteBody.items().set(0, SelectItem.of(Expression.numericLiteral("3"), "id"));

            String rewritten = TestResultFactory.generatedSql(SqlGenerator.generate(ast));
            assertEquals("WITH c AS (SELECT 3 AS id)" + suffix, rewritten);
            Ast reparsed = assertInstanceOf(Ast.class, parser.parseSingle(rewritten));
            assertEquals(rewritten, TestResultFactory.generatedSql(SqlGenerator.generate(reparsed)));
        }
    }
}
