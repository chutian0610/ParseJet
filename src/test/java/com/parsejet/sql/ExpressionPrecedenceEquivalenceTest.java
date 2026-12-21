package com.parsejet.sql;

import static com.parsejet.sql.ExpressionPrecedence.ADDITIVE;
import static com.parsejet.sql.ExpressionPrecedence.AND;
import static com.parsejet.sql.ExpressionPrecedence.MULTIPLICATIVE;
import static com.parsejet.sql.ExpressionPrecedence.NOT;
import static com.parsejet.sql.ExpressionPrecedence.OR;
import static com.parsejet.sql.ExpressionPrecedence.PIPES;
import static com.parsejet.sql.ExpressionPrecedence.PREDICATE;
import static com.parsejet.sql.ExpressionPrecedence.SIGN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.QueryBody;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.Relation;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class ExpressionPrecedenceEquivalenceTest {
    @Test
    void exposesTheDialectBindingContractUsedByParsingAndRendering() {
        assertEquals(1, OR.leftBinding(Dialect.POSTGRESQL_18));
        assertEquals(2, AND.leftBinding(Dialect.POSTGRESQL_18));
        assertEquals(3, NOT.prefixOperandBinding());
        assertEquals(4, PREDICATE.leftBinding(Dialect.POSTGRESQL_18,
                Expression.PredicateShape.COMPARISON));
        assertEquals(5, PREDICATE.leftBinding(Dialect.POSTGRESQL_18,
                Expression.PredicateShape.IN));
        assertEquals(6, PIPES.leftBinding(Dialect.POSTGRESQL_18));
        assertEquals(7, ADDITIVE.leftBinding(Dialect.POSTGRESQL_18));
        assertEquals(9, MULTIPLICATIVE.leftBinding(Dialect.POSTGRESQL_18));
        assertEquals(10, SIGN.prefixOperandBinding());

        assertEquals(1, OR.leftBinding(Dialect.MYSQL_8_4));
        assertEquals(1, PIPES.leftBinding(Dialect.MYSQL_8_4));
        assertEquals(2, AND.leftBinding(Dialect.MYSQL_8_4));
        assertEquals(3, PREDICATE.leftBinding(Dialect.MYSQL_8_4,
                Expression.PredicateShape.BETWEEN));
        assertEquals(4, PREDICATE.leftBinding(Dialect.MYSQL_8_4,
                Expression.PredicateShape.COMPARISON));
        assertEquals(4, PREDICATE.leftBinding(Dialect.MYSQL_8_4,
                Expression.PredicateShape.IN));
        assertEquals(10, SIGN.prefixOperandBinding());
    }

    @Test
    void preservesStructureForGeneratedExpressionCombinations() {
        List<Expression> expressions = expressionPool();
        int checked = 0;
        for (SqlParser parser : parsers()) {
            for (Expression expression : expressions) {
                assertStructuralRoundTrip(parser, expression);
                checked++;
            }
        }
        assertEquals(2 * expressions.size(), checked);
    }

    private static List<SqlParser> parsers() {
        return List.of(SqlParser.postgreSql18(), SqlParser.mySql84());
    }

    private static void assertStructuralRoundTrip(SqlParser parser, Expression expected) {
        String sql = "SELECT * FROM t WHERE " + TestResultFactory.expression(expected);
        Ast ast = assertInstanceOf(Ast.class, parser.parseSingle(sql), sql);
        SelectBody select = assertInstanceOf(SelectBody.class, ast.asSelectStatement().query().body(), sql);
        Expression parsed = select.where().orElseThrow();
        assertEquals(structure(expected), structure(parsed), sql);

        String generated = TestResultFactory.generatedSql(SqlGenerator.generate(ast));
        Ast reparsed = assertInstanceOf(Ast.class, parser.parseSingle(generated), generated);
        SelectBody reparsedSelect = assertInstanceOf(
                SelectBody.class, reparsed.asSelectStatement().query().body(), generated);
        assertEquals(structure(parsed), structure(reparsedSelect.where().orElseThrow()), generated);
        assertEquals(generated,
                TestResultFactory.generatedSql(SqlGenerator.generate(reparsed)), generated);
    }

    private static List<Expression> expressionPool() {
        Supplier<Expression> one = () -> Expression.numericLiteral("1");
        Supplier<Expression> two = () -> Expression.numericLiteral("2");
        Supplier<Expression> three = () -> Expression.numericLiteral("3");
        Supplier<Expression> a = () -> Expression.identifier(null, "a");
        Supplier<Expression> b = () -> Expression.identifier(null, "b");
        List<Supplier<Expression>> bases = List.of(
                one,
                two,
                a,
                b,
                () -> Expression.stringLiteral("x", Expression.QuoteStyle.SINGLE),
                () -> Expression.booleanLiteral(true),
                () -> Expression.function("parse_value",
                        List.of(Expression.binary(Expression.identifier(null, "a"),
                                "+", Expression.identifier(null, "b"))), null),
                () -> Expression.cast(Expression.binary(Expression.identifier(null, "a"),
                        "*", Expression.identifier(null, "b")), "INTEGER"),
                () -> Expression.caseExpression(Expression.identifier(null, "a"),
                        List.of(new Expression.WhenClause(Expression.booleanLiteral(true), one.get())),
                        Expression.binary(two.get(), "+", three.get())),
                () -> {
                    SelectBody body = SelectBody.of(false);
                    body.items().add(SelectItem.of(Expression.binary(
                            Expression.identifier(null, "a"), "+", Expression.identifier(null, "b"))));
                    body.from(Table.of("lookup", null));
                    return Expression.subquery(Query.of(body));
                });
        List<Expression> expressions = new ArrayList<>();

        for (Supplier<Expression> base : bases) {
            expressions.add(Expression.unary("NOT", base.get()));
            expressions.add(Expression.unary("-", base.get()));
        }
        for (String operator : operators()) {
            for (Supplier<Expression> left : bases) {
                for (Supplier<Expression> right : bases) {
                    expressions.add(combine(left.get(), operator, right.get(), three.get()));
                }
            }
        }

        Supplier<Expression> left = () -> Expression.binary(a.get(), "+", b.get());
        Supplier<Expression> right = () -> Expression.binary(a.get(), "*", b.get());
        Supplier<Expression> pipes = () -> Expression.binary(a.get(), "||", b.get());
        Supplier<Expression> comparison = () -> Expression.binary(a.get(), "=", b.get());
        for (String operator : operators()) {
            expressions.add(combine(left.get(), operator, right.get(), three.get()));
            expressions.add(combine(pipes.get(), operator, comparison.get(), three.get()));
            expressions.add(combine(comparison.get(), operator, pipes.get(), three.get()));
            expressions.add(combine(Expression.unary("NOT", a.get()), operator,
                    Expression.unary("-", b.get()), three.get()));
        }
        return expressions;
    }

    private static List<String> operators() {
        return List.of(
                "OR",
                "AND",
                "=",
                "<>",
                "<",
                "<=",
                ">",
                ">=",
                "||",
                "+",
                "-",
                "*",
                "/",
                "%",
                "IN",
                "NOT IN",
                "BETWEEN",
                "NOT BETWEEN",
                "LIKE",
                "NOT LIKE",
                "IS NULL",
                "IS NOT NULL");
    }

    private static Expression combine(Expression left, String operator, Expression right, Expression high) {
        return switch (operator) {
            case "OR", "AND", "=", "<>", "<", "<=", ">", ">=", "||", "+", "-", "*", "/", "%" ->
                    Expression.binary(left, operator, right);
            case "IN" -> Expression.in(left, List.of(right), false);
            case "NOT IN" -> Expression.in(left, List.of(right), true);
            case "BETWEEN" -> Expression.between(left, right, high, false);
            case "NOT BETWEEN" -> Expression.between(left, right, high, true);
            case "LIKE" -> Expression.pattern(left, right, false);
            case "NOT LIKE" -> Expression.pattern(left, right, true);
            case "IS NULL" -> Expression.isNull(left, false);
            case "IS NOT NULL" -> Expression.isNull(left, true);
            default -> throw new IllegalArgumentException("unsupported operator: " + operator);
        };
    }

    private static String structure(Expression expression) {
        if (expression instanceof Expression.PreservedLiteral literal) {
            return "literal:" + literal.lexicalForm();
        }
        if (expression instanceof Expression.Literal literal) {
            return "literal:" + TestResultFactory.expression(literal);
        }
        if (expression instanceof Expression.Identifier identifier) {
            return "identifier:" + identifier.qualifier().orElse("") + ":" + identifier.name();
        }
        if (expression instanceof Expression.Unary unary) {
            return "unary:" + unary.operator() + "[" + structure(unary.operand()) + "]";
        }
        if (expression instanceof Expression.Binary binary) {
            return "binary:" + binary.operator() + "["
                    + structure(binary.left()) + "," + structure(binary.right()) + "]";
        }
        if (expression instanceof Expression.Predicate predicate) {
            StringJoiner values = new StringJoiner(",");
            for (Expression value : predicate.values()) {
                values.add(structure(value));
            }
            String subquery = predicate.subquery().map(TestResultFactory::query).orElse("");
            return "predicate:" + predicate.kind() + ":" + predicate.negated() + "["
                    + structure(predicate.operand()) + ",values[" + values + "],subquery[" + subquery + "]]";
        }
        if (expression instanceof Expression.Function function) {
            StringJoiner arguments = new StringJoiner(",");
            for (Expression argument : function.arguments()) {
                arguments.add(structure(argument));
            }
            return "function:" + function.name() + "[" + arguments + "],generated["
                    + TestResultFactory.expression(function) + "]";
        }
        if (expression instanceof Expression.Cast cast) {
            return "cast:" + cast.typeName() + "[" + structure(cast.operand()) + "]";
        }
        if (expression instanceof Expression.Case caseExpression) {
            StringJoiner clauses = new StringJoiner(",");
            for (Expression.WhenClause clause : caseExpression.whenClauses()) {
                clauses.add(structure(clause.condition()) + "->" + structure(clause.result()));
            }
            String operand = caseExpression.operand()
                    .map(ExpressionPrecedenceEquivalenceTest::structure).orElse("none");
            String defaultValue = caseExpression.defaultValue()
                    .map(ExpressionPrecedenceEquivalenceTest::structure).orElse("none");
            return "case:[" + operand + "],clauses[" + clauses + "],default[" + defaultValue + "]";
        }
        if (expression instanceof Expression.Subquery subquery) {
            return "subquery:" + queryStructure(subquery.query());
        }
        throw new IllegalArgumentException("unsupported test expression: " + expression.getClass().getName());
    }

    private static String queryStructure(Query query) {
        if (!query.ctes().isEmpty() || !query.orderBy().isEmpty()
                || query.limit().isPresent() || query.offset().isPresent()) {
            throw new IllegalArgumentException(
                    "unsupported query structure for expression pool comparison");
        }
        return "ctes[],body[" + queryBodyStructure(query.body()) + "]";
    }

    private static String queryBodyStructure(QueryBody body) {
        if (body instanceof SelectBody select) {
            StringJoiner items = new StringJoiner(",");
            for (SelectItem item : select.items()) {
                items.add(item.isStar()
                        ? "star:" + String.join(".", item.starQualifiers())
                        : structure(item.expression()) + ":" + item.alias().orElse("none"));
            }
            StringJoiner groupBy = new StringJoiner(",");
            for (Expression expression : select.groupBy()) {
                groupBy.add(structure(expression));
            }
            return "select:distinct[" + select.distinct() + "],items[" + items + "],from["
                    + select.from().map(ExpressionPrecedenceEquivalenceTest::relationStructure).orElse("none")
                    + "],where["
                    + select.where().map(ExpressionPrecedenceEquivalenceTest::structure).orElse("none")
                    + "],group[" + groupBy + "],having["
                    + select.having().map(ExpressionPrecedenceEquivalenceTest::structure).orElse("none") + "]";
        }
        throw new IllegalArgumentException("unsupported query body: " + body.getClass().getName());
    }

    private static String relationStructure(Relation relation) {
        if (relation instanceof Table table) {
            return "table:" + table.name() + ":" + table.alias().orElse("none");
        }
        throw new IllegalArgumentException("unsupported relation: " + relation.getClass().getName());
    }
}
