package com.parsejet.baseline.antlr;

import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.DerivedTable;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.Join;
import com.parsejet.sql.ast.OrderItem;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.QueryBody;
import com.parsejet.sql.ast.Relation;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.SetOperation;
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.WindowSpecification;
import java.util.ArrayList;
import java.util.List;

public final class AntlrAstBuilder extends SelectBaselineBaseVisitor<Object> {
    private Query query;

    public SelectStatement build(SelectBaselineParser.StatementContext context) {
        Query builtQuery = visitStatementBody(context.statementBody());
        return new SelectStatement(builtQuery);
    }

    public boolean usesMySqlLimitOffsetCount(SelectBaselineParser.StatementContext context) {
        return context.statementBody().queryExpression().queryTerm(0).limitClause() != null
                && context.statementBody().queryExpression().queryTerm(0).limitClause().OFFSET() == null;
    }

    @Override
    public Query visitStatementBody(SelectBaselineParser.StatementBodyContext context) {
        QueryBody body = context.cte().isEmpty()
                ? visitQueryExpression(context.queryExpression())
                : visitWithCtes(context);
        query = new Query(body);
        applyQueryTail(query, context.queryExpression());
        return query;
    }

    private QueryBody visitWithCtes(SelectBaselineParser.StatementBodyContext context) {
        QueryBody body = visitQueryExpression(context.queryExpression());
        if (!(body instanceof SelectBody selectBody)) {
            return body;
        }
        for (var cteContext : context.cte()) {
            Cte cte = visitCte(cteContext);
            selectBody.ctes().add(cte);
        }
        return selectBody;
    }

    @Override
    public Cte visitCte(SelectBaselineParser.CteContext context) {
        Query cteQuery = visitStatementBody(context.statementBody());
        return new Cte(identifierText(context.identifier()), cteQuery);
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
            left = new SetOperation(operator.getChild(0).getText().toUpperCase(java.util.Locale.ROOT),
                    quantifier, left, right);
        }
        return left;
    }

    @Override
    public QueryBody visitQueryTerm(SelectBaselineParser.QueryTermContext context) {
        SelectBody body = new SelectBody(context.DISTINCT() != null);
        for (SelectBaselineParser.SelectItemContext item : context.selectItem()) {
            body.items().add(visitSelectItem(item));
        }
        if (context.fromClause() != null) {
            body.from(visitRelationExpression(context.fromClause().relationExpression()));
        }
        if (context.whereClause() != null) {
            body.where(visitExpression(context.whereClause().expression()));
        }
        if (context.groupByClause() != null) {
            for (var expression : context.groupByClause().expression()) {
                body.groupBy().add(visitExpression(expression));
            }
        }
        if (context.havingClause() != null) {
            body.having(visitExpression(context.havingClause().expression()));
        }
        return body;
    }

    private void applyQueryTail(Query target, SelectBaselineParser.QueryExpressionContext context) {
        SelectBaselineParser.QueryTermContext queryTerm = context.queryTerm(context.queryTerm().size() - 1);
        if (queryTerm.orderClause() != null) {
            for (var item : queryTerm.orderClause().orderItem()) {
                target.orderBy().add(visitOrderItem(item));
            }
        }
        if (queryTerm.limitClause() == null) {
            return;
        }
        target.limit((Expression) visit(queryTerm.limitClause().expression(0)));
        if (queryTerm.limitClause().OFFSET() != null) {
            target.offset((Expression) visit(queryTerm.limitClause().expression(1)));
        } else {
            target.limit((Expression) visit(queryTerm.limitClause().expression(1)));
            target.offset((Expression) visit(queryTerm.limitClause().expression(0)));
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
                left = new Join(",", left, right, null);
                continue;
            }
            String type = joinContext.joinType().getText().toUpperCase(java.util.Locale.ROOT);
            Expression condition = joinContext.expression() == null
                    ? null
                    : visitExpression(joinContext.expression());
            left = new Join(type, left, right, condition);
        }
        return left;
    }

    @Override
    public Relation visitPrimaryRelation(SelectBaselineParser.PrimaryRelationContext context) {
        if (context.statementBody() != null) {
            Query derivedQuery = visitStatementBody(context.statementBody());
            String alias = context.alias() == null ? null : context.alias().identifier().getText();
            return new DerivedTable(derivedQuery, alias);
        }
        String alias = context.alias() == null ? null : context.alias().identifier().getText();
        return new Table(identifierText(context.identifier()), alias);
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
            SelectBody body = new SelectBody(subquery.DISTINCT() != null);
            for (SelectBaselineParser.SelectItemContext item : subquery.selectItem()) {
                body.items().add(visitSelectItem(item));
            }
            if (subquery.fromClause() != null) {
                body.from(visitRelationExpression(subquery.fromClause().relationExpression()));
            }
            if (subquery.whereClause() != null) {
                body.where(visitExpression(subquery.whereClause().expression()));
            }
            Query subqueryQuery = new Query(body);
            if (subquery.orderClause() != null) {
                for (var item : subquery.orderClause().orderItem()) {
                    subqueryQuery.orderBy().add(visitOrderItem(item));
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
        return visitQualifiedName(context.qualifiedName());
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
            window = new WindowSpecification();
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
                window.partitionBy().add(visitExpression(expression));
            }
        }
        if (context.orderClause() != null) {
            for (var item : context.orderClause().orderItem()) {
                window.orderBy().add(visitOrderItem(item));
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
            return Expression.identifier(null, qualifiers.get(0));
        }
        return Expression.identifier(String.join(".", qualifiers.subList(0, qualifiers.size() - 1)),
                qualifiers.get(qualifiers.size() - 1));
    }

    @Override
    public OrderItem visitOrderItem(SelectBaselineParser.OrderItemContext context) {
        String direction = context.ASC() != null ? "ASC" : context.DESC() != null ? "DESC" : null;
        return new OrderItem(visitExpression(context.expression()), direction, null);
    }

    private List<String> qualifiers(SelectBaselineParser.QualifiedNameContext context) {
        List<String> qualifiers = new ArrayList<>();
        for (var identifier : context.identifier()) {
            qualifiers.add(identifierText(identifier));
        }
        return qualifiers;
    }

    private String identifierText(SelectBaselineParser.IdentifierContext context) {
        if (context.DOUBLE_QUOTED_IDENTIFIER() != null) {
            return stripQuotes(context.DOUBLE_QUOTED_IDENTIFIER().getText());
        }
        if (context.BACKTICK_QUOTED_IDENTIFIER() != null) {
            return stripQuotes(context.BACKTICK_QUOTED_IDENTIFIER().getText());
        }
        return context.getText();
    }

    private String stripQuotes(String value) {
        return value.substring(1, value.length() - 1);
    }

    private String unescape(String token, char quote) {
        String value = token.substring(1, token.length() - 1)
                .replace("\\" + quote, String.valueOf(quote))
                .replace("\\\\", "\\");
        return value;
    }
}
