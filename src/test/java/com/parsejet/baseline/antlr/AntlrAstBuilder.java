package com.parsejet.baseline.antlr;

import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.DerivedTable;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.Expression;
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

public final class AntlrAstBuilder extends SelectBaselineBaseVisitor<Object> {
    private Query query;

    public Statement build(SelectBaselineParser.StatementContext context) {
        if (context.statementBody().insertStatement() != null) {
            return buildInsert(context.statementBody().insertStatement());
        }
        if (context.statementBody().updateStatement() != null) {
            return buildUpdate(context.statementBody().updateStatement());
        }
        if (context.statementBody().deleteStatement() != null) {
            return buildDelete(context.statementBody().deleteStatement());
        }
        Query builtQuery = visitStatementBody(context.statementBody());
        return SelectStatement.of(builtQuery);
    }

    private Statement buildInsert(SelectBaselineParser.InsertStatementContext context) {
        InsertStatement statement = InsertStatement.of(
                Table.of(identifierText(context.identifier()), aliasText(context.alias())));
        if (context.insertColumns() != null) {
            for (var identifier : context.insertColumns().identifier()) {
                statement.addColumn(identifierText(identifier));
            }
        }
        if (context.insertSource().VALUES() != null) {
            statement.addValueRow(expressions(
                    context.insertSource().insertValuesRow(0).expression()));
            for (int index = 1; index < context.insertSource().insertValuesRow().size(); index++) {
                statement.addValueRow(expressions(
                        context.insertSource().insertValuesRow(index).expression()));
            }
        } else {
            statement.query(queryFromTerm(context.insertSource().queryTerm()));
        }
        expressions(context.returningClause()).forEach(statement::addReturning);
        return statement;
    }

    private Statement buildUpdate(SelectBaselineParser.UpdateStatementContext context) {
        UpdateStatement statement = UpdateStatement.of(
                Table.of(identifierText(context.identifier()), aliasText(context.alias())));
        statement.addAssignment(assignment(context.updateAssignment(0)));
        for (int index = 1; index < context.updateAssignment().size(); index++) {
            statement.addAssignment(assignment(context.updateAssignment(index)));
        }
        if (context.whereClause() != null) {
            statement.where(visitExpression(context.whereClause().expression()));
        }
        if (context.updateTail().updateLimit() != null) {
            statement.limit(visitExpression(context.updateTail().updateLimit().expression()));
        }
        expressions(context.updateTail().returningClause()).forEach(statement::addReturning);
        return statement;
    }

    private Statement buildDelete(SelectBaselineParser.DeleteStatementContext context) {
        DeleteStatement statement = DeleteStatement.of(
                Table.of(identifierText(context.identifier()), aliasText(context.alias())));
        if (context.whereClause() != null) {
            statement.where(visitExpression(context.whereClause().expression()));
        }
        if (context.deleteTail().deleteLimit() != null) {
            statement.limit(visitExpression(context.deleteTail().deleteLimit().expression()));
        }
        expressions(context.deleteTail().returningClause()).forEach(statement::addReturning);
        return statement;
    }

    private UpdateStatement.Assignment assignment(SelectBaselineParser.UpdateAssignmentContext context) {
        return new UpdateStatement.Assignment(
                identifierText(context.identifier()), visitExpression(context.expression()));
    }

    private List<Expression> expressions(SelectBaselineParser.ReturningClauseContext context) {
        return context == null
                ? List.of()
                : new ArrayList<>(context.expression().stream()
                .map(this::visitExpression).toList());
    }

    private List<Expression> expressions(List<SelectBaselineParser.ExpressionContext> contexts) {
        return new ArrayList<>(contexts.stream().map(this::visitExpression).toList());
    }

    private String aliasText(SelectBaselineParser.AliasContext context) {
        return context == null ? null : identifierText(context.identifier());
    }

    private Query queryFromTerm(SelectBaselineParser.QueryTermContext context) {
        QueryBody body = visitQueryTerm(context);
        Query query = Query.of(body);
        applyQueryTermTail(query, context);
        return query;
    }

    public boolean usesMySqlLimitOffsetCount(SelectBaselineParser.StatementContext context) {
        if (context.statementBody().queryExpression() == null) {
            return false;
        }
        var queryTerm = context.statementBody().queryExpression().queryTerm(0);
        return queryTerm.limitClause() != null && queryTerm.limitClause().COMMA() != null;
    }

    @Override
    public Query visitStatementBody(SelectBaselineParser.StatementBodyContext context) {
        Query current = Query.of(visitQueryExpression(context.queryExpression()));
        for (var cteContext : context.cte()) {
            current.addCte(visitCte(cteContext));
        }
        applyQueryTail(current, context.queryExpression());
        query = current;
        return current;
    }

