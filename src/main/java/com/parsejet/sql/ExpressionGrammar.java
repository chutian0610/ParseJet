package com.parsejet.sql;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.Expression.PredicateShape;
import com.parsejet.sql.ast.OrderItem;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.WindowSpecification;
import com.parsejet.sql.ExpressionPrecedence;
import com.parsejet.sql.SqlLexer.ParseException;
import com.parsejet.sql.SqlLexer.Token;
import com.parsejet.sql.SqlLexer.TokenType;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BinaryOperator;

final class ExpressionGrammar {
    interface QuerySubparser {
        Query parseQuery(boolean allowLimit);
    }

    private final ParserCursor cursor;
    private QuerySubparser querySubparser;

    ExpressionGrammar(ParserCursor cursor) {
        this.cursor = cursor;
    }

    void linkQuerySubparser(QuerySubparser subparser) {
        this.querySubparser = subparser;
    }

    Expression parseExpression(int minBindingPower) {
        cursor.enter();
        try {
            Expression left = parseUnary();
            while (true) {
                Token token = cursor.current();
                if (token.isKeyword("IS")) {
                    int leftPower = ExpressionPrecedence.PREDICATE.leftBinding(
                            cursor.dialect(), PredicateShape.IS_NULL);
                    if (leftPower < minBindingPower) {
                        break;
                    }
                    cursor.next();
                    boolean isNotNull = cursor.consumeKeyword("NOT");
                    cursor.expectKeyword("NULL");
                    left = Expression.isNull(left, isNotNull);
                    continue;
                }
                Binding binding = infixBinding(token);
                if (binding == null) {
                    break;
                }
                if (binding.leftPower < minBindingPower) {
                    break;
                }
                cursor.next();
                if (binding.predicate != null) {
                    if (binding.negated) {
                        cursor.next();
                    }
                    left = finishPredicate(binding.predicate, binding.negated, binding.rightPower, left);
                    continue;
                }
                Expression right = parseExpression(binding.rightPower);
                left = binding.finish().apply(left, right);
            }
            return left;
        } finally {
            cursor.exit();
        }
    }

    private Expression parseUnary() {
        Token current = cursor.current();
        if (current.isKeyword("NOT")) {
            cursor.next();
            return Expression.unary("NOT", parseExpression(
                    ExpressionPrecedence.NOT.prefixOperandBinding()));
        }
        if (current.type() == TokenType.MINUS) {
            cursor.next();
            return Expression.unary("-", parseExpression(ExpressionPrecedence.SIGN.prefixOperandBinding()));
        }
        if (current.type() == TokenType.PLUS) {
            cursor.next();
            return parseExpression(ExpressionPrecedence.SIGN.prefixOperandBinding());
        }
        if (current.type() == TokenType.TILDE) {
            cursor.next();
            return Expression.unary("~", parseExpression(
                    ExpressionPrecedence.SIGN.prefixOperandBinding()));
        }
        return parsePrimary();
    }

    private Expression parsePrimary() {
        Token token = cursor.current();
        switch (token.type()) {
            case NUMBER -> {
                cursor.next();
                return Expression.numericLiteral(token.text());
            }
            case SINGLE_QUOTED_TEXT -> {
                cursor.next();
                if (cursor.dialect() == Dialect.POSTGRESQL_18) {
                    return Expression.preservedLiteral(token.text());
                }
                return Expression.stringLiteral(
                        cursor.unescapeString(token.text()), Expression.QuoteStyle.SINGLE);
            }
            case ESCAPED_TEXT, DOLLAR_QUOTED_TEXT -> {
                cursor.next();
                return Expression.preservedLiteral(token.text());
            }
            case DOUBLE_QUOTED_TEXT -> {
                if (cursor.dialect() != Dialect.MYSQL_8_4) {
                    throw new ParseException(token.offset(), "expected expression");
                }
                cursor.next();
                return Expression.stringLiteral(
                        cursor.unescapeString(token.text()), Expression.QuoteStyle.DOUBLE);
            }
            case DOUBLE_QUOTED_IDENTIFIER -> {
                cursor.next();
                return parseIdentifierTail(Expression.quotedIdentifier(
                        token.text().substring(1, token.text().length() - 1), '"'));
            }
            case BACKTICK_QUOTED_IDENTIFIER -> {
                cursor.next();
                return parseIdentifierTail(Expression.quotedIdentifier(
                        token.text().substring(1, token.text().length() - 1), '`'));
            }
            case LEFT_PAREN -> {
                cursor.next();
                if (cursor.current().isKeyword("SELECT") || cursor.current().isKeyword("WITH")) {
                    Query query = querySubparser.parseQuery(true);
                    cursor.expect(TokenType.RIGHT_PAREN, "expected ) after subquery");
                    return Expression.subquery(query);
                }
                Expression expression = parseExpression(0);
                cursor.expect(TokenType.RIGHT_PAREN, "expected ) after expression");
                return expression;
            }
            default -> {
            }
        }
        if (token.isKeyword("NULL")) {
            cursor.next();
            return Expression.nullLiteral();
        }
        if (token.isKeyword("TRUE") || token.isKeyword("FALSE")) {
            cursor.next();
            return Expression.booleanLiteral(token.isKeyword("TRUE"));
        }
        if (token.isKeyword("CASE")) {
            return parseCase();
        }
        if (token.isKeyword("CAST")) {
            cursor.next();
            cursor.expect(TokenType.LEFT_PAREN, "expected ( after CAST");
            Expression operand = parseExpression(0);
            cursor.expectKeyword("AS");
            Token typeName = cursor.expectIdentifier();
            cursor.expect(TokenType.RIGHT_PAREN, "expected ) after CAST");
            return Expression.cast(operand, typeName.text());
        }
        if (token.type() == TokenType.IDENTIFIER) {
            cursor.next();
            return parseIdentifierTail(Expression.identifier(null, token.text()));
        }
        throw new ParseException(token.offset(), "expected expression");
    }

