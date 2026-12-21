package com.parsejet.sql;

import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.DerivedTable;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.Join;
import com.parsejet.sql.ast.OrderItem;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.QueryBody;
import com.parsejet.sql.ast.Relation;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.SetOperation;
import com.parsejet.sql.ast.Statement;
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.UpdateStatement;
import com.parsejet.sql.ast.WindowSpecification;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class SqlRenderer {
    private SqlRenderer() {
    }

    static String render(Statement statement) {
        if (statement instanceof SelectStatement selectStatement) {
            return renderQuery(selectStatement.query());
        }
        if (statement instanceof InsertStatement insertStatement) {
            return renderInsert(insertStatement);
        }
        if (statement instanceof UpdateStatement updateStatement) {
            return renderUpdate(updateStatement);
        }
        return renderDelete((DeleteStatement) statement);
    }

    private static String renderQuery(Query query) {
        StringBuilder sql = new StringBuilder();
        if (!query.ctes().isEmpty()) {
            sql.append("WITH ").append(renderCtes(query.ctes())).append(" ");
        }
        sql.append(renderQueryBody(query.body()));
        if (!query.orderBy().isEmpty()) {
            sql.append(" ORDER BY ").append(renderOrderItems(query.orderBy()));
        }
        query.limit().ifPresent(limit -> sql.append(" LIMIT ").append(renderExpression(limit)));
        query.offset().ifPresent(offset -> sql.append(" OFFSET ").append(renderExpression(offset)));
        return sql.toString();
    }

    private static String renderCtes(List<Cte> ctes) {
        return String.join(", ", ctes.stream()
                .map(cte -> cte.name() + " AS (" + renderQuery(cte.query()) + ")")
                .toList());
    }

    private static String renderQueryBody(QueryBody body) {
        if (body instanceof SelectBody selectBody) {
            return renderSelectBody(selectBody);
        }
        return renderSetOperation((SetOperation) body);
    }

    private static String renderSelectBody(SelectBody body) {
        StringBuilder sql = new StringBuilder("SELECT ");
        if (body.distinct()) {
            sql.append("DISTINCT ");
        }
        sql.append(String.join(", ", body.items().stream().map(SqlRenderer::renderSelectItem).toList()));
        body.from().ifPresent(from -> sql.append(" FROM ").append(renderRelation(from)));
        body.where().ifPresent(where -> sql.append(" WHERE ").append(renderExpression(where)));
        if (!body.groupBy().isEmpty()) {
            sql.append(" GROUP BY ").append(renderExpressionList(body.groupBy()));
        }
        body.having().ifPresent(having -> sql.append(" HAVING ").append(renderExpression(having)));
        if (!body.windows().isEmpty()) {
            sql.append(" WINDOW ").append(renderWindows(body.windows()));
        }
        return sql.toString();
    }

    private static String renderSetOperation(SetOperation operation) {
        String quantifier = operation.quantifier() == null ? "" : " " + operation.quantifier();
        return renderQueryBody(operation.left()) + " " + operation.operator() + quantifier
                + " " + renderQueryBody(operation.right());
    }

    private static String renderSelectItem(SelectItem item) {
        if (item.isStar()) {
            if (item.starQualifiers().isEmpty()) {
                return "*";
            }
            return String.join(".", item.starQualifiers()) + ".*";
        }
        String sql = renderExpression(item.expression());
        return item.alias().map(alias -> sql + " AS " + alias).orElse(sql);
    }

    private static String renderRelation(Relation relation) {
        if (relation instanceof Table table) {
            return table.alias().map(alias -> table.name() + " AS " + alias).orElse(table.name());
        }
        if (relation instanceof DerivedTable derivedTable) {
            String sql = "(" + renderQuery(derivedTable.query()) + ")";
            return derivedTable.alias().map(alias -> sql + " AS " + alias).orElse(sql);
        }
        return renderJoin((Join) relation);
    }

    private static String renderJoin(Join join) {
        String sql = renderRelation(join.left()) + " " + join.type() + " "
                + renderRelation(join.right());
        if (join.condition().isPresent()) {
            sql += " ON " + renderExpression(join.condition().orElseThrow());
        } else if (!join.usingColumns().isEmpty()) {
            sql += " USING (" + String.join(", ", join.usingColumns()) + ")";
        }
        return sql;
    }

    private static String renderInsert(InsertStatement statement) {
        StringBuilder sql = new StringBuilder("INSERT INTO ").append(renderRelation(statement.table()));
        if (!statement.columns().isEmpty()) {
            sql.append(" (").append(String.join(", ", statement.columns())).append(")");
        }
        if (!statement.values().isEmpty()) {
            sql.append(" VALUES ").append(String.join(", ", statement.values().stream()
                    .map(row -> "(" + renderExpressionList(row) + ")").toList()));
        } else {
            statement.query().ifPresent(query -> sql.append(" ").append(renderQuery(query)));
        }
        return appendReturning(sql, statement.returning());
    }

    private static String renderUpdate(UpdateStatement statement) {
        StringBuilder sql = new StringBuilder("UPDATE ").append(renderRelation(statement.target()))
                .append(" SET ").append(String.join(", ", statement.assignments().stream()
                        .map(entry -> entry.column() + " = " + renderExpression(entry.value()))
                        .toList()));
        statement.where().ifPresent(where -> sql.append(" WHERE ").append(renderExpression(where)));
        statement.limit().ifPresent(limit -> sql.append(" LIMIT ").append(renderExpression(limit)));
        return appendReturning(sql, statement.returning());
    }

    private static String renderDelete(DeleteStatement statement) {
        StringBuilder sql = new StringBuilder("DELETE FROM ").append(renderRelation(statement.target()));
        statement.where().ifPresent(where -> sql.append(" WHERE ").append(renderExpression(where)));
        statement.limit().ifPresent(limit -> sql.append(" LIMIT ").append(renderExpression(limit)));
        return appendReturning(sql, statement.returning());
    }

    private static String appendReturning(StringBuilder sql, List<Expression> returning) {
        if (!returning.isEmpty()) {
            sql.append(" RETURNING ").append(renderExpressionList(returning));
        }
        return sql.toString();
    }

    private static String renderExpression(Expression expression) {
        if (expression instanceof Expression.Literal literal) {
            return renderLiteral(literal);
        }
        if (expression instanceof Expression.PreservedLiteral literal) {
            return literal.lexicalForm();
        }
        if (expression instanceof Expression.Identifier identifier) {
            return renderIdentifier(identifier);
        }
        if (expression instanceof Expression.Function function) {
            String sql = function.name() + "(" + renderExpressionList(function.arguments()) + ")";
            return function.window().map(window -> sql + " OVER " + renderWindow(window))
                    .orElse(sql);
        }
        if (expression instanceof Expression.Cast cast) {
            return "CAST(" + renderExpression(cast.operand()) + " AS " + cast.typeName() + ")";
        }
        if (expression instanceof Expression.Case caseExpression) {
            StringBuilder sql = new StringBuilder("CASE ");
            caseExpression.operand().ifPresent(operand ->
                    sql.append(renderExpression(operand)).append(" "));
            for (Expression.WhenClause clause : caseExpression.whenClauses()) {
                sql.append("WHEN ").append(renderExpression(clause.condition()))
                        .append(" THEN ").append(renderExpression(clause.result())).append(" ");
            }
            caseExpression.defaultValue().ifPresent(value ->
                    sql.append("ELSE ").append(renderExpression(value)).append(" "));
            return sql.append("END").toString();
        }
        if (expression instanceof Expression.Subquery subquery) {
            return "(" + renderQuery(subquery.query()) + ")";
        }
        if (expression instanceof Expression.Unary unary) {
            return renderUnary(unary);
        }
        if (expression instanceof Expression.Binary binary) {
            return renderBinary(binary);
        }
        return renderPredicate((Expression.Predicate) expression);
    }

    private static String renderLiteral(Expression.Literal literal) {
        if (literal.quote() == null) {
            return literal.value();
        }
        char quote = literal.quote().character();
        return quote + escape(literal.value(), quote) + quote;
    }

    private static String escape(String value, char quote) {
        String escaped = value.replace("\\", "\\\\");
        return escaped.replace(String.valueOf(quote), "\\" + quote);
    }

    private static String renderIdentifier(Expression.Identifier identifier) {
        String name = identifier.quote()
                .map(quote -> quote + identifier.name() + quote)
                .orElse(identifier.name());
        return identifier.qualifier().map(qualifier -> qualifier + "." + name).orElse(name);
    }

    private static String renderUnary(Expression.Unary unary) {
        ExpressionPrecedence precedence = precedence(unary);
        if (precedence == ExpressionPrecedence.NOT) {
            return unary.operator() + " " + renderOperand(unary.operand(), precedence, false);
        }
        String sql = renderOperand(unary.operand(), precedence, true);
        if (unary.operator().equals("-") && sql.startsWith("-")) {
            return "-(" + sql + ")";
        }
        return unary.operator() + sql;
    }

    private static String renderBinary(Expression.Binary binary) {
        ExpressionPrecedence precedence = precedence(binary);
        return renderOperand(binary.left(), precedence, false) + " " + binary.operator() + " "
                + renderOperand(binary.right(), precedence, true);
    }

    private static String renderPredicate(Expression.Predicate predicate) {
        String left = renderOperand(predicate.operand(), ExpressionPrecedence.PREDICATE, false);
        String not = predicate.negated() ? " NOT" : "";
        return switch (predicate.predicateShape()) {
            case IN -> left + not + " IN (" + (predicate.subquery().isPresent()
                    ? renderQuery(predicate.subquery().orElseThrow())
                    : renderExpressionList(predicate.values())) + ")";
            case BETWEEN -> left + not + " BETWEEN "
                    + renderOperand(predicate.values().get(0), ExpressionPrecedence.PREDICATE, false)
                    + " AND " + renderOperand(predicate.values().get(1),
                    ExpressionPrecedence.PREDICATE, false);
            case LIKE -> left + not + " LIKE " + renderOperand(predicate.values().get(0),
                    ExpressionPrecedence.PREDICATE, false);
            case IS_NULL -> left + " IS " + (predicate.negated() ? "NOT NULL" : "NULL");
            case COMPARISON -> throw new IllegalStateException(
                    "comparison predicates must use a Binary expression");
        };
    }

    private static String renderOperand(Expression operand, ExpressionPrecedence parent,
                                        boolean groupEqual) {
        String sql = renderExpression(operand);
        ExpressionPrecedence child = precedence(operand);
        if (child == ExpressionPrecedence.PRIMARY) {
            return sql;
        }
        if (child.groupsForRender(parent, groupEqual)) {
            return "(" + sql + ")";
        }
        return sql;
    }

    private static String renderExpressionList(List<Expression> expressions) {
        return String.join(", ", expressions.stream().map(expression -> isStar(expression)
                ? "*" : renderExpression(expression)).toList());
    }

    private static String renderOrderItems(List<OrderItem> items) {
        return String.join(", ", items.stream().map(SqlRenderer::renderOrderItem).toList());
    }

    private static String renderOrderItem(OrderItem item) {
        String sql = renderExpression(item.expression());
        if (item.direction().isPresent()) {
            sql += " " + item.direction().orElseThrow();
        }
        if (item.nullOrder().isPresent()) {
            sql += " NULLS " + item.nullOrder().orElseThrow();
        }
        return sql;
    }

    private static String renderWindows(Map<String, WindowSpecification> windows) {
        return String.join(", ", windows.entrySet().stream()
                .map(entry -> entry.getKey() + " AS (" + renderWindow(entry.getValue()) + ")")
                .toList());
    }

    private static String renderWindow(WindowSpecification window) {
        List<String> parts = new ArrayList<>();
        if (!window.partitionBy().isEmpty()) {
            parts.add("PARTITION BY " + renderExpressionList(window.partitionBy()));
        }
        if (!window.orderBy().isEmpty()) {
            parts.add("ORDER BY " + renderOrderItems(window.orderBy()));
        }
        return "(" + String.join(" ", parts) + ")";
    }

    private static boolean isStar(Expression expression) {
        return expression instanceof Expression.Identifier identifier
                && "*".equals(identifier.name());
    }

    private static ExpressionPrecedence precedence(Expression expression) {
        if (expression instanceof Expression.Binary binary) {
            return ExpressionPrecedence.forBinaryOperator(binary.operator());
        }
        if (expression instanceof Expression.Unary unary) {
            return ExpressionPrecedence.forUnaryOperator(unary.operator());
        }
        if (expression instanceof Expression.Predicate) {
            return ExpressionPrecedence.PREDICATE;
        }
        return ExpressionPrecedence.PRIMARY;
    }
}
