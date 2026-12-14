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
import com.parsejet.sql.ast.UpdateStatement;
import com.parsejet.sql.ast.WindowSpecification;
import java.util.ArrayList;
import java.util.List;

final class GenerationValidator {
    private GenerationValidator() {
    }

    static GenerationError validate(Dialect dialect, Statement statement) {
        GenerationError error = validateDialect(dialect, statement);
        if (error != null) {
            return error;
        }
        return validateStatement(dialect, statement);
    }

    private static GenerationError validateDialect(Dialect dialect, Statement statement) {
        if (dialect == null) {
            return null;
        }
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

    private static GenerationError validateStatement(Dialect dialect, Statement statement) {
        List<String> path = List.of("ast", statementKind(statement));
        if (statement instanceof SelectStatement selectStatement) {
            return validateQuery(dialect, selectStatement.query(), append(path, "query"));
        }
        if (statement instanceof InsertStatement insertStatement) {
            return validateInsert(dialect, insertStatement, path);
        }
        if (statement instanceof UpdateStatement updateStatement) {
            return validateUpdate(dialect, updateStatement, path);
        }
        return validateDelete(dialect, (DeleteStatement) statement, path);
    }

    private static GenerationError validateQuery(
            Dialect dialect, Query query, List<String> path) {
        if (query == null) {
            return error(dialect, path, "query must not be null");
        }
        for (int index = 0; index < query.ctes().size(); index++) {
            Cte cte = query.ctes().get(index);
            if (cte == null || cte.query() == null) {
                return error(dialect, indexed(path, "query.ctes", index),
                        "CTE must have a query");
            }
            GenerationError error = validateQuery(
                    dialect, cte.query(), indexed(path, "query.ctes", index));
            if (error != null) {
                return error;
            }
        }
        if (!query.ctes().isEmpty() && queryBodyDefinesCtes(query.body())) {
            return error(dialect, append(path, "query.ctes"),
                    "query and body cannot both define CTEs");
        }
        GenerationError error = validateQueryBody(
                dialect, query.body(), append(path, "query.body"));
        if (error != null) {
            return error;
        }
        for (int index = 0; index < query.orderBy().size(); index++) {
            OrderItem orderItem = query.orderBy().get(index);
            if (orderItem == null) {
                return error(dialect, indexed(path, "query.orderBy", index),
                        "order item must not be null");
            }
            error = validateExpression(
                    dialect, orderItem.expression(), indexed(path, "query.orderBy", index));
            if (error != null) {
                return error;
            }
        }
        error = validateOptionalExpression(
                dialect, query.limit().orElse(null), append(path, "query.limit"));
        if (error != null) {
            return error;
        }
        return validateOptionalExpression(
                dialect, query.offset().orElse(null), append(path, "query.offset"));
    }

    private static GenerationError validateQueryBody(
            Dialect dialect, QueryBody queryBody, List<String> path) {
        if (queryBody == null) {
            return error(dialect, path, "query body must not be null");
        }
        if (queryBody instanceof SelectBody selectBody) {
            return validateSelectBody(dialect, selectBody, append(path, "select"));
        }
        if (queryBody instanceof SetOperation setOperation) {
            GenerationError error = validateQueryBody(
                    dialect, setOperation.left(), append(path, "set.left"));
            if (error != null) {
                return error;
            }
            return validateQueryBody(
                    dialect, setOperation.right(), append(path, "set.right"));
        }
        return null;
    }

    private static GenerationError validateSelectBody(
            Dialect dialect, SelectBody selectBody, List<String> path) {
        if (selectBody.items().isEmpty()) {
            return error(dialect, append(path, "items"), "select item list must not be empty");
        }
        for (int index = 0; index < selectBody.items().size(); index++) {
            SelectItem selectItem = selectBody.items().get(index);
            if (selectItem == null) {
                return error(dialect, indexed(path, "items", index),
                        "select item must not be null");
            }
            if (!selectItem.isStar()) {
                GenerationError error = validateExpression(
                        dialect, selectItem.expression(), indexed(path, "items", index));
                if (error != null) {
                    return error;
                }
            }
        }
        for (int index = 0; index < selectBody.ctes().size(); index++) {
            Cte cte = selectBody.ctes().get(index);
            if (cte == null || cte.query() == null) {
                return error(dialect, indexed(path, "ctes", index), "CTE must have a query");
            }
            GenerationError error = validateQuery(
                    dialect, cte.query(), indexed(path, "ctes", index));
            if (error != null) {
                return error;
            }
        }
        GenerationError error = validateRelation(
                dialect, selectBody.from().orElse(null), append(path, "from"));
        if (error != null) {
            return error;
        }
        error = validateOptionalExpression(
                dialect, selectBody.where().orElse(null), append(path, "where"));
        if (error != null) {
            return error;
        }
        error = validateExpressionList(dialect, selectBody.groupBy(), append(path, "groupBy"));
        if (error != null) {
            return error;
        }
        error = validateOptionalExpression(
                dialect, selectBody.having().orElse(null), append(path, "having"));
        if (error != null) {
            return error;
        }
        for (int index = 0; index < selectBody.windows().size(); index++) {
            WindowSpecification window = List.copyOf(selectBody.windows().values()).get(index);
            if (window == null) {
                return error(dialect, indexed(path, "windows", index),
                        "window specification must not be null");
            }
            error = validateWindow(dialect, window, indexed(path, "windows", index));
            if (error != null) {
                return error;
            }
        }
        return null;
    }

    private static boolean queryBodyDefinesCtes(QueryBody queryBody) {
        if (queryBody instanceof SelectBody selectBody) {
            return !selectBody.ctes().isEmpty();
        }
        if (queryBody instanceof SetOperation setOperation) {
            return queryBodyDefinesCtes(setOperation.left())
                    || queryBodyDefinesCtes(setOperation.right());
        }
        return false;
    }

    private static GenerationError validateRelation(
            Dialect dialect, Relation relation, List<String> path) {
        if (relation == null) {
            return null;
        }
        if (relation instanceof DerivedTable derivedTable) {
            return validateQuery(dialect, derivedTable.query(), append(path, "derived.query"));
        }
        if (relation instanceof Join join) {
            GenerationError error = validateRelation(
                    dialect, join.left(), append(path, "join.left"));
            if (error != null) {
                return error;
            }
            error = validateRelation(dialect, join.right(), append(path, "join.right"));
            if (error != null) {
                return error;
            }
            if (join.condition().isEmpty() && join.usingColumns().isEmpty()) {
                return error(dialect, append(path, "join"),
                        "join must define an ON condition or USING columns");
            }
            for (int index = 0; index < join.usingColumns().size(); index++) {
                if (join.usingColumns().get(index) == null) {
                    return error(dialect, indexed(path, "join.usingColumns", index),
                            "USING column must not be null");
                }
            }
            return validateOptionalExpression(
                    dialect, join.condition().orElse(null), append(path, "join.condition"));
        }
        return null;
    }

    private static GenerationError validateInsert(
            Dialect dialect, InsertStatement insertStatement, List<String> path) {
        for (int index = 0; index < insertStatement.columns().size(); index++) {
            if (insertStatement.columns().get(index) == null) {
                return error(dialect, indexed(path, "columns", index),
                        "insert column must not be null");
            }
        }
        if (insertStatement.values().isEmpty() && insertStatement.query().isEmpty()) {
            return error(dialect, path, "insert must define VALUES rows or a source query");
        }
        if (!insertStatement.values().isEmpty() && insertStatement.query().isPresent()) {
            return error(dialect, append(path, "values-or-query"),
                    "insert must define either VALUES rows or a source query");
        }
        for (int rowIndex = 0; rowIndex < insertStatement.values().size(); rowIndex++) {
            List<Expression> row = insertStatement.values().get(rowIndex);
            if (row == null || row.isEmpty()) {
                return error(dialect, indexed(path, "values", rowIndex),
                        "insert VALUES row must not be empty");
            }
            for (int columnIndex = 0; columnIndex < row.size(); columnIndex++) {
                GenerationError error = validateExpression(
                        dialect, row.get(columnIndex),
                        indexedExpression(path, "values", rowIndex, columnIndex));
                if (error != null) {
                    return error;
                }
            }
        }
        GenerationError error = null;
        if (insertStatement.query().isPresent()) {
            error = validateQuery(
                    dialect, insertStatement.query().orElseThrow(), append(path, "query"));
            if (error != null) {
                return error;
            }
        }
        return validateReturning(dialect, insertStatement.returning(), path);
    }

    private static GenerationError validateUpdate(
            Dialect dialect, UpdateStatement updateStatement, List<String> path) {
        if (updateStatement.assignments().isEmpty()) {
            return error(dialect, append(path, "assignments"),
                    "assignment list must not be empty");
        }
        for (int index = 0; index < updateStatement.assignments().size(); index++) {
            UpdateStatement.Assignment assignment = updateStatement.assignments().get(index);
            if (assignment == null) {
                return error(dialect, indexed(path, "assignments", index),
                        "assignment must not be null");
            }
            if (assignment.column().isBlank()) {
                return error(dialect, indexed(path, "assignments", index),
                        "assignment column must not be blank");
            }
            GenerationError error = validateExpression(
                    dialect, assignment.value(), indexed(path, "assignments", index));
            if (error != null) {
                return error;
            }
        }
        GenerationError error = validateOptionalExpression(
                dialect, updateStatement.where().orElse(null), append(path, "where"));
        if (error != null) {
            return error;
        }
        error = validateOptionalExpression(
                dialect, updateStatement.limit().orElse(null), append(path, "limit"));
        if (error != null) {
            return error;
        }
        return validateReturning(dialect, updateStatement.returning(), path);
    }

    private static GenerationError validateDelete(
            Dialect dialect, DeleteStatement deleteStatement, List<String> path) {
        GenerationError error = validateOptionalExpression(
                dialect, deleteStatement.where().orElse(null), append(path, "where"));
        if (error != null) {
            return error;
        }
        error = validateOptionalExpression(
                dialect, deleteStatement.limit().orElse(null), append(path, "limit"));
        if (error != null) {
            return error;
        }
        return validateReturning(dialect, deleteStatement.returning(), path);
    }

    private static GenerationError validateReturning(
            Dialect dialect, List<Expression> returning, List<String> path) {
        for (int index = 0; index < returning.size(); index++) {
            GenerationError error = validateExpression(
                    dialect, returning.get(index), indexed(path, "returning", index));
            if (error != null) {
                return error;
            }
        }
        return null;
    }

    private static GenerationError validateExpressionList(
            Dialect dialect, List<Expression> expressions, List<String> path) {
        for (int index = 0; index < expressions.size(); index++) {
            GenerationError error = validateExpression(
                    dialect, expressions.get(index), indexed(path, "expressions", index));
            if (error != null) {
                return error;
            }
        }
        return null;
    }

    private static GenerationError validateExpression(
            Dialect dialect, Expression expression, List<String> path) {
        if (expression == null) {
            return error(dialect, path, "expression must not be null");
        }
        if (expression instanceof Expression.Function function) {
            for (int index = 0; index < function.arguments().size(); index++) {
                GenerationError error = validateExpression(
                        dialect, function.arguments().get(index),
                        indexed(path, "arguments", index));
                if (error != null) {
                    return error;
                }
            }
            return validateOptionalWindow(
                    dialect, function.window().orElse(null), append(path, "window"));
        }
        if (expression instanceof Expression.Cast cast) {
            return validateExpression(dialect, cast.operand(), append(path, "cast.operand"));
        }
        if (expression instanceof Expression.Case caseExpression) {
            if (caseExpression.whenClauses().isEmpty()
                    || caseExpression.whenClauses().contains(null)) {
                return error(dialect, append(path, "whenClauses"),
                        "CASE must define WHEN clauses");
            }
            for (int index = 0; index < caseExpression.whenClauses().size(); index++) {
                Expression.WhenClause clause = caseExpression.whenClauses().get(index);
                GenerationError error = validateExpression(
                        dialect, clause.condition(), indexed(path, "whenClauses", index));
                if (error != null) {
                    return error;
                }
                error = validateExpression(
                        dialect, clause.result(), indexed(path, "whenClauses", index));
                if (error != null) {
                    return error;
                }
            }
            return validateOptionalExpression(
                    dialect, caseExpression.defaultValue().orElse(null),
                    append(path, "defaultValue"));
        }
        if (expression instanceof Expression.Subquery subquery) {
            return validateQuery(dialect, subquery.query(), append(path, "subquery.query"));
        }
        if (expression instanceof Expression.Unary unary) {
            return validateExpression(dialect, unary.operand(), append(path, "unary.operand"));
        }
        if (expression instanceof Expression.Binary binary) {
            GenerationError error = validateExpression(
                    dialect, binary.left(), append(path, "binary.left"));
            if (error != null) {
                return error;
            }
            return validateExpression(dialect, binary.right(), append(path, "binary.right"));
        }
        if (expression instanceof Expression.Predicate predicate) {
            return validatePredicate(dialect, predicate, path);
        }
        return null;
    }

    private static GenerationError validatePredicate(
            Dialect dialect, Expression.Predicate predicate, List<String> path) {
        if (predicate.predicateShape() == Expression.PredicateShape.COMPARISON) {
            return error(dialect, append(path, "predicate"),
                    "comparison predicates must use a Binary expression");
        }
        GenerationError error = validateExpression(
                dialect, predicate.operand(), append(path, "predicate.operand"));
        if (error != null) {
            return error;
        }
        if (predicate.predicateShape() == Expression.PredicateShape.IN) {
            if (predicate.subquery().isPresent()) {
                return validateQuery(
                        dialect, predicate.subquery().orElseThrow(),
                        append(path, "predicate.subquery.query"));
            }
            if (predicate.values().isEmpty()) {
                return error(dialect, append(path, "predicate.values"),
                        "IN value list must not be empty");
            }
        }
        if (predicate.predicateShape() == Expression.PredicateShape.BETWEEN
                && predicate.values().size() < 2) {
            return error(dialect, append(path, "predicate.values"),
                    "BETWEEN must define two bounds");
        }
        if (predicate.predicateShape() == Expression.PredicateShape.LIKE
                && predicate.values().isEmpty()) {
            return error(dialect, append(path, "predicate.values"),
                    "LIKE must define a pattern");
        }
        return validateExpressionList(
                dialect, predicate.values(), append(path, "predicate.values"));
    }

    private static GenerationError validateOptionalExpression(
            Dialect dialect, Expression expression, List<String> path) {
        return expression == null ? null : validateExpression(dialect, expression, path);
    }

    private static GenerationError validateOptionalWindow(
            Dialect dialect, WindowSpecification window, List<String> path) {
        return window == null ? null : validateWindow(dialect, window, path);
    }

    private static GenerationError validateWindow(
            Dialect dialect, WindowSpecification window, List<String> path) {
        GenerationError error = validateExpressionList(
                dialect, window.partitionBy(), append(path, "partitionBy"));
        if (error != null) {
            return error;
        }
        for (int index = 0; index < window.orderBy().size(); index++) {
            OrderItem orderItem = window.orderBy().get(index);
            if (orderItem == null) {
                return error(dialect, indexed(path, "orderBy", index),
                        "order item must not be null");
            }
            error = validateExpression(
                    dialect, orderItem.expression(), indexed(path, "orderBy", index));
            if (error != null) {
                return error;
            }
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

    private static GenerationError error(
            Dialect dialect, List<String> path, String reason) {
        return new GenerationError(reason, path, dialect);
    }
}