    private Expression parseIdentifierTail(Expression expression) {
        while (cursor.current().type() == TokenType.DOT) {
            cursor.next();
            if (cursor.current().type() == TokenType.STAR) {
                cursor.next();
                return Expression.star(List.of(cursor.identifierText(expression)));
            }
            Token name = cursor.expectIdentifier();
            expression = Expression.identifier(cursor.identifierText(expression), name.text());
        }
        if (cursor.current().type() == TokenType.LEFT_PAREN) {
            cursor.next();
            List<Expression> arguments = new ArrayList<>();
            if (cursor.current().type() != TokenType.RIGHT_PAREN) {
                do {
                    arguments.add(parseExpression(0));
                } while (cursor.consume(TokenType.COMMA));
            }
            cursor.expect(TokenType.RIGHT_PAREN, "expected ) after function arguments");
            WindowSpecification window = null;
            if (cursor.current().isKeyword("OVER")) {
                cursor.next();
                if (cursor.current().type() == TokenType.LEFT_PAREN) {
                    cursor.next();
                    window = parseWindowSpecification(true);
                    cursor.expect(TokenType.RIGHT_PAREN, "expected ) after OVER");
                } else {
                    Token name = cursor.expectIdentifier();
                    window = WindowSpecification.of();
                    window.referencedName(name.text());
                }
            }
            return Expression.function(cursor.identifierText(expression), arguments, window);
        }
        return expression;
    }

    Expression parseCase() {
        cursor.expectKeyword("CASE");
        Expression operand = null;
        if (!cursor.current().isKeyword("WHEN")) {
            operand = parseExpression(0);
        }
        List<Expression.WhenClause> clauses = new ArrayList<>();
        while (cursor.current().isKeyword("WHEN")) {
            cursor.next();
            Expression condition = parseExpression(0);
            cursor.expectKeyword("THEN");
            clauses.add(new Expression.WhenClause(condition, parseExpression(0)));
        }
        Expression defaultValue = null;
        if (cursor.current().isKeyword("ELSE")) {
            cursor.next();
            defaultValue = parseExpression(0);
        }
        cursor.expectKeyword("END");
        return Expression.caseExpression(operand, clauses, defaultValue);
    }

    WindowSpecification parseWindowSpecification(boolean inline) {
        WindowSpecification window = WindowSpecification.of();
        if (!inline && cursor.current().type() == TokenType.RIGHT_PAREN) {
            return window;
        }
        if (cursor.current().isKeyword("PARTITION")) {
            cursor.next();
            cursor.expectKeyword("BY");
            do {
                window.addPartitionBy(parseExpression(0));
            } while (cursor.consume(TokenType.COMMA));
        }
        if (cursor.current().isKeyword("ORDER")) {
            cursor.next();
            cursor.expectKeyword("BY");
            do {
                Expression expression = parseExpression(0);
                String direction = null;
                if (cursor.current().isKeyword("ASC") || cursor.current().isKeyword("DESC")) {
                    direction = cursor.current().text().toUpperCase(java.util.Locale.ROOT);
                    cursor.next();
                }
                window.orderBy().add(OrderItem.of(expression, direction, null));
            } while (cursor.consume(TokenType.COMMA));
        }
        return window;
    }

    private record Binding(PredicateShape predicate, boolean negated, int leftPower, int rightPower,
                           BinaryOperator<Expression> finish) {
    }

