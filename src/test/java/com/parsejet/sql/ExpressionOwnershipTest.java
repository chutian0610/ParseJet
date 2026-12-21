package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.WindowSpecification;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExpressionOwnershipTest {
    @Test
    void functionArgumentsHaveOneOwnerAndSupportReplacement() {
        var function = (Expression.Function) Expression.function("coalesce",
                List.of(Expression.numericLiteral("1")), null);
        Expression argument = function.arguments().get(0);
        Expression replacement = Expression.numericLiteral("2");

        assertSame(function, argument.parent().orElseThrow());
        assertThrows(UnsupportedOperationException.class, () -> function.arguments().add(argument));
        var other = (Expression.Binary) Expression.binary(Expression.numericLiteral("3"),
                "=", Expression.numericLiteral("4"));
        assertThrows(IllegalArgumentException.class,
                () -> function.addArgument(other.left()));
        function.setArgument(0, replacement);

        assertTrue(argument.parent().isEmpty());
        assertSame(function, replacement.parent().orElseThrow());
        assertEquals("coalesce(2)", TestResultFactory.expression(function));

        replacement.replaceWith(Expression.numericLiteral("5"));
        assertEquals("coalesce(5)", TestResultFactory.expression(function));
    }

    @Test
    void castReplacementDetachesThePriorOperandAndRejectsSharedChildren() {
        var cast = (Expression.Cast) Expression.cast(Expression.numericLiteral("1"), "integer");
        Expression oldOperand = cast.operand();
        var other = (Expression.Binary)
                Expression.binary(Expression.numericLiteral("2"), "=", Expression.numericLiteral("3"));
        Expression sharedChild = other.left();

        assertThrows(IllegalArgumentException.class, () -> cast.operand(sharedChild));
        assertThrows(IllegalArgumentException.class, () -> oldOperand.replaceWith(sharedChild));
        assertSame(cast, cast.operand().parent().orElseThrow());
        assertSame(other, sharedChild.parent().orElseThrow());

        cast.operand(Expression.numericLiteral("4"));

        assertTrue(oldOperand.parent().isEmpty());
        assertEquals("CAST(4 AS integer)", TestResultFactory.expression(cast));
    }

    @Test
    void castOperandSupportsReplaceWith() {
        var cast = (Expression.Cast) Expression.cast(Expression.numericLiteral("1"), "integer");
        Expression operand = cast.operand();

        operand.replaceWith(Expression.numericLiteral("2"));

        assertTrue(operand.parent().isEmpty());
        assertSame(cast, cast.operand().parent().orElseThrow());
        assertEquals("CAST(2 AS integer)", TestResultFactory.expression(cast));
    }

    @Test
    void caseChildrenHaveOneOwnerAndWhenClausesSupportReplacement() {
        var caseExpression = (Expression.Case)
                Expression.caseExpression(Expression.numericLiteral("1"),
                        List.of(new Expression.WhenClause(Expression.booleanLiteral(true),
                                Expression.numericLiteral("2"))),
                        Expression.numericLiteral("3"));
        Expression operand = caseExpression.operand().orElseThrow();
        var whenClause = caseExpression.whenClauses().get(0);
        Expression condition = whenClause.condition();
        Expression result = whenClause.result();
        Expression defaultValue = caseExpression.defaultValue().orElseThrow();

        assertSame(caseExpression, operand.parent().orElseThrow());
        assertSame(caseExpression, condition.parent().orElseThrow());
        assertSame(caseExpression, result.parent().orElseThrow());
        assertSame(caseExpression, defaultValue.parent().orElseThrow());
        assertThrows(UnsupportedOperationException.class,
                () -> caseExpression.whenClauses().add(whenClause));

        caseExpression.setWhenCondition(0, Expression.booleanLiteral(false));
        Expression replacedCondition = caseExpression.whenClauses().get(0).condition();
        replacedCondition.replaceWith(Expression.identifier(null, "replaced"));
        caseExpression.setWhenResult(0, Expression.numericLiteral("6"));
        Expression replacedResult = caseExpression.whenClauses().get(0).result();
        replacedResult.replaceWith(Expression.numericLiteral("7"));
        caseExpression.operand(null);
        caseExpression.defaultValue(null);

        assertTrue(condition.parent().isEmpty());
        assertTrue(result.parent().isEmpty());
        assertTrue(defaultValue.parent().isEmpty());
        assertEquals("CASE WHEN replaced THEN 7 END",
                TestResultFactory.expression(caseExpression));
    }

    @Test
    void caseOperandAndDefaultSupportReplaceWith() {
        var caseExpression = (Expression.Case)
                Expression.caseExpression(Expression.numericLiteral("1"),
                        List.of(new Expression.WhenClause(Expression.booleanLiteral(true),
                                Expression.numericLiteral("2"))),
                        Expression.numericLiteral("3"));

        Expression operand = caseExpression.operand().orElseThrow();
        operand.replaceWith(Expression.numericLiteral("4"));
        assertTrue(operand.parent().isEmpty());
        assertSame(caseExpression, caseExpression.operand().orElseThrow().parent().orElseThrow());

        Expression defaultValue = caseExpression.defaultValue().orElseThrow();
        defaultValue.replaceWith(Expression.numericLiteral("5"));
        assertTrue(defaultValue.parent().isEmpty());
        assertSame(caseExpression, caseExpression.defaultValue().orElseThrow().parent().orElseThrow());

        assertEquals("CASE 4 WHEN true THEN 2 ELSE 5 END",
                TestResultFactory.expression(caseExpression));
    }

    @Test
    void predicateValuesHaveOneOwnerAndFixedShapesKeepArity() {
        var between = (Expression.Predicate)
                Expression.between(Expression.numericLiteral("1"),
                        Expression.numericLiteral("2"), Expression.numericLiteral("3"), false);
        Expression low = between.values().get(0);

        assertSame(between, low.parent().orElseThrow());
        assertThrows(UnsupportedOperationException.class, () -> between.values().add(low));
        assertThrows(IllegalArgumentException.class, () -> between.addValue(low));
        between.setValue(1, Expression.numericLiteral("4"));
        assertEquals("1 BETWEEN 2 AND 4", TestResultFactory.expression(between));

        var in = (Expression.Predicate)
                Expression.in(Expression.numericLiteral("1"),
                        List.of(Expression.numericLiteral("2")), false);
        Expression value = in.values().get(0);

        in.addValue(Expression.numericLiteral("3"));
        value.replaceWith(Expression.numericLiteral("4"));
        assertEquals("1 IN (4, 3)", TestResultFactory.expression(in));
    }

    @Test
    void predicateOperandSupportsReplaceWith() {
        var between = (Expression.Predicate)
                Expression.between(Expression.numericLiteral("1"),
                        Expression.numericLiteral("2"), Expression.numericLiteral("3"), false);
        Expression operand = between.operand();

        operand.replaceWith(Expression.numericLiteral("4"));

        assertTrue(operand.parent().isEmpty());
        assertSame(between, between.operand().parent().orElseThrow());
        assertEquals("4 BETWEEN 2 AND 3", TestResultFactory.expression(between));
    }

    @Test
    void inListSupportsRemoveValue() {
        var in = (Expression.Predicate)
                Expression.in(Expression.numericLiteral("1"),
                        List.of(Expression.numericLiteral("2"), Expression.numericLiteral("3")), false);

        Expression removed = in.removeValue(0);

        assertTrue(removed.parent().isEmpty());
        assertEquals("1 IN (3)", TestResultFactory.expression(in));
    }

    @Test
    void unaryAndBinarySettersDetachReplacedChildren() {
        var unary = (Expression.Unary)
                Expression.unary("-", Expression.numericLiteral("1"));
        Expression oldOperand = unary.operand();

        unary.operand(Expression.numericLiteral("2"));

        assertTrue(oldOperand.parent().isEmpty());

        var binary = (Expression.Binary)
                Expression.binary(Expression.numericLiteral("3"), "=",
                        Expression.numericLiteral("4"));
        Expression oldLeft = binary.left();
        Expression oldRight = binary.right();

        binary.left(Expression.numericLiteral("5"));
        binary.right(Expression.numericLiteral("6"));

        assertTrue(oldLeft.parent().isEmpty());
        assertTrue(oldRight.parent().isEmpty());
    }

    @Test
    void unaryAndBinarySupportReplaceWith() {
        var unary = (Expression.Unary) Expression.unary("-", Expression.numericLiteral("1"));
        Expression unaryOperand = unary.operand();
        unaryOperand.replaceWith(Expression.numericLiteral("2"));
        assertTrue(unaryOperand.parent().isEmpty());
        assertSame(unary, unary.operand().parent().orElseThrow());
        assertEquals("-2", TestResultFactory.expression(unary));

        var binary = (Expression.Binary)
                Expression.binary(Expression.numericLiteral("3"), "=", Expression.numericLiteral("4"));
        Expression left = binary.left();
        left.replaceWith(Expression.numericLiteral("5"));
        assertTrue(left.parent().isEmpty());
        assertSame(binary, binary.left().parent().orElseThrow());
        assertEquals("5 = 4", TestResultFactory.expression(binary));

        Expression right = binary.right();
        right.replaceWith(Expression.numericLiteral("6"));
        assertTrue(right.parent().isEmpty());
        assertSame(binary, binary.right().parent().orElseThrow());
        assertEquals("5 = 6", TestResultFactory.expression(binary));
    }

    @Test
    void functionSupportsRemoveArgument() {
        var function = (Expression.Function) Expression.function("coalesce",
                List.of(Expression.numericLiteral("1"), Expression.numericLiteral("2")), null);

        Expression removed = function.removeArgument(0);

        assertTrue(removed.parent().isEmpty());
        assertEquals("coalesce(2)", TestResultFactory.expression(function));
    }

    @Test
    void windowPartitionByEnforcesOwnership() {
        var window = WindowSpecification.of();
        Expression expression = Expression.numericLiteral("1");
        window.addPartitionBy(expression);
        assertTrue(expression.parent().isEmpty());

        var function = (Expression.Function) Expression.function("row_number", List.of(), window);
        assertSame(function, expression.parent().orElseThrow());

        assertThrows(UnsupportedOperationException.class, () -> window.partitionBy().add(expression));

        var other = (Expression.Binary)
                Expression.binary(Expression.numericLiteral("2"), "=", Expression.numericLiteral("3"));
        assertThrows(IllegalArgumentException.class, () -> window.addPartitionBy(other.left()));

        expression.replaceWith(Expression.numericLiteral("4"));
        assertTrue(expression.parent().isEmpty());
        assertSame(function, window.partitionBy().get(0).parent().orElseThrow());
    }

}
