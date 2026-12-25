package com.parsejet.sql;

import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.DerivedTable;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.InsertValueRow;
import com.parsejet.sql.ast.Join;
import com.parsejet.sql.ast.JoinCriterion;
import com.parsejet.sql.ast.JoinKind;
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

final class SqlGenerationTraversal {
    private final Dialect dialect;

    private SqlGenerationTraversal(Dialect dialect) {
        this.dialect = dialect;
    }

    static GenerationResult generate(Dialect dialect, Statement statement) {
        return new SqlGenerationTraversal(dialect).generate(statement);
    }

    private GenerationResult generate(Statement statement) {
        GenerationError dialectError = dialectError(dialect, statement);
        if (dialectError != null) {
            return dialectError;
        }

        try {
            return new GeneratedSql(statementSql(statement));
        } catch (GenerationFailure failure) {
            return failure.error();
        }
    }

    private String statementSql(Statement statement) {
        if (statement instanceof SelectStatement selectStatement) {
            return querySql(selectStatement.query(),
                    List.of("ast", statementKind(statement), "query"));
        }
        if (statement instanceof InsertStatement insertStatement) {
            return insertSql(insertStatement, List.of("ast", statementKind(statement)));
        }
        if (statement instanceof UpdateStatement updateStatement) {
            return updateSql(updateStatement, List.of("ast", statementKind(statement)));
        }
        return deleteSql((DeleteStatement) statement, List.of("ast", statementKind(statement)));
    }

    private String querySql(Query query, List<String> path) {
        if (query == null) {
            throw failure(path, "query must not be null");
        }

        StringBuilder sql = new StringBuilder();
        List<String> cteSql = new ArrayList<>();
        for (int index = 0; index < query.ctes().size(); index++) {
            Cte cte = query.ctes().get(index);
            if (cte == null || cte.query() == null) {
                throw failure(indexed(path, "query.ctes", index), "CTE must have a query");
            }
            cteSql.add(cte.name() + " AS ("
                    + querySql(cte.query(), indexed(path, "query.ctes", index)) + ")");
        }
        if (!cteSql.isEmpty()) {
            sql.append("WITH ").append(String.join(", ", cteSql)).append(" ");
        }

        sql.append(queryBodySql(query.body(), append(path, "query.body")));
        List<String> orderSql = orderItemSql(query.orderBy(), path, "query.orderBy");
        if (!orderSql.isEmpty()) {
            sql.append(" ORDER BY ").append(String.join(", ", orderSql));
        }
        query.limit().ifPresent(limit -> sql.append(" LIMIT ")
                .append(expressionSql(limit, append(path, "query.limit"))));
        query.offset().ifPresent(offset -> sql.append(" OFFSET ")
                .append(expressionSql(offset, append(path, "query.offset"))));
        return sql.toString();
    }

    private String queryBodySql(QueryBody body, List<String> path) {
        if (body == null) {
            throw failure(path, "query body must not be null");
        }
        if (body instanceof SelectBody selectBody) {
            return selectBodySql(selectBody, append(path, "select"));
        }
        SetOperation operation = (SetOperation) body;
        return queryBodySql(operation.left(), append(path, "set.left"))
                + " " + operation.operator() + (operation.quantifier() == null
                        ? "" : " " + operation.quantifier())
                + " " + queryBodySql(operation.right(), append(path, "set.right"));
    }