    private Binding infixBinding(Token token) {
        if (token.isKeyword("AND")) {
            return binding(ExpressionPrecedence.AND, (left, right) -> Expression.binary(left, "AND", right));
        }
        if (token.isKeyword("OR")) {
            return binding(ExpressionPrecedence.OR, (left, right) -> Expression.binary(left, "OR", right));
        }
        String operator = comparisonOperator(token);
        if (operator != null) {
            return binding(ExpressionPrecedence.PREDICATE, PredicateShape.COMPARISON,
                    (left, right) -> Expression.binary(left, operator, right));
        }
        boolean negated = token.isKeyword("NOT");
        PredicateShape predicate = predicateShape(negated ? cursor.peek() : token);
        if (predicate != null) {
            return new Binding(predicate, negated,
                    ExpressionPrecedence.PREDICATE.leftBinding(cursor.dialect(), predicate),
                    ExpressionPrecedence.PREDICATE.rightBinding(cursor.dialect(), predicate), null);
        }
        if (token.type() == TokenType.CONCAT) {
            return binding(ExpressionPrecedence.PIPES, (left, right) -> Expression.binary(left, "||", right));
        }
        if (token.type() == TokenType.PLUS || token.type() == TokenType.MINUS) {
            String arithmeticOperator = token.text();
            return binding(ExpressionPrecedence.ADDITIVE,
                    (left, right) -> Expression.binary(left, arithmeticOperator, right));
        }
        if (isPgGenericOperator(token)) {
            if (cursor.dialect() != Dialect.POSTGRESQL_18) {
                throw new ParseException(token.offset(),
                        token.text() + " operator is only supported by PostgreSQL",
                        ParseErrorKind.UNSUPPORTED_CONSTRUCT);
            }
            String pgOperator = token.text();
            return binding(ExpressionPrecedence.PG_GENERIC,
                    (left, right) -> Expression.binary(left, pgOperator, right));
        }
        if (token.type() == TokenType.STAR || token.type() == TokenType.SLASH || token.type() == TokenType.PERCENT) {
            return binding(ExpressionPrecedence.MULTIPLICATIVE,
                    (left, right) -> Expression.binary(left, token.text(), right));
        }
        return null;
    }

    private static boolean isPgGenericOperator(Token token) {
        return switch (token.type()) {
            case AMPERSAND, PIPE, HASH, SHIFT_LEFT, SHIFT_RIGHT, JSON_ARROW, JSON_ARROW_TEXT,
                    HASH_ARROW, HASH_ARROW_TEXT, TILDE, TILDE_MATCH_CI, TILDE_NOT_MATCH,
                    TILDE_NOT_MATCH_CI, AT_ARROW_RIGHT, AT_LESS_THAN, DOUBLE_AMPERSAND, ADJACENT -> true;
            default -> false;
        };
    }

    private Binding binding(ExpressionPrecedence precedence, PredicateShape predicateShape,
                            BinaryOperator<Expression> finish) {
        int leftPower = precedence.leftBinding(cursor.dialect(), predicateShape);
        return new Binding(null, false, leftPower, precedence.rightBinding(cursor.dialect(), predicateShape), finish);
    }

    private Binding binding(ExpressionPrecedence precedence,
                            BinaryOperator<Expression> finish) {
        int leftPower = precedence.leftBinding(cursor.dialect());
        return new Binding(null, false, leftPower, precedence.rightBinding(cursor.dialect()), finish);
    }

    private PredicateShape predicateShape(Token token) {
        if (token.isKeyword("IN")) {
            return token.text().toUpperCase(java.util.Locale.ROOT).equals("IN")
                    ? PredicateShape.IN : PredicateShape.LIKE;
        }
        if (token.isKeyword("BETWEEN")) {
            return PredicateShape.BETWEEN;
        }
        if (token.isKeyword("LIKE")) {
            return PredicateShape.LIKE;
        }
        return null;
    }

    private Expression finishPredicate(PredicateShape predicate, boolean negated, int rightPower,
                                       Expression left) {
        return switch (predicate) {
            case IN -> {
                cursor.expect(TokenType.LEFT_PAREN, "expected ( after IN");
                if (cursor.current().isKeyword("SELECT") || cursor.current().isKeyword("WITH")) {
                    Query subquery = querySubparser.parseQuery(cursor.dialect() != Dialect.MYSQL_8_4);
                    cursor.expect(TokenType.RIGHT_PAREN, "expected ) after IN subquery");
                    yield Expression.inSubquery(left, subquery, negated);
                }
                List<Expression> values = new ArrayList<>();
                values.add(parseExpression(0));
                while (cursor.consume(TokenType.COMMA)) {
                    values.add(parseExpression(0));
                }
                cursor.expect(TokenType.RIGHT_PAREN, "expected ) after IN values");
                yield Expression.in(left, values, negated);
            }
            case BETWEEN -> {
                Expression low = parseExpression(rightPower);
                cursor.expectKeyword("AND");
                Expression high = parseExpression(rightPower);
                yield Expression.between(left, low, high, negated);
            }
            case LIKE -> Expression.pattern(left, parseExpression(rightPower), negated);
            case COMPARISON, IS_NULL -> throw new IllegalStateException(
                    "direct infix parsing does not produce " + predicate);
        };
    }

    private String comparisonOperator(Token token) {
        return switch (token.type()) {
            case EQUAL, NOT_EQUAL, LESS, LESS_EQUAL, GREATER, GREATER_EQUAL -> token.text();
            default -> null;
        };
    }
}
