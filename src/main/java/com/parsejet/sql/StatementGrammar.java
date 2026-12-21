package com.parsejet.sql;

import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.Statement;
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.UpdateStatement;
import com.parsejet.sql.SqlLexer.ParseException;
import com.parsejet.sql.SqlLexer.Token;
import com.parsejet.sql.SqlLexer.TokenType;

import java.util.ArrayList;
import java.util.List;

final class StatementGrammar {
    private final ParserCursor cursor;
    private final QueryGrammar queries;
    private final ExpressionGrammar expressions;

    StatementGrammar(ParserCursor cursor, QueryGrammar queries, ExpressionGrammar expressions) {
        this.cursor = cursor;
        this.queries = queries;
        this.expressions = expressions;
    }

    Statement parseStatement() {
        if (cursor.current().isKeyword("INSERT")) {
            return parseInsert();
        }
        if (cursor.current().isKeyword("UPDATE")) {
            return parseUpdate();
        }
        if (cursor.current().isKeyword("DELETE")) {
            return parseDelete();
        }
        return SelectStatement.of(queries.parseQuery());
    }

    private InsertStatement parseInsert() {
        cursor.expectKeyword("INSERT");
        cursor.expectKeyword("INTO");
        Table table = parseTableTarget("INSERT INTO");
        InsertStatement statement = InsertStatement.of(table);
        if (cursor.consume(TokenType.LEFT_PAREN)) {
            do {
                Token column = cursor.expectIdentifier();
                statement.addColumn(column.text());
            } while (cursor.consume(TokenType.COMMA));
            cursor.expect(TokenType.RIGHT_PAREN, "expected ) after INSERT columns");
        }

        if (cursor.current().isKeyword("SELECT") || cursor.current().isKeyword("WITH")) {
            statement.query(queries.parseQuery());
        } else {
            cursor.expectKeyword("VALUES");
            do {
                cursor.expect(TokenType.LEFT_PAREN, "expected ( after VALUES");
                List<Expression> row = new ArrayList<>();
                do {
                    row.add(expressions.parseExpression(0));
                } while (cursor.consume(TokenType.COMMA));
                cursor.expect(TokenType.RIGHT_PAREN, "expected ) after VALUES row");
                statement.addValueRow(row);
            } while (cursor.consume(TokenType.COMMA));
        }
        if (cursor.current().isKeyword("ON")) {
            Token afterOn = cursor.peek();
            boolean namedInsertConflict = (cursor.dialect() != Dialect.POSTGRESQL_18
                    && afterOn.isKeyword("CONFLICT"))
                    || (cursor.dialect() != Dialect.MYSQL_8_4
                    && afterOn.isKeyword("DUPLICATE"));
            if (namedInsertConflict) {
                throw unsupported("INSERT clause", cursor.current());
            }
            throw new ParseException(cursor.current().offset(), "INSERT clause");
        }
        rejectUnsupportedDmlClause(DmlClause.RETURNING);
        parseReturning(statement::addReturning);
        return statement;
    }

    private UpdateStatement parseUpdate() {
        cursor.expectKeyword("UPDATE");
        Table target = parseTableTarget("UPDATE");
        UpdateStatement statement = UpdateStatement.of(target);
        cursor.expectKeyword("SET");
        do {
            Token column = cursor.expectIdentifier();
            cursor.expect(TokenType.EQUAL, "expected = after SET column");
            statement.addAssignment(
                    new UpdateStatement.Assignment(column.text(), expressions.parseExpression(0)));
        } while (cursor.consume(TokenType.COMMA));
        if (cursor.current().isKeyword("WHERE")) {
            cursor.next();
            statement.where(expressions.parseExpression(0));
        }
        rejectUnsupportedDmlClause(DmlClause.LIMIT);
        rejectUnsupportedDmlClause(DmlClause.RETURNING);
        if (cursor.consumeKeyword("LIMIT")) {
            statement.limit(expressions.parseExpression(0));
        }
        parseReturning(statement::addReturning);
        return statement;
    }

    private DeleteStatement parseDelete() {
        cursor.expectKeyword("DELETE");
        cursor.expectKeyword("FROM");
        Table target = parseTableTarget("DELETE FROM");
        DeleteStatement statement = DeleteStatement.of(target);
        if (cursor.current().isKeyword("WHERE")) {
            cursor.next();
            statement.where(expressions.parseExpression(0));
        }
        rejectUnsupportedDmlClause(DmlClause.LIMIT);
        if (cursor.consumeKeyword("LIMIT")) {
            statement.limit(expressions.parseExpression(0));
        }
        rejectUnsupportedDmlClause(DmlClause.RETURNING);
        parseReturning(statement::addReturning);
        return statement;
    }

    private Table parseTableTarget(String clause) {
        if (cursor.current().type() != TokenType.IDENTIFIER
                && cursor.current().type() != TokenType.DOUBLE_QUOTED_IDENTIFIER
                && cursor.current().type() != TokenType.BACKTICK_QUOTED_IDENTIFIER) {
            throw new ParseException(cursor.current().offset(), "expected " + clause + " table");
        }
        Token name = cursor.next();
        String alias = queries.parseAlias();
        return Table.of(name.text(), alias);
    }

    private void rejectUnsupportedDmlClause(DmlClause clause) {
        if (!clause.supports(cursor.dialect()) && cursor.current().isKeyword(clause.name())) {
            throw unsupported(clause.rejectionReason(), cursor.current());
        }
    }

    private void parseReturning(java.util.function.Consumer<Expression> sink) {
        if (DmlClause.RETURNING.supports(cursor.dialect()) && cursor.current().isKeyword("RETURNING")) {
            cursor.next();
            do {
                sink.accept(expressions.parseExpression(0));
            } while (cursor.consume(TokenType.COMMA));
        }
    }

    private ParseException unsupported(String clause, Token token) {
        return new ParseException(token.offset(), clause, ParseErrorKind.UNSUPPORTED_CONSTRUCT);
    }
}