    private String selectBodySql(SelectBody body, List<String> path) {
        if (body.items().isEmpty()) {
            throw failure(append(path, "items"), "select item list must not be empty");
        }

        List<String> itemSql = new ArrayList<>();
        for (int index = 0; index < body.items().size(); index++) {
            SelectItem item = body.items().get(index);
            if (item == null) {
                throw failure(indexed(path, "items", index), "select item must not be null");
            }
            itemSql.add(selectItemSql(item, indexed(path, "items", index)));
        }

        StringBuilder sql = new StringBuilder("SELECT ");
        if (body.distinct()) {
            sql.append("DISTINCT ");
        }
        sql.append(String.join(", ", itemSql));
        body.from().ifPresent(from -> sql.append(" FROM ")
                .append(relationSql(from, append(path, "from"))));
        body.where().ifPresent(where -> sql.append(" WHERE ")
                .append(expressionSql(where, append(path, "where"))));
        List<String> groupSql = expressionListSql(
                body.groupBy(), append(path, "groupBy"), "expressions");
        if (!groupSql.isEmpty()) {
            sql.append(" GROUP BY ").append(String.join(", ", groupSql));
        }
        body.having().ifPresent(having -> sql.append(" HAVING ")
                .append(expressionSql(having, append(path, "having"))));
        if (!body.windows().isEmpty()) {
            sql.append(" WINDOW ").append(windowsSql(body.windows(), path));
        }
        return sql.toString();
    }

    private String selectItemSql(SelectItem item, List<String> path) {
        if (item.isStar()) {
            if (item.starQualifiers().isEmpty()) {
                return "*";
            }
            return String.join(".", item.starQualifiers()) + ".*";
        }
        String sql = expressionSql(item.expression(), path);
        return item.alias().map(alias -> sql + " AS " + alias).orElse(sql);
    }

    private String relationSql(Relation relation, List<String> path) {
        if (relation instanceof Table table) {
            return table.alias().map(alias -> table.name() + " AS " + alias)
                    .orElse(table.name());
        }
        if (relation instanceof DerivedTable derivedTable) {
            String sql = "(" + querySql(derivedTable.query(), append(path, "derived.query")) + ")";
            return derivedTable.alias().map(alias -> sql + " AS " + alias).orElse(sql);
        }

        Join join = (Join) relation;
        String leftSql = relationSql(join.left(), append(path, "join.left"));
        String rightSql = relationSql(join.right(), append(path, "join.right"));
        JoinKind kind = join.kind();
        if (join.criterion().isEmpty()) {
            if (dialect == Dialect.POSTGRESQL_18 && kind == JoinKind.INNER) {
                throw failure(append(path, "join"),
                        "qualified JOIN requires ON or USING in PostgreSQL");
            }
            return kind == JoinKind.COMMA
                    ? leftSql + ", " + rightSql
                    : leftSql + " " + canonicalJoinSyntax(kind) + " " + rightSql;
        }

        JoinCriterion criterion = join.criterion().orElseThrow();
        if (criterion instanceof JoinCriterion.On on) {
            return leftSql + " " + canonicalJoinSyntax(kind) + " " + rightSql + " ON " + expressionSql(
                    on.expression(), append(path, "join.criterion.expression"));
        }
        JoinCriterion.Using using = (JoinCriterion.Using) criterion;
        return leftSql + " " + canonicalJoinSyntax(kind) + " " + rightSql + " USING ("
                + String.join(", ", using.columns()) + ")";
    }

    private static String canonicalJoinSyntax(JoinKind kind) {
        return switch (kind) {
            case COMMA -> ",";
            case INNER -> "JOIN";
            case CROSS -> "CROSS JOIN";
            case LEFT -> "LEFT JOIN";
            case RIGHT -> "RIGHT JOIN";
            case FULL -> "FULL JOIN";
        };
    }