    @Override
    public Cte visitCte(SelectBaselineParser.CteContext context) {
        Query cteQuery = visitStatementBody(context.statementBody());
        return Cte.of(identifierText(context.identifier()), cteQuery);
    }

    @Override
    public QueryBody visitQueryExpression(SelectBaselineParser.QueryExpressionContext context) {
        QueryBody left = visitQueryTerm(context.queryTerm(0));
        for (int index = 0; index < context.setOperator().size(); index++) {
            SelectBaselineParser.SetOperatorContext operator = context.setOperator(index);
            QueryBody right = visitQueryTerm(context.queryTerm(index + 1));
            String quantifier = operator.setQuantifier() == null
                    ? null
                    : operator.setQuantifier().getText().toUpperCase(java.util.Locale.ROOT);
            left = SetOperation.of(operator.getChild(0).getText().toUpperCase(java.util.Locale.ROOT),
                    quantifier, left, right);
        }
        return left;
    }

    @Override
    public QueryBody visitQueryTerm(SelectBaselineParser.QueryTermContext context) {
        SelectBody body = SelectBody.of(context.DISTINCT() != null);
        for (SelectBaselineParser.SelectItemContext item : context.selectItem()) {
            body.addItem(visitSelectItem(item));
        }
        if (context.fromClause() != null) {
            body.from(visitRelationExpression(context.fromClause().relationExpression()));
        }
        if (context.whereClause() != null) {
            body.where(visitExpression(context.whereClause().expression()));
        }
        if (context.groupByClause() != null) {
            for (var expression : context.groupByClause().expression()) {
                body.addGroupBy(visitExpression(expression));
            }
        }
        if (context.havingClause() != null) {
            body.having(visitExpression(context.havingClause().expression()));
        }
        return body;
    }

    private void applyQueryTail(Query target, SelectBaselineParser.QueryExpressionContext context) {
        applyQueryTermTail(target, context.queryTerm(context.queryTerm().size() - 1));
    }

    private void applyQueryTermTail(Query target, SelectBaselineParser.QueryTermContext context) {
        if (context.orderClause() != null) {
            for (var item : context.orderClause().orderItem()) {
                target.addOrderBy(visitOrderItem(item));
            }
        }
        if (context.limitClause() == null) {
            return;
        }
        target.limit((Expression) visit(context.limitClause().expression(0)));
        if (context.limitClause().OFFSET() != null) {
            target.offset((Expression) visit(context.limitClause().expression(1)));
        } else if (context.limitClause().COMMA() != null) {
            target.offset((Expression) visit(context.limitClause().expression(0)));
            target.limit((Expression) visit(context.limitClause().expression(1)));
        } else {
            target.limit((Expression) visit(context.limitClause().expression(0)));
        }
    }

    @Override
    public SelectItem visitSelectItem(SelectBaselineParser.SelectItemContext context) {
        if (context.STAR() != null) {
            return SelectItem.star();
        }
        if (context.qualifiedName() != null) {
            return SelectItem.star(qualifiers(context.qualifiedName()));
        }
        String alias = context.alias() == null ? null : context.alias().identifier().getText();
        return alias == null
                ? SelectItem.of(visitExpression(context.expression()))
                : SelectItem.of(visitExpression(context.expression()), alias);
    }

    @Override
    public Relation visitRelationExpression(SelectBaselineParser.RelationExpressionContext context) {
        Relation left = visitPrimaryRelation(context.primaryRelation());
        for (int index = 0; index < context.joinClause().size(); index++) {
            SelectBaselineParser.JoinClauseContext joinContext = context.joinClause(index);
            Relation right = visitPrimaryRelation(joinContext.primaryRelation());
            if (joinContext.COMMA() != null) {
                left = Join.of(JoinKind.COMMA, left, right, null);
                continue;
            }
            Expression condition = joinContext.expression() == null
                    ? null
                    : visitExpression(joinContext.expression());
            left = Join.of(joinKind(joinContext.joinType().getText()
                    .toUpperCase(java.util.Locale.ROOT)), left, right,
                    condition == null ? null : JoinCriterion.on(condition));
        }
        return left;
    }

    private JoinKind joinKind(String text) {
        if (text.startsWith("LEFT")) {
            return JoinKind.LEFT;
        }
        if (text.startsWith("RIGHT")) {
            return JoinKind.RIGHT;
        }
        if (text.startsWith("FULL")) {
            return JoinKind.FULL;
        }
        if (text.startsWith("CROSS")) {
            return JoinKind.CROSS;
        }
        return JoinKind.INNER;
    }

