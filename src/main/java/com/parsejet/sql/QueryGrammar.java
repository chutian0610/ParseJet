package com.parsejet.sql;

import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.DerivedTable;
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
import com.parsejet.sql.ast.SetOperation;
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.WindowSpecification;
import com.parsejet.sql.SqlLexer.ParseException;
import com.parsejet.sql.SqlLexer.Token;
import com.parsejet.sql.SqlLexer.TokenType;
import java.util.ArrayList;
import java.util.List;

final class QueryGrammar {
    private final ParserCursor cursor;
    private final ExpressionGrammar expressions;

    QueryGrammar(ParserCursor cursor, ExpressionGrammar expressions) {
        this.cursor = cursor;
        this.expressions = expressions;
    }

    Query parseQuery() {
        return parseQuery(true);
    }

    Query parseQuery(boolean allowLimit) {
        cursor.enter();
        try {
            Query query = cursor.current().isKeyword("WITH")
                    ? parseQueryWithCtes() : Query.of(parseSetOperations());
            parseOrderLimitOffset(query, allowLimit);
            return query;
        } finally {
            cursor.exit();
        }
    }

    private Query parseQueryWithCtes() {
        cursor.expectKeyword("WITH");
        List<Cte> ctes = new ArrayList<>();
        do {
            Token name = cursor.expectIdentifier();
            cursor.expectKeyword("AS");
            cursor.expect(TokenType.LEFT_PAREN, "expected ( after CTE name");
            Query cteQuery = parseQuery();
            cursor.expect(TokenType.RIGHT_PAREN, "expected ) after CTE query");
            ctes.add(Cte.of(name.text(), cteQuery));
        } while (cursor.consume(TokenType.COMMA));

        QueryBody body = parseSetOperations();
        Query query = Query.of(body);
        query.addAllCtes(ctes);
        return query;
    }

    private QueryBody parseSetOperations() {
        QueryBody left = parseSelect();
        while (cursor.current().isKeyword("UNION") || cursor.current().isKeyword("INTERSECT")
                || cursor.current().isKeyword("EXCEPT")) {
            String operator = cursor.current().text().toUpperCase(java.util.Locale.ROOT);
            cursor.next();
            String quantifier = null;
            if (cursor.current().isKeyword("ALL")) {
                quantifier = "ALL";
                cursor.next();
            } else if (cursor.current().isKeyword("DISTINCT")) {
                quantifier = "DISTINCT";
                cursor.next();
            }
            QueryBody right = parseSelect();
            left = SetOperation.of(operator, quantifier, left, right);
        }
        return left;
    }

    private SelectBody parseSelect() {
        cursor.expectKeyword("SELECT");
        boolean distinct = false;
        if (cursor.current().isKeyword("DISTINCT")) {
            distinct = true;
            cursor.next();
        }
        SelectBody body = SelectBody.of(distinct);
        do {
            body.addItem(parseSelectItem());
        } while (cursor.consume(TokenType.COMMA));

        if (cursor.current().isKeyword("FROM")) {
            cursor.next();
            if (!cursor.current().isKeyword("SELECT") && cursor.current().type() == TokenType.IDENTIFIER
                    && (cursor.current().isKeyword("WHERE") || cursor.current().isKeyword("GROUP")
                    || cursor.current().isKeyword("HAVING") || cursor.current().isKeyword("WINDOW"))) {
                throw new ParseException(cursor.current().offset(), "expected identifier");
            }
            body.from(parseRelation());
        }
        if (cursor.current().isKeyword("WHERE")) {
            cursor.next();
            body.where(expressions.parseExpression(0));
        }
        if (cursor.current().isKeyword("GROUP")) {
            cursor.next();
            cursor.expectKeyword("BY");
            do {
                body.addGroupBy(expressions.parseExpression(0));
            } while (cursor.consume(TokenType.COMMA));
        }
        if (cursor.current().isKeyword("HAVING")) {
            cursor.next();
            body.having(expressions.parseExpression(0));
        }
        if (cursor.current().isKeyword("WINDOW")) {
            cursor.next();
            do {
                Token name = cursor.expectIdentifier();
                cursor.expectKeyword("AS");
                cursor.expect(TokenType.LEFT_PAREN, "expected ( after WINDOW name");
                WindowSpecification window = expressions.parseWindowSpecification(false);
                cursor.expect(TokenType.RIGHT_PAREN, "expected ) after window definition");
                body.putWindow(name.text(), window);
            } while (cursor.consume(TokenType.COMMA));
        }
        return body;
    }

    private SelectItem parseSelectItem() {
        if (cursor.current().type() == TokenType.STAR) {
            cursor.next();
            return SelectItem.star();
        }
        Expression expression = expressions.parseExpression(0);
        String alias = parseAlias();
        return alias == null ? SelectItem.of(expression) : SelectItem.of(expression, alias);
    }