    private String insertSql(InsertStatement statement, List<String> path) {
        for (int index = 0; index < statement.columns().size(); index++) {
            if (statement.columns().get(index) == null) {
                throw failure(indexed(path, "columns", index),
                        "insert column must not be null");
            }
        }
        if (statement.values().isEmpty() && statement.query().isEmpty()) {
            throw failure(path, "insert must define VALUES rows or a source query");
        }
        if (!statement.values().isEmpty() && statement.query().isPresent()) {
            throw failure(append(path, "values-or-query"),
                    "insert must define either VALUES rows or a source query");
        }

        StringBuilder sql = new StringBuilder("INSERT INTO ")
                .append(relationSql(statement.table(), path));
        if (!statement.columns().isEmpty()) {
            sql.append(" (").append(String.join(", ", statement.columns())).append(")");
        }
        if (!statement.values().isEmpty()) {
            List<String> rowSql = new ArrayList<>();
            for (int rowIndex = 0; rowIndex < statement.values().size(); rowIndex++) {
                InsertValueRow row = statement.values().get(rowIndex);
                if (row.values().isEmpty()) {
                    throw failure(indexed(path, "values", rowIndex),
                            "insert VALUES row must not be empty");
                }
                List<String> valueSql = new ArrayList<>();
                for (int columnIndex = 0; columnIndex < row.values().size(); columnIndex++) {
                    valueSql.add(expressionSql(row.values().get(columnIndex),
                            indexedExpression(path, "values", rowIndex, columnIndex)));
                }
                rowSql.add("(" + String.join(", ", valueSql) + ")");
            }
            sql.append(" VALUES ").append(String.join(", ", rowSql));
        } else {
            sql.append(" ").append(querySql(
                    statement.query().orElseThrow(), append(path, "query")));
        }
        return sql.append(returningSql(statement.returning(), path)).toString();
    }

    private String updateSql(UpdateStatement statement, List<String> path) {
        if (statement.assignments().isEmpty()) {
            throw failure(append(path, "assignments"), "assignment list must not be empty");
        }
        List<String> assignmentSql = new ArrayList<>();
        for (int index = 0; index < statement.assignments().size(); index++) {
            UpdateStatement.Assignment assignment = statement.assignments().get(index);
            if (assignment == null) {
                throw failure(indexed(path, "assignments", index),
                        "assignment must not be null");
            }
            if (assignment.column().isBlank()) {
                throw failure(indexed(path, "assignments", index),
                        "assignment column must not be blank");
            }
            assignmentSql.add(assignment.column() + " = " + expressionSql(
                    assignment.value(), indexed(path, "assignments", index)));
        }

        StringBuilder sql = new StringBuilder("UPDATE ")
                .append(relationSql(statement.target(), path))
                .append(" SET ").append(String.join(", ", assignmentSql));
        statement.where().ifPresent(where -> sql.append(" WHERE ")
                .append(expressionSql(where, append(path, "where"))));
        statement.limit().ifPresent(limit -> sql.append(" LIMIT ")
                .append(expressionSql(limit, append(path, "limit"))));
        return sql.append(returningSql(statement.returning(), path)).toString();
    }

    private String deleteSql(DeleteStatement statement, List<String> path) {
        StringBuilder sql = new StringBuilder("DELETE FROM ")
                .append(relationSql(statement.target(), path));
        statement.where().ifPresent(where -> sql.append(" WHERE ")
                .append(expressionSql(where, append(path, "where"))));
        statement.limit().ifPresent(limit -> sql.append(" LIMIT ")
                .append(expressionSql(limit, append(path, "limit"))));
        return sql.append(returningSql(statement.returning(), path)).toString();
    }

    private String returningSql(
            List<Expression> expressions, List<String> path) {
        List<String> returningSql = expressionListSql(expressions, path, "returning");
        return returningSql.isEmpty() ? "" : " RETURNING " + String.join(", ", returningSql);
    }

    private List<String> expressionListSql(
            List<Expression> expressions, List<String> path, String segment) {
        List<String> expressionSql = new ArrayList<>();
        for (int index = 0; index < expressions.size(); index++) {
            Expression expression = expressions.get(index);
            expressionSql.add(isStar(expression)
                    ? "*" : expressionSql(expression, indexed(path, segment, index)));
        }
        return expressionSql;
    }