    @Override
    public Relation visitPrimaryRelation(SelectBaselineParser.PrimaryRelationContext context) {
        if (context.statementBody() != null) {
            Query derivedQuery = visitStatementBody(context.statementBody());
            String alias = context.alias() == null ? null : context.alias().identifier().getText();
            return DerivedTable.of(derivedQuery, alias);
        }
        String alias = context.alias() == null ? null : context.alias().identifier().getText();
        return Table.of(identifierText(context.identifier()), alias);
    }

    @Override
    public Expression visitExpression(SelectBaselineParser.ExpressionContext context) {
        return (Expression) visit(context.booleanExpression());
    }

    @Override
    public Expression visitBooleanExpression(
            SelectBaselineParser.BooleanExpressionContext context) {
        return (Expression) visit(context.orExpression());
    }

    @Override
    public Expression visitOrExpression(SelectBaselineParser.OrExpressionContext context) {
        Expression expression = (Expression) visit(context.andExpression(0));
        for (int index = 1; index < context.andExpression().size(); index++) {
            expression = Expression.binary(expression, "OR",
                    (Expression) visit(context.andExpression(index)));
        }
        return expression;
    }

    @Override
    public Expression visitAndExpression(SelectBaselineParser.AndExpressionContext context) {
        Expression expression = (Expression) visit(context.notExpression(0));
        for (int index = 1; index < context.notExpression().size(); index++) {
            expression = Expression.binary(expression, "AND",
                    (Expression) visit(context.notExpression(index)));
        }
        return expression;
    }

    @Override
    public Expression visitNotExpression(SelectBaselineParser.NotExpressionContext context) {
        if (context.NOT() != null) {
            return Expression.unary("NOT", (Expression) visit(context.notExpression()));
        }
        return (Expression) visit(context.predicateExpression());
    }

    @Override
    public Expression visitPredicateExpression(
            SelectBaselineParser.PredicateExpressionContext context) {
        Expression left = (Expression) visit(context.additiveExpression(0));
        if (context.comparisonOperator() == null) {
            return left;
        }
        Expression right = (Expression) visit(context.additiveExpression(1));
        return Expression.binary(left, context.comparisonOperator().getText(), right);
    }

    @Override
    public Expression visitAdditiveExpression(
            SelectBaselineParser.AdditiveExpressionContext context) {
        Expression expression = (Expression) visit(context.multiplicativeExpression(0));
        for (int index = 1; index < context.multiplicativeExpression().size(); index++) {
            String operator = context.getChild(2 * index - 1).getText();
            expression = Expression.binary(expression, operator,
                    (Expression) visit(context.multiplicativeExpression(index)));
        }
        return expression;
    }

    @Override
    public Expression visitMultiplicativeExpression(
            SelectBaselineParser.MultiplicativeExpressionContext context) {
        Expression expression = (Expression) visit(context.unaryExpression(0));
        for (int index = 1; index < context.unaryExpression().size(); index++) {
            String operator = context.getChild(2 * index - 1).getText();
            expression = Expression.binary(expression, operator,
                    (Expression) visit(context.unaryExpression(index)));
        }
        return expression;
    }

    @Override
    public Expression visitUnaryExpression(SelectBaselineParser.UnaryExpressionContext context) {
        if (context.MINUS() != null) {
            return Expression.unary("-", (Expression) visit(context.unaryExpression()));
        }
        return (Expression) visit(context.primaryExpression());
    }

    @Override
    public Expression visitPrimaryExpression(
            SelectBaselineParser.PrimaryExpressionContext context) {
        if (context.subqueryExpression() != null) {
            SelectBaselineParser.SubqueryExpressionContext subquery = context.subqueryExpression();
            SelectBody body = SelectBody.of(subquery.DISTINCT() != null);
            for (SelectBaselineParser.SelectItemContext item : subquery.selectItem()) {
                body.addItem(visitSelectItem(item));
            }
            if (subquery.fromClause() != null) {
                body.from(visitRelationExpression(subquery.fromClause().relationExpression()));
            }
            if (subquery.whereClause() != null) {
                body.where(visitExpression(subquery.whereClause().expression()));
            }
            Query subqueryQuery = Query.of(body);
            if (subquery.orderClause() != null) {
                for (var item : subquery.orderClause().orderItem()) {
                    subqueryQuery.addOrderBy(visitOrderItem(item));
                }
            }
            return Expression.subquery(subqueryQuery);
        }
        if (context.expression() != null) {
            return visitExpression(context.expression());
        }
        if (context.functionCall() != null) {
            return visitFunctionCall(context.functionCall());
        }
        if (context.castExpression() != null) {
            return visitCastExpression(context.castExpression());
        }
        if (context.caseExpression() != null) {
            return visitCaseExpression(context.caseExpression());
        }
        if (context.literal() != null) {
            return visitLiteral(context.literal());
        }
        Expression expression = visitQualifiedName(context.qualifiedName());
        if (context.inList() != null) {
            expression = Expression.in(expression, context.inList().expression().stream()
                    .map(this::visitExpression).toList(), false);
        }
        return expression;
    }