    private Relation parseRelation() {
        Relation left = parsePrimaryRelation();
        while (true) {
            if (cursor.consume(TokenType.COMMA)) {
                left = Join.of(JoinKind.COMMA, left, parsePrimaryRelation(), null);
                continue;
            }
            JoinKind joinKind = parseJoinKind();
            if (joinKind == null) {
                return left;
            }
            Relation right = parsePrimaryRelation();
            JoinCriterion criterion = null;
            if (cursor.current().isKeyword("ON")) {
                cursor.next();
                criterion = JoinCriterion.on(expressions.parseExpression(0));
            } else if (cursor.current().isKeyword("USING")) {
                cursor.next();
                cursor.expect(TokenType.LEFT_PAREN, "expected ( after USING");
                List<String> columns = new ArrayList<>();
                do {
                    Token column = cursor.expectIdentifier();
                    columns.add(column.text());
                } while (cursor.consume(TokenType.COMMA));
                cursor.expect(TokenType.RIGHT_PAREN, "expected ) after USING columns");
                criterion = JoinCriterion.using(columns);
            } else if (joinKind == JoinKind.INNER && cursor.dialect() == Dialect.POSTGRESQL_18) {
                throw new ParseException(cursor.current().offset(),
                        "qualified JOIN requires ON or USING", ParseErrorKind.SYNTAX);
            } else if (joinKind != JoinKind.INNER && joinKind != JoinKind.CROSS) {
                throw new ParseException(cursor.current().offset(),
                        canonicalJoinSyntax(joinKind) + " requires ON or USING",
                        ParseErrorKind.SYNTAX);
            }
            left = Join.of(joinKind, left, right, criterion);
        }
    }

    private JoinKind parseJoinKind() {
        if (cursor.current().isKeyword("JOIN")) {
            cursor.next();
            return JoinKind.INNER;
        }
        if (cursor.current().isKeyword("CROSS")) {
            cursor.next();
            cursor.expectKeyword("JOIN");
            return JoinKind.CROSS;
        }
        if (cursor.current().isKeyword("INNER")) {
            cursor.next();
        } else if (cursor.current().isKeyword("LEFT") || cursor.current().isKeyword("RIGHT")
                || cursor.current().isKeyword("FULL")) {
            String side = cursor.current().text().toUpperCase(java.util.Locale.ROOT);
            cursor.next();
            if (cursor.current().isKeyword("OUTER")) {
                cursor.next();
            }
            cursor.expectKeyword("JOIN");
            return switch (side) {
                case "LEFT" -> JoinKind.LEFT;
                case "RIGHT" -> JoinKind.RIGHT;
                default -> JoinKind.FULL;
            };
        } else {
            return null;
        }
        cursor.expectKeyword("JOIN");
        return JoinKind.INNER;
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

    private Relation parsePrimaryRelation() {
        if (cursor.current().type() == TokenType.LEFT_PAREN) {
            cursor.next();
            Query query = parseQuery();
            cursor.expect(TokenType.RIGHT_PAREN, "expected ) after derived table");
            String alias = parseAlias();
            return DerivedTable.of(query, alias);
        }
        Token name = cursor.expectIdentifier();
        String alias = parseAlias();
        return Table.of(name.text(), alias);
    }

    private void parseOrderLimitOffset(Query query, boolean allowLimit) {
        if (cursor.current().isKeyword("ORDER")) {
            cursor.next();
            cursor.expectKeyword("BY");
            do {
                Expression expression = expressions.parseExpression(0);
                String direction = null;
                if (cursor.current().isKeyword("ASC") || cursor.current().isKeyword("DESC")) {
                    direction = cursor.current().text().toUpperCase(java.util.Locale.ROOT);
                    cursor.next();
                }
                String nullOrder = null;
                if (cursor.current().isKeyword("NULLS")) {
                    cursor.next();
                    if (cursor.current().isKeyword("FIRST") || cursor.current().isKeyword("LAST")) {
                        nullOrder = cursor.current().text().toUpperCase(java.util.Locale.ROOT);
                        cursor.next();
                    }
                }
                query.addOrderBy(OrderItem.of(expression, direction, nullOrder));
            } while (cursor.consume(TokenType.COMMA));
        }
        if (cursor.current().isKeyword("LIMIT")) {
            if (!allowLimit) {
                throw unsupported("LIMIT is not supported in MySQL IN subqueries", cursor.current());
            }
            cursor.next();
            query.limit(expressions.parseExpression(0));
            if (cursor.dialect() == Dialect.MYSQL_8_4 && cursor.consume(TokenType.COMMA)) {
                query.offset(query.limit().orElseThrow());
                query.limit(expressions.parseExpression(0));
            }
        }
        if (cursor.current().isKeyword("OFFSET")) {
            cursor.next();
            query.offset(expressions.parseExpression(0));
        }
    }

    String parseAlias() {
        if (cursor.consumeKeyword("AS")) {
            return cursor.expectIdentifier().text();
        }
        if (cursor.current().type() == TokenType.IDENTIFIER
                && !isQueryBoundaryKeyword(cursor.current())
                && !cursor.current().isKeyword("FROM")) {
            String alias = cursor.current().text();
            cursor.next();
            return alias;
        }
        return null;
    }

    private boolean isQueryBoundaryKeyword(Token token) {
        return token.isKeyword("WHERE") || token.isKeyword("GROUP") || token.isKeyword("HAVING")
                || token.isKeyword("WINDOW") || token.isKeyword("ORDER") || token.isKeyword("LIMIT")
                || token.isKeyword("OFFSET") || token.isKeyword("UNION") || token.isKeyword("INTERSECT")
                || token.isKeyword("EXCEPT") || token.isKeyword("ON") || token.isKeyword("USING")
                || token.isKeyword("JOIN") || token.isKeyword("INNER") || token.isKeyword("LEFT")
                || token.isKeyword("RIGHT") || token.isKeyword("FULL") || token.isKeyword("CROSS")
                || token.isKeyword("RETURNING") || token.isKeyword("SET") || token.isKeyword("VALUES");
    }

    private ParseException unsupported(String clause, Token token) {
        return new ParseException(token.offset(), clause, ParseErrorKind.UNSUPPORTED_CONSTRUCT);
    }
}