    private String expressionSql(Expression expression, List<String> path) {
        if (expression == null) {
            throw failure(path, "expression must not be null");
        }
        if (expression instanceof Expression.Literal literal) {
            return literalSql(literal);
        }
        if (expression instanceof Expression.PreservedLiteral literal) {
            return literal.lexicalForm();
        }
        if (expression instanceof Expression.Identifier identifier) {
            return identifierSql(identifier);
        }
        if (expression instanceof Expression.Function function) {
            List<String> argumentSql = expressionListSql(
                    function.arguments(), path, "arguments");
            String sql = function.name() + "(" + String.join(", ", argumentSql) + ")";
            return function.window()
                    .map(window -> sql + " OVER " + windowSql(window, append(path, "window")))
                    .orElse(sql);
        }
        if (expression instanceof Expression.Cast cast) {
            return "CAST(" + expressionSql(cast.operand(), append(path, "cast.operand"))
                    + " AS " + cast.typeName() + ")";
        }
        if (expression instanceof Expression.Case caseExpression) {
            return caseSql(caseExpression, path);
        }
        if (expression instanceof Expression.Subquery subquery) {
            return "(" + querySql(subquery.query(), append(path, "subquery.query")) + ")";
        }
        if (expression instanceof Expression.Unary unary) {
            return unarySql(unary, path);
        }
        if (expression instanceof Expression.Binary binary) {
            return binarySql(binary, path);
        }
        if (expression instanceof Expression.Predicate predicate) {
            return predicateSql(predicate, path);
        }
        throw failure(path, "unsupported expression shape: "
                + expression.getClass().getName());
    }

    private String caseSql(Expression.Case caseExpression, List<String> path) {
        if (caseExpression.whenClauses().isEmpty()) {
            throw failure(append(path, "whenClauses"), "CASE must define WHEN clauses");
        }

        StringBuilder sql = new StringBuilder("CASE ");
        caseExpression.operand().ifPresent(operand -> sql
                .append(expressionSql(operand, append(path, "operand"))).append(" "));
        for (int index = 0; index < caseExpression.whenClauses().size(); index++) {
            Expression.WhenClause clause = caseExpression.whenClauses().get(index);
            if (clause == null) {
                throw failure(indexed(path, "whenClauses", index),
                        "WHEN clause must not be null");
            }
            List<String> conditionPath = indexed(path, "whenClauses", index);
            sql.append("WHEN ").append(expressionSql(clause.condition(), conditionPath))
                    .append(" THEN ").append(expressionSql(clause.result(), conditionPath))
                    .append(" ");
        }
        caseExpression.defaultValue().ifPresent(value -> sql.append("ELSE ")
                .append(expressionSql(value, append(path, "defaultValue"))).append(" "));
        return sql.append("END").toString();
    }

    private String unarySql(Expression.Unary unary, List<String> path) {
        ExpressionPrecedence precedence = precedence(unary);
        if (precedence == ExpressionPrecedence.NOT) {
            return unary.operator() + " " + operandSql(
                    unary.operand(), precedence, false, append(path, "unary.operand"));
        }
        String sql = operandSql(
                unary.operand(), precedence, true, append(path, "unary.operand"));
        if (unary.operator().equals("-") && sql.startsWith("-")) {
            return "-(" + sql + ")";
        }
        return unary.operator() + sql;
    }

    private String binarySql(Expression.Binary binary, List<String> path) {
        ExpressionPrecedence precedence = precedence(binary);
        return operandSql(binary.left(), precedence, false, append(path, "binary.left"))
                + " " + binary.operator() + " "
                + operandSql(binary.right(), precedence, true, append(path, "binary.right"));
    }

