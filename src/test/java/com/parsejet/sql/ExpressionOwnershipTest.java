package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.Expression;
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

}
