package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExpressionArgumentTest {
    @Test
    void rendersFunctionWildcardArgumentWithoutIdentifierDot() {
        Ast ast = (Ast) SqlParser.postgreSql18().parseSingle("SELECT 1 FROM example");
        ((SelectBody) ast.asSelectStatement().query().body()).items().set(0, SelectItem.of(
                Expression.function("count", List.of(Expression.star(List.of())), null),
                "total"));

        assertEquals("SELECT count(*) AS total FROM example",
                TestResultFactory.generatedSql(SqlGenerator.generate(ast)));
    }
}