    private String predicateSql(Expression.Predicate predicate, List<String> path) {
        if (predicate.predicateShape() == Expression.PredicateShape.COMPARISON) {
            throw failure(append(path, "predicate"),
                    "comparison predicates must use a Binary expression");
        }

        String left = operandSql(predicate.operand(), ExpressionPrecedence.PREDICATE,
                false, append(path, "predicate.operand"));
        String not = predicate.negated() ? " NOT" : "";
        return switch (predicate.predicateShape()) {
            case IN -> {
                if (predicate.subquery().isPresent()) {
                    yield left + not + " IN (" + querySql(
                            predicate.subquery().orElseThrow(),
                            append(path, "predicate.subquery.query")) + ")";
                }
                if (predicate.values().isEmpty()) {
                    throw failure(append(path, "predicate.values"),
                            "IN value list must not be empty");
                }
                yield left + not + " IN (" + String.join(", ", expressionListSql(
                        predicate.values(), path, "predicate.values")) + ")";
            }
            case BETWEEN -> {
                if (predicate.values().size() < 2) {
                    throw failure(append(path, "predicate.values"),
                            "BETWEEN must define two bounds");
                }
                for (int index = 0; index < predicate.values().size(); index++) {
                    if (predicate.values().get(index) == null) {
                        throw failure(indexed(path, "predicate.values", index),
                                "predicate value must not be null");
                    }
                }
                String lower = operandSql(predicate.values().get(0),
                        ExpressionPrecedence.PREDICATE, false,
                        indexed(path, "predicate.values", 0));
                String upper = operandSql(predicate.values().get(1),
                        ExpressionPrecedence.PREDICATE, false,
                        indexed(path, "predicate.values", 1));
                yield left + not + " BETWEEN " + lower + " AND " + upper;
            }
            case LIKE -> {
                if (predicate.values().isEmpty()) {
                    throw failure(append(path, "predicate.values"),
                            "LIKE must define a pattern");
                }
                for (int index = 0; index < predicate.values().size(); index++) {
                    if (predicate.values().get(index) == null) {
                        throw failure(indexed(path, "predicate.values", index),
                                "predicate value must not be null");
                    }
                }
                String pattern = operandSql(predicate.values().get(0),
                        ExpressionPrecedence.PREDICATE, false,
                        indexed(path, "predicate.values", 0));
                yield left + not + " LIKE " + pattern;
            }
            case IS_NULL -> left + " IS " + (predicate.negated() ? "NOT NULL" : "NULL");
            case COMPARISON -> throw failure(append(path, "predicate"),
                    "comparison predicates must use a Binary expression");
        };
    }

    private String operandSql(Expression operand, ExpressionPrecedence parent,
            boolean groupEqual, List<String> path) {
        String sql = expressionSql(operand, path);
        ExpressionPrecedence child = precedence(operand);
        if (child == ExpressionPrecedence.PRIMARY) {
            return sql;
        }
        return child.groupsForRender(parent, groupEqual) ? "(" + sql + ")" : sql;
    }

    private String windowSql(WindowSpecification window, List<String> path) {
        List<String> partitionSql = expressionListSql(
                window.partitionBy(), append(path, "partitionBy"), "expressions");
        List<String> orderSql = orderItemSql(window.orderBy(), path, "orderBy");

        List<String> parts = new ArrayList<>();
        if (!partitionSql.isEmpty()) {
            parts.add("PARTITION BY " + String.join(", ", partitionSql));
        }
        if (!orderSql.isEmpty()) {
            parts.add("ORDER BY " + String.join(", ", orderSql));
        }
        return "(" + String.join(" ", parts) + ")";
    }