    @Override
    public Expression visitFunctionCall(SelectBaselineParser.FunctionCallContext context) {
        List<Expression> arguments = new ArrayList<>();
        if (context.STAR() != null) {
            arguments.add(Expression.star(List.of()));
        } else if (context.expression() != null) {
            for (var expression : context.expression()) {
                arguments.add(visitExpression(expression));
            }
        }
        WindowSpecification window = null;
        if (context.OVER() != null) {
            window = WindowSpecification.of();
            if (context.identifier() != null) {
                window.referencedName(identifierText(context.identifier()));
            } else {
                visitWindowDefinition(window, context.windowDefinition());
            }
        }
        return Expression.function(identifierText(context.qualifiedName().identifier(0)),
                arguments, window);
    }

    private void visitWindowDefinition(
            WindowSpecification window,
            SelectBaselineParser.WindowDefinitionContext context
    ) {
        if (context.PARTITION() != null) {
            for (var expression : context.expression()) {
                window.addPartitionBy(visitExpression(expression));
            }
        }
        if (context.orderClause() != null) {
            for (var item : context.orderClause().orderItem()) {
                window.addOrderBy(visitOrderItem(item));
            }
        }
    }

    @Override
    public Expression visitCastExpression(SelectBaselineParser.CastExpressionContext context) {
        return Expression.cast(visitExpression(context.expression()),
                identifierText(context.identifier()));
    }

    @Override
    public Expression visitCaseExpression(SelectBaselineParser.CaseExpressionContext context) {
        List<Expression.WhenClause> clauses = new ArrayList<>();
        for (int index = 0; index < context.WHEN().size(); index++) {
            clauses.add(new Expression.WhenClause(
                    visitExpression(context.expression(index * 2)),
                    visitExpression(context.expression(index * 2 + 1))));
        }
        Expression defaultValue = context.ELSE() == null
                ? null
                : visitExpression(context.expression(context.expression().size() - 1));
        return Expression.caseExpression(null, clauses, defaultValue);
    }

    @Override
    public Expression visitLiteral(SelectBaselineParser.LiteralContext context) {
        if (context.NUMBER() != null) {
            return Expression.numericLiteral(context.NUMBER().getText());
        }
        if (context.STRING() != null) {
            return Expression.stringLiteral(unescape(context.STRING().getText(), '\''),
                    Expression.QuoteStyle.SINGLE);
        }
        if (context.DOUBLE_QUOTED_STRING() != null) {
            return Expression.stringLiteral(unescape(context.DOUBLE_QUOTED_STRING().getText(), '"'),
                    Expression.QuoteStyle.DOUBLE);
        }
        if (context.TRUE() != null) {
            return Expression.booleanLiteral(true);
        }
        if (context.FALSE() != null) {
            return Expression.booleanLiteral(false);
        }
        return Expression.nullLiteral();
    }

    @Override
    public Expression visitQualifiedName(SelectBaselineParser.QualifiedNameContext context) {
        List<String> qualifiers = qualifiers(context);
        if (qualifiers.size() == 1) {
            String name = qualifiers.get(0);
            if (name.startsWith("\"") || name.startsWith("`")) {
                return Expression.quotedIdentifier(name.substring(1, name.length() - 1), name.charAt(0));
            }
            return Expression.identifier(null, name);
        }
        return Expression.identifier(String.join(".", qualifiers.subList(0, qualifiers.size() - 1)),
                qualifiers.get(qualifiers.size() - 1));
    }

    @Override
    public OrderItem visitOrderItem(SelectBaselineParser.OrderItemContext context) {
        String direction = context.ASC() != null ? "ASC" : context.DESC() != null ? "DESC" : null;
        return OrderItem.of(visitExpression(context.expression()), direction, null);
    }

    private List<String> qualifiers(SelectBaselineParser.QualifiedNameContext context) {
        List<String> qualifiers = new ArrayList<>();
        for (var identifier : context.identifier()) {
            qualifiers.add(identifierText(identifier));
        }
        return qualifiers;
    }

    private String identifierText(SelectBaselineParser.IdentifierContext context) {
        return context.getText();
    }

    private String unescape(String token, char quote) {
        String value = token.substring(1, token.length() - 1)
                .replace("\\" + quote, String.valueOf(quote))
                .replace("\\\\", "\\");
        return value;
    }
}
