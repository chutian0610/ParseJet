package com.parsejet.sql;

import com.parsejet.sql.ast.Statement;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.QueryBody;
import com.parsejet.sql.ast.Relation;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.OrderItem;
import com.parsejet.sql.ast.Expression;

public final class TestResultFactory {
    private TestResultFactory() {
    }

    public static Ast ast(Dialect dialect, Statement statement) {
        return new Ast(dialect, statement);
    }

    static String sql(Dialect dialect, Statement statement) {
        return generatedSql(SqlGenerator.generate(ast(dialect, statement)));
    }

    static String expression(Expression expression) {
        SelectBody body = SelectBody.of(false);
        body.addItem(SelectItem.of(expression));
        return selectFragment(body);
    }

    static String relation(Relation relation) {
        SelectBody body = SelectBody.of(false);
        body.addItem(SelectItem.star());
        body.from(relation);
        return queryBody(body).substring("SELECT * FROM ".length());
    }

    static String selectItem(SelectItem item) {
        SelectBody body = SelectBody.of(false);
        body.addItem(item);
        return selectFragment(body);
    }

    static String queryBody(QueryBody body) {
        return query(Query.of(body));
    }

    static String query(Query query) {
        return sql(Dialect.MYSQL_8_4, SelectStatement.of(query));
    }

    static String orderItem(OrderItem item) {
        SelectBody body = SelectBody.of(false);
        body.addItem(SelectItem.star());
        Query query = Query.of(body);
        query.addOrderBy(item);
        return query(query).substring("SELECT * ORDER BY ".length());
    }

    private static String selectFragment(SelectBody body) {
        return queryBody(body).substring("SELECT ".length());
    }

    public static String generatedSql(GenerationResult result) {
        if (result instanceof GeneratedSql generated) {
            return generated.text();
        }
        GenerationError error = (GenerationError) result;
        throw new AssertionError("generation failed: " + error.reason()
                + "; constructPath=" + error.constructPath());
    }

    public static ParseError syntaxError(String sql, int offset, String reason) {
        return new ParseError(sql, ParseErrorKind.SYNTAX, offset, reason, null, 0, null);
    }

}