    private List<String> orderItemSql(
            List<OrderItem> items, List<String> path, String segment) {
        List<String> orderSql = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            OrderItem item = items.get(index);
            if (item == null) {
                throw failure(indexed(path, segment, index), "order item must not be null");
            }
            String sql = expressionSql(item.expression(), indexed(path, segment, index));
            if (item.direction().isPresent()) {
                sql += " " + item.direction().orElseThrow();
            }
            if (item.nullOrder().isPresent()) {
                sql += " NULLS " + item.nullOrder().orElseThrow();
            }
            orderSql.add(sql);
        }
        return orderSql;
    }

    private String windowsSql(Map<String, WindowSpecification> windows,
            List<String> path) {
        List<String> renderedWindows = new ArrayList<>();
        int index = 0;
        for (Map.Entry<String, WindowSpecification> entry : windows.entrySet()) {
            List<String> windowPath = indexed(path, "windows", index);
            if (entry.getValue() == null) {
                throw failure(windowPath, "window specification must not be null");
            }
            renderedWindows.add(entry.getKey() + " AS ("
                    + windowSql(entry.getValue(), windowPath) + ")");
            index++;
        }
        return String.join(", ", renderedWindows);
    }

    private static String literalSql(Expression.Literal literal) {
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

    private static String identifierSql(Expression.Identifier identifier) {
        String name = identifier.quote()
                .map(quote -> quote + identifier.name() + quote)
                .orElse(identifier.name());
        return identifier.qualifier().map(qualifier -> qualifier + "." + name).orElse(name);
    }

    private static boolean isStar(Expression expression) {
        return expression instanceof Expression.Identifier identifier
                && "*".equals(identifier.name());
    }

    private static ExpressionPrecedence precedence(Expression expression) {
        if (expression instanceof Expression.Binary binary) {
            return OperatorDescriptor.precedenceForBinaryOperator(binary.operator());
        }
        if (expression instanceof Expression.Unary unary) {
            return ExpressionPrecedence.forUnaryOperator(unary.operator());
        }
        if (expression instanceof Expression.Predicate) {
            return ExpressionPrecedence.PREDICATE;
        }
        return ExpressionPrecedence.PRIMARY;
    }

    private static GenerationError dialectError(Dialect dialect, Statement statement) {
        String kind = statementKind(statement);
        if (!DmlClause.RETURNING.supports(dialect) && hasReturning(statement)) {
            return new GenerationError(
                    DmlClause.RETURNING.rejectionReason(),
                    List.of("ast", kind, "returning[0]"),
                    dialect);
        }
        if (!DmlClause.LIMIT.supports(dialect) && hasLimit(statement)) {
            return new GenerationError(
                    DmlClause.LIMIT.rejectionReason(),
                    List.of("ast", kind, "limit"),
                    dialect);
        }
        return null;
    }

    private static boolean hasReturning(Statement statement) {
        if (statement instanceof InsertStatement insertStatement) {
            return !insertStatement.returning().isEmpty();
        }
        if (statement instanceof UpdateStatement updateStatement) {
            return !updateStatement.returning().isEmpty();
        }
        return statement instanceof DeleteStatement deleteStatement
                && !deleteStatement.returning().isEmpty();
    }

    private static boolean hasLimit(Statement statement) {
        if (statement instanceof UpdateStatement updateStatement) {
            return updateStatement.limit().isPresent();
        }
        return statement instanceof DeleteStatement deleteStatement
                && deleteStatement.limit().isPresent();
    }

    private static String statementKind(Statement statement) {
        if (statement instanceof SelectStatement) {
            return "statement.select";
        }
        if (statement instanceof InsertStatement) {
            return "statement.insert";
        }
        if (statement instanceof UpdateStatement) {
            return "statement.update";
        }
        return "statement.delete";
    }

    private static List<String> append(List<String> path, String segment) {
        List<String> appended = new ArrayList<>(path);
        appended.add(segment);
        return List.copyOf(appended);
    }

    private static List<String> indexed(List<String> path, String name, int index) {
        return append(path, name + "[" + index + "]");
    }

    private static List<String> indexedExpression(
            List<String> path, String name, int rowIndex, int columnIndex) {
        return append(path, name + "[" + rowIndex + "][" + columnIndex + "]");
    }

    private GenerationFailure failure(List<String> path, String reason) {
        return new GenerationFailure(new GenerationError(reason, path, dialect));
    }

    private static final class GenerationFailure extends RuntimeException {
        private final GenerationError error;

        GenerationFailure(GenerationError error) {
            super(error.reason(), null, false, false);
            this.error = error;
        }

        GenerationError error() {
            return error;
        }
    }
}
