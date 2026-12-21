package com.parsejet.sql;

import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.DerivedTable;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.Expression.PredicateShape;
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
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.UpdateStatement;
import com.parsejet.sql.ast.WindowSpecification;
import java.util.ArrayList;
import java.util.List;

public final class SqlParser {
    private static final ParseOptions DEFAULT_OPTIONS = ParseOptions.builder().build();

    private final Dialect dialect;

    private SqlParser(Dialect dialect) {
        this.dialect = dialect;
    }

    public static SqlParser postgreSql18() {
        return new SqlParser(Dialect.POSTGRESQL_18);
    }

    public static SqlParser mySql84() {
        return new SqlParser(Dialect.MYSQL_8_4);
    }

    public ParseResult parseSingle(String sql) {
        return parseSingle(sql, DEFAULT_OPTIONS);
    }

    public ParseResult parseSingle(String sql, ParseOptions options) {
        requireRequired(sql, "sql");
        requireRequired(options, "options");
        if (sql.length() > options.maxInputLength()) {
            return error(sql, ParseErrorKind.RESOURCE_LIMIT, 0,
                    "input exceeds maximum supported length");
        }
        ParseError unsupportedStatement = unsupportedStatementError(sql, scanStatementBounds(sql, 0), 0);
        if (unsupportedStatement != null) {
            return unsupportedStatement;
        }
        Parser parser = new Parser(new Lexer(sql, dialect), dialect, options.maxNestingDepth());
        try {
            Statement statement = parser.parseStatement();
            if (parser.current().type() != TokenType.END
                    && parser.current().type() != TokenType.SEMICOLON) {
                return error(sql, ParseErrorKind.SYNTAX, parser.current().offset(), "unexpected token");
            }
            Token terminator = parser.next();
            if (terminator.type() != TokenType.END) {
                if (terminator.type() == TokenType.SEMICOLON) {
                    Token extra = parser.peek();
                    if (extra.type() != TokenType.END) {
                        return error(sql, ParseErrorKind.SYNTAX, extra.offset(),
                                "single statement parser rejects additional statements");
                    }
                } else {
                    return error(sql, ParseErrorKind.SYNTAX, terminator.offset(), "unexpected token");
                }
            }
            return new Ast(dialect, statement);
        } catch (ParseException exception) {
            return error(sql, exception.kind, exception.offset, exception.reason);
        }
    }

    public MultiStatementResult parseAll(String sql) {
        return parseAll(sql, DEFAULT_OPTIONS);
    }

    public MultiStatementResult parseAll(String sql, ParseOptions options) {
        requireRequired(sql, "sql");
        requireRequired(options, "options");
        if (sql.length() > options.maxInputLength()) {
            return error(sql, ParseErrorKind.RESOURCE_LIMIT, 0,
                    "input exceeds maximum supported length", 0);
        }

        List<ParsedStatement> statements = new ArrayList<>();
        int offset = 0;
        int statementIndex = 0;
        while (offset <= sql.length()) {
            StatementBounds bounds;
            try {
                bounds = scanStatementBounds(sql, offset);
            } catch (ParseException exception) {
                return error(sql, exception.kind, offset + exception.offset,
                        exception.reason, statementIndex);
            }
            if (bounds.startOffset() < 0) {
                if (bounds.terminatorOffset() < 0) {
                    if (statementIndex == 0) {
                        return error(sql, ParseErrorKind.SYNTAX,
                                emptyStatementOffset(sql, offset), "empty statement", statementIndex);
                    }
                    break;
                }
                return error(sql, ParseErrorKind.SYNTAX,
                        emptyStatementOffset(sql, offset), "empty statement", statementIndex);
            }
            if (statementIndex >= options.maxStatements()) {
                return error(sql, ParseErrorKind.RESOURCE_LIMIT, bounds.startOffset(),
                        "statement count exceeds maximum supported", statementIndex);
            }
            ParseError unsupportedStatement = unsupportedStatementError(sql, bounds, statementIndex);
            if (unsupportedStatement != null) {
                return unsupportedStatement;
            }

            try {
                Ast ast = parseStatementAt(sql.substring(bounds.startOffset(), bounds.endOffset()),
                        options.maxNestingDepth());
                statements.add(new ParsedStatement(
                        statementIndex,
                        ast,
                        bounds.startOffset(),
                        bounds.endOffset()));
            } catch (ParseException exception) {
                return error(sql, exception.kind, bounds.startOffset() + exception.offset,
                        exception.reason, statementIndex);
            }

            statementIndex++;
            if (bounds.terminatorOffset() < 0) {
                break;
            }
            offset = bounds.terminatorOffset() + 1;
        }
        return new MultiStatementAst(statements);
    }

    private ParseError error(String sql, ParseErrorKind kind, int offset, String reason) {
        return new ParseError(sql, kind, offset, reason, null, 0, null);
    }

    private ParseError error(
            String sql, ParseErrorKind kind, int offset, String reason, int statementIndex) {
        return new ParseError(sql, kind, offset, reason, null, statementIndex, null);
    }

    private Ast parseStatementAt(String statementSql, int maxNestingDepth) {
        Parser parser = new Parser(new Lexer(statementSql, dialect), dialect, maxNestingDepth);
        Statement statement = parser.parseStatement();
        if (parser.current().type() != TokenType.END) {
            throw new ParseException(parser.current().offset(), "unexpected token");
        }
        return new Ast(dialect, statement);
    }

    private ParseError unsupportedStatementError(String sql, StatementBounds bounds, int statementIndex) {
        UnsupportedStatement statement = classifyUnsupportedStatement(sql, bounds);
        if (statement == null) {
            return null;
        }
        return new ParseError(
                sql,
                ParseErrorKind.UNSUPPORTED_STATEMENT,
                statement.offset(),
                statement.family() + " statements are not supported by the strict core",
                bounds.endOffset(),
                statementIndex,
                statement.family());
    }

    private UnsupportedStatement classifyUnsupportedStatement(String sql, StatementBounds bounds) {
        if (bounds.startOffset() < 0) {
            return null;
        }
        Lexer lexer = new Lexer(sql.substring(bounds.startOffset()), dialect, true);
        Token first = lexer.next();
        if (first.type() != TokenType.IDENTIFIER) {
            return null;
        }
        UnsupportedStatementFamily family = unsupportedFamily(first.text());
        if (family != null) {
            return new UnsupportedStatement(family, bounds.startOffset() + first.offset());
        }
        if (isAsciiKeyword(first.text(), "WITH")) {
            return classifyUnsupportedWithStatement(sql, bounds.startOffset());
        }
        return null;
    }

    private UnsupportedStatement classifyUnsupportedWithStatement(String sql, int statementStart) {
        Lexer lexer = new Lexer(sql.substring(statementStart), dialect, true);
        Token token = lexer.next();
        token = lexer.next();
        if (isAsciiKeyword(token.text(), "RECURSIVE")) {
            token = lexer.next();
        }
        do {
            if (token.type() != TokenType.IDENTIFIER) {
                return null;
            }
            token = lexer.next();
            if (token.type() == TokenType.LEFT_PAREN) {
                token = skipParentheses(lexer);
            }
            if (!isAsciiKeyword(token.text(), "AS")) {
                return null;
            }
            token = lexer.next();
            if (token.type() != TokenType.LEFT_PAREN) {
                return null;
            }
            token = skipParentheses(lexer);
        } while (token.type() == TokenType.COMMA);

        if (token.type() == TokenType.IDENTIFIER
                && (isAsciiKeyword(token.text(), "INSERT")
                || isAsciiKeyword(token.text(), "UPDATE")
                || isAsciiKeyword(token.text(), "DELETE"))) {
            return new UnsupportedStatement(
                    UnsupportedStatementFamily.OTHER_UNSUPPORTED,
                    statementStart + token.offset());
        }
        return null;
    }

    private Token skipParentheses(Lexer lexer) {
        int depth = 1;
        while (true) {
            Token token = lexer.next();
            if (token.type() == TokenType.END) {
                return token;
            }
            if (token.type() == TokenType.LEFT_PAREN) {
                depth++;
                continue;
            }
            if (token.type() == TokenType.RIGHT_PAREN && --depth == 0) {
                return lexer.next();
            }
        }
    }

    private UnsupportedStatementFamily unsupportedFamily(String text) {
        if (isAnyAsciiKeyword(text, "CREATE", "ALTER", "DROP", "TRUNCATE", "RENAME", "COMMENT")) {
            return UnsupportedStatementFamily.DDL;
        }
        if (isAnyAsciiKeyword(text,
                "BEGIN", "START", "COMMIT", "ROLLBACK", "SAVEPOINT", "RELEASE")) {
            return UnsupportedStatementFamily.TRANSACTION_CONTROL;
        }
        if (isAnyAsciiKeyword(text, "SET", "RESET", "USE", "SHOW")) {
            return UnsupportedStatementFamily.SESSION_CONTROL;
        }
        if (isAnyAsciiKeyword(text, "GRANT", "REVOKE")) {
            return UnsupportedStatementFamily.PRIVILEGE_CONTROL;
        }
        if (isAnyAsciiKeyword(text,
                "EXPLAIN", "ANALYZE", "VACUUM", "CHECKPOINT", "CALL", "COPY", "LOCK",
                "KILL", "LISTEN", "NOTIFY", "DESCRIBE", "DESC")) {
            return UnsupportedStatementFamily.UTILITY;
        }
        return null;
    }

    private StatementBounds scanStatementBounds(String sql, int scanStart) {
        Lexer lexer = new Lexer(sql.substring(scanStart), dialect, true);
        int startOffset = -1;
        int endOffset = -1;
        int terminatorOffset = -1;
        while (true) {
            Token token = lexer.next();
            if (token.type() == TokenType.END) {
                break;
            }
            if (token.type() == TokenType.SEMICOLON) {
                terminatorOffset = scanStart + token.offset();
                break;
            }
            if (startOffset < 0) {
                startOffset = scanStart + token.offset();
            }
            endOffset = scanStart + token.offset() + token.text().length();
        }
        return new StatementBounds(startOffset, endOffset, terminatorOffset);
    }

    private int emptyStatementOffset(String sql, int scanStart) {
        for (int offset = scanStart; offset < sql.length(); offset++) {
            if (!Character.isWhitespace(sql.charAt(offset))) {
                return offset;
            }
        }
        return scanStart;
    }

    private record StatementBounds(int startOffset, int endOffset, int terminatorOffset) {
    }

    private record UnsupportedStatement(UnsupportedStatementFamily family, int offset) {
    }

    private static <T> T requireRequired(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        return value;
    }

    private static boolean isAnyAsciiKeyword(String text, String... keywords) {
        for (String keyword : keywords) {
            if (isAsciiKeyword(text, keyword)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAsciiKeyword(String text, String keyword) {
        if (text.length() != keyword.length()) {
            return false;
        }
        for (int index = 0; index < text.length(); index++) {
            char actual = text.charAt(index);
            char expected = keyword.charAt(index);
            if (actual != expected
                    && (actual | 0x20) != (expected | 0x20)) {
                return false;
            }
        }
        return true;
    }

    private static final class ParseException extends RuntimeException {
        private final ParseErrorKind kind;
        private final int offset;
        private final String reason;

        private ParseException(int offset, String reason) {
            this(offset, reason, ParseErrorKind.SYNTAX);
        }

        private ParseException(int offset, String reason, ParseErrorKind kind) {
            super(reason);
            this.kind = kind;
            this.offset = offset;
            this.reason = reason;
        }
    }

    private static final class Parser {
        private final Lexer lexer;
        private final Dialect dialect;
        private final int maxNestingDepth;
        private Token current;
        private int depth;

        private Parser(Lexer lexer, Dialect dialect, int maxNestingDepth) {
            this.lexer = lexer;
            this.dialect = dialect;
            this.maxNestingDepth = maxNestingDepth;
            this.current = lexer.next();
        }

        private Query parseQuery() {
            return parseQuery(true);
        }

        private Query parseQuery(boolean allowLimit) {
            enter();
            try {
                Query query = current.isKeyword("WITH") ? parseQueryWithCtes() : Query.of(parseSetOperations());
                parseOrderLimitOffset(query, allowLimit);
                return query;
            } finally {
                depth--;
            }
        }

        private Statement parseStatement() {
            if (current.isKeyword("INSERT")) {
                return parseInsert();
            }
            if (current.isKeyword("UPDATE")) {
                return parseUpdate();
            }
            if (current.isKeyword("DELETE")) {
                return parseDelete();
            }
            return SelectStatement.of(parseQuery());
        }

        private InsertStatement parseInsert() {
            expectKeyword("INSERT");
            expectKeyword("INTO");
            Table table = parseTableTarget("INSERT INTO");
            InsertStatement statement = InsertStatement.of(table);
            if (consume(TokenType.LEFT_PAREN)) {
                do {
                    Token column = expectIdentifier();
                    statement.columns().add(column.text());
                } while (consume(TokenType.COMMA));
                expect(TokenType.RIGHT_PAREN, "expected ) after INSERT columns");
            }

            if (current.isKeyword("SELECT") || current.isKeyword("WITH")) {
                statement.query(parseQuery());
            } else {
                expectKeyword("VALUES");
                do {
                    expect(TokenType.LEFT_PAREN, "expected ( after VALUES");
                    List<Expression> row = new ArrayList<>();
                    statement.values().add(row);
                    do {
                        row.add(parseExpression(0));
                    } while (consume(TokenType.COMMA));
                    expect(TokenType.RIGHT_PAREN, "expected ) after VALUES row");
                } while (consume(TokenType.COMMA));
            }
            if (current.isKeyword("ON")) {
                Token afterOn = lexer.peek();
                boolean namedInsertConflict = (dialect != Dialect.POSTGRESQL_18
                        && afterOn.isKeyword("CONFLICT"))
                        || (dialect != Dialect.MYSQL_8_4
                        && afterOn.isKeyword("DUPLICATE"));
                if (namedInsertConflict) {
                    throw unsupported("INSERT clause", current);
                }
                throw new ParseException(current.offset(), "INSERT clause");
            }
            rejectUnsupportedDmlClause(DmlClause.RETURNING);
            parseReturning(statement.returning());
            return statement;
        }

        private UpdateStatement parseUpdate() {
            expectKeyword("UPDATE");
            Table target = parseTableTarget("UPDATE");
            UpdateStatement statement = UpdateStatement.of(target);
            expectKeyword("SET");
            do {
                Token column = expectIdentifier();
                expect(TokenType.EQUAL, "expected = after SET column");
                statement.assignments().add(new UpdateStatement.Assignment(column.text(), parseExpression(0)));
            } while (consume(TokenType.COMMA));
            if (current.isKeyword("WHERE")) {
                next();
                statement.where(parseExpression(0));
            }
            rejectUnsupportedDmlClause(DmlClause.LIMIT);
            rejectUnsupportedDmlClause(DmlClause.RETURNING);
            if (consumeKeyword("LIMIT")) {
                statement.limit(parseExpression(0));
            }
            parseReturning(statement.returning());
            return statement;
        }

        private DeleteStatement parseDelete() {
            expectKeyword("DELETE");
            expectKeyword("FROM");
            Table target = parseTableTarget("DELETE FROM");
            DeleteStatement statement = DeleteStatement.of(target);
            if (current.isKeyword("WHERE")) {
                next();
                statement.where(parseExpression(0));
            }
            rejectUnsupportedDmlClause(DmlClause.LIMIT);
            if (consumeKeyword("LIMIT")) {
                statement.limit(parseExpression(0));
            }
            rejectUnsupportedDmlClause(DmlClause.RETURNING);
            parseReturning(statement.returning());
            return statement;
        }

        private Table parseTableTarget(String clause) {
            if (current.type() != TokenType.IDENTIFIER
                    && current.type() != TokenType.DOUBLE_QUOTED_IDENTIFIER
                    && current.type() != TokenType.BACKTICK_QUOTED_IDENTIFIER) {
                throw new ParseException(current.offset(), "expected " + clause + " table");
            }
            Token name = next();
            String alias = parseAlias();
            return Table.of(name.text(), alias);
        }

        private void rejectUnsupportedDmlClause(DmlClause clause) {
            if (!clause.supports(dialect) && current.isKeyword(clause.name())) {
                throw unsupported(clause.rejectionReason(), current);
            }
        }

        private void parseReturning(List<Expression> returning) {
            if (DmlClause.RETURNING.supports(dialect) && current.isKeyword("RETURNING")) {
                next();
                do {
                    returning.add(parseExpression(0));
                } while (consume(TokenType.COMMA));
            }
        }

        private ParseException unsupported(String clause, Token token) {
        return new ParseException(token.offset(), clause, ParseErrorKind.UNSUPPORTED_CONSTRUCT);
        }

        private Query parseQueryWithCtes() {
            expectKeyword("WITH");
            List<Cte> ctes = new ArrayList<>();
            do {
                Token name = expectIdentifier();
                expectKeyword("AS");
                expect(TokenType.LEFT_PAREN, "expected ( after CTE name");
                Query cteQuery = parseQuery();
                expect(TokenType.RIGHT_PAREN, "expected ) after CTE query");
                ctes.add(Cte.of(name.text(), cteQuery));
            } while (consume(TokenType.COMMA));

            QueryBody body = parseSetOperations();
            Query query = Query.of(body);
            query.ctes().addAll(ctes);
            return query;
        }

        private QueryBody parseSetOperations() {
            QueryBody left = parseSelect();
            while (current.isKeyword("UNION") || current.isKeyword("INTERSECT") || current.isKeyword("EXCEPT")) {
                String operator = current.text().toUpperCase(java.util.Locale.ROOT);
                next();
                String quantifier = null;
                if (current.isKeyword("ALL")) {
                    quantifier = "ALL";
                    next();
                } else if (current.isKeyword("DISTINCT")) {
                    quantifier = "DISTINCT";
                    next();
                }
                QueryBody right = parseSelect();
                left = SetOperation.of(operator, quantifier, left, right);
            }
            return left;
        }

        private SelectBody parseSelect() {
            expectKeyword("SELECT");
            boolean distinct = false;
            if (current.isKeyword("DISTINCT")) {
                distinct = true;
                next();
            }
            SelectBody body = SelectBody.of(distinct);
            do {
                body.items().add(parseSelectItem());
            } while (consume(TokenType.COMMA));

            if (current.isKeyword("FROM")) {
                next();
                if (!current.isKeyword("SELECT") && current.type() == TokenType.IDENTIFIER
                        && (current.isKeyword("WHERE") || current.isKeyword("GROUP")
                        || current.isKeyword("HAVING") || current.isKeyword("WINDOW"))) {
                    throw new ParseException(current.offset(), "expected identifier");
                }
                body.from(parseRelation());
            }
            if (current.isKeyword("WHERE")) {
                next();
                body.where(parseExpression(0));
            }
            if (current.isKeyword("GROUP")) {
                next();
                expectKeyword("BY");
                do {
                    body.groupBy().add(parseExpression(0));
                } while (consume(TokenType.COMMA));
            }
            if (current.isKeyword("HAVING")) {
                next();
                body.having(parseExpression(0));
            }
            if (current.isKeyword("WINDOW")) {
                next();
                do {
                    Token name = expectIdentifier();
                    expectKeyword("AS");
                    expect(TokenType.LEFT_PAREN, "expected ( after WINDOW name");
                    WindowSpecification window = parseWindowSpecification(false);
                    expect(TokenType.RIGHT_PAREN, "expected ) after window definition");
                    body.windows().put(name.text(), window);
                } while (consume(TokenType.COMMA));
            }
            return body;
        }

        private SelectItem parseSelectItem() {
            if (current.type() == TokenType.STAR) {
                next();
                return SelectItem.star();
            }
            Expression expression = parseExpression(0);
            String alias = parseAlias();
            return alias == null ? SelectItem.of(expression) : SelectItem.of(expression, alias);
        }

        private Relation parseRelation() {
            Relation left = parsePrimaryRelation();
            while (true) {
                if (consume(TokenType.COMMA)) {
                    left = Join.of(",", left, parsePrimaryRelation(), null);
                    continue;
                }
                String joinType = parseJoinType();
                if (joinType == null) {
                    return left;
                }
                Relation right = parsePrimaryRelation();
                Expression condition = null;
                if (current.isKeyword("ON")) {
                    next();
                    condition = parseExpression(0);
                } else if (current.isKeyword("USING")) {
                    next();
                    expect(TokenType.LEFT_PAREN, "expected ( after USING");
                    do {
                        condition = null;
                        Token column = expectIdentifier();
                        if (left instanceof Join join) {
                            join.usingColumns().add(column.text());
                        }
                    } while (consume(TokenType.COMMA));
                    expect(TokenType.RIGHT_PAREN, "expected ) after USING columns");
                    return Join.of(joinType, left, right, null);
                }
                left = Join.of(joinType, left, right, condition);
            }
        }

        private String parseJoinType() {
            if (current.isKeyword("JOIN")) {
                next();
                return "JOIN";
            }
            if (current.isKeyword("CROSS")) {
                next();
                expectKeyword("JOIN");
                return "CROSS JOIN";
            }
            boolean outer = false;
            int save = lexer.offset();
            if (current.isKeyword("INNER")) {
                next();
            } else if (current.isKeyword("LEFT") || current.isKeyword("RIGHT") || current.isKeyword("FULL")) {
                String side = current.text().toUpperCase(java.util.Locale.ROOT);
                next();
                if (current.isKeyword("OUTER")) {
                    outer = true;
                    next();
                }
                expectKeyword("JOIN");
                return side + (outer ? " OUTER" : "") + " JOIN";
            } else {
                return null;
            }
            expectKeyword("JOIN");
            return outer ? "INNER OUTER JOIN" : "INNER JOIN";
        }

        private Relation parsePrimaryRelation() {
            if (current.type() == TokenType.LEFT_PAREN) {
                next();
                Query query = parseQuery();
                expect(TokenType.RIGHT_PAREN, "expected ) after derived table");
                String alias = parseAlias();
                return DerivedTable.of(query, alias);
            }
            Token name = expectIdentifier();
            String alias = parseAlias();
            return Table.of(name.text(), alias);
        }

        private void parseOrderLimitOffset(Query query, boolean allowLimit) {
            if (current.isKeyword("ORDER")) {
                next();
                expectKeyword("BY");
                do {
                    Expression expression = parseExpression(0);
                    String direction = null;
                    if (current.isKeyword("ASC") || current.isKeyword("DESC")) {
                        direction = current.text().toUpperCase(java.util.Locale.ROOT);
                        next();
                    }
                    String nullOrder = null;
                    if (current.isKeyword("NULLS")) {
                        next();
                        if (current.isKeyword("FIRST") || current.isKeyword("LAST")) {
                            nullOrder = current.text().toUpperCase(java.util.Locale.ROOT);
                            next();
                        }
                    }
                    query.orderBy().add(OrderItem.of(expression, direction, nullOrder));
                } while (consume(TokenType.COMMA));
            }
            if (current.isKeyword("LIMIT")) {
                if (!allowLimit) {
                    throw unsupported("LIMIT is not supported in MySQL IN subqueries", current);
                }
                next();
                query.limit(parseExpression(0));
                if (dialect == Dialect.MYSQL_8_4 && consume(TokenType.COMMA)) {
                    query.offset(query.limit().orElseThrow());
                    query.limit(parseExpression(0));
                }
            }
            if (current.isKeyword("OFFSET")) {
                next();
                query.offset(parseExpression(0));
            }
        }

        private String parseAlias() {
            if (consumeKeyword("AS")) {
                return expectIdentifier().text();
            }
            if (current.type() == TokenType.IDENTIFIER
                    && !isQueryBoundaryKeyword(current)
                    && !current.isKeyword("FROM")) {
                String alias = current.text();
                next();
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

        private Expression parseExpression(int minBindingPower) {
            enter();
            try {
                Expression left = parseUnary();
                while (true) {
                    Token operatorToken = current;
                    if (operatorToken.isKeyword("IS")) {
                        int leftPower = ExpressionPrecedence.PREDICATE.leftBinding(
                                dialect, PredicateShape.IS_NULL);
                        if (leftPower < minBindingPower) {
                            return left;
                        }
                        next();
                        boolean isNotNull = consumeKeyword("NOT");
                        expectKeyword("NULL");
                        left = Expression.isNull(left, isNotNull);
                        continue;
                    }
                    Binding binding = infixBinding(operatorToken);
                    if (binding == null || binding.leftPower < minBindingPower) {
                        return left;
                    }
                    next();
                    if (binding.predicate != null) {
                        if (binding.negated) {
                            next();
                        }
                        left = finishPredicate(binding.predicate, binding.negated, binding.rightPower, left);
                        continue;
                    }
                    Expression right = parseExpression(binding.rightPower);
                    left = binding.finish.apply(left, right);
                }
            } finally {
                depth--;
            }
        }

        private void enter() {
            depth++;
            if (depth > maxNestingDepth) {
                throw new ParseException(current.offset(), "maximum nesting depth exceeded",
                        ParseErrorKind.RESOURCE_LIMIT);
            }
        }

        private Expression parseUnary() {
            if (current.isKeyword("NOT")) {
                next();
                return Expression.unary("NOT", parseExpression(
                        ExpressionPrecedence.NOT.prefixOperandBinding()));
            }
            if (current.type() == TokenType.MINUS) {
                next();
                return Expression.unary("-", parseExpression(ExpressionPrecedence.SIGN.prefixOperandBinding()));
            }
            if (current.type() == TokenType.PLUS) {
                next();
                return parseExpression(ExpressionPrecedence.SIGN.prefixOperandBinding());
            }
            return parsePrimary();
        }

        private Expression parsePrimary() {
            Token token = current;
            switch (token.type()) {
                case NUMBER -> {
                    next();
                    return Expression.numericLiteral(token.text());
                }
                case SINGLE_QUOTED_TEXT -> {
                    next();
                    if (dialect == Dialect.POSTGRESQL_18) {
                        return Expression.preservedLiteral(token.text());
                    }
                    return Expression.stringLiteral(
                            unescapeString(token.text()), Expression.QuoteStyle.SINGLE);
                }
                case ESCAPED_TEXT, DOLLAR_QUOTED_TEXT -> {
                    next();
                    return Expression.preservedLiteral(token.text());
                }
                case DOUBLE_QUOTED_TEXT -> {
                    if (dialect != Dialect.MYSQL_8_4) {
                        throw new ParseException(token.offset(), "expected expression");
                    }
                    next();
                    return Expression.stringLiteral(
                            unescapeString(token.text()), Expression.QuoteStyle.DOUBLE);
                }
                case DOUBLE_QUOTED_IDENTIFIER -> {
                    next();
                    return parseIdentifierTail(Expression.quotedIdentifier(
                            token.text().substring(1, token.text().length() - 1), '"'));
                }
                case BACKTICK_QUOTED_IDENTIFIER -> {
                    next();
                    return parseIdentifierTail(Expression.quotedIdentifier(
                            token.text().substring(1, token.text().length() - 1), '`'));
                }
                case LEFT_PAREN -> {
                    next();
                    if (current.isKeyword("SELECT") || current.isKeyword("WITH")) {
                        Query query = parseQuery();
                        expect(TokenType.RIGHT_PAREN, "expected ) after subquery");
                        return Expression.subquery(query);
                    }
                    Expression expression = parseExpression(0);
                    expect(TokenType.RIGHT_PAREN, "expected ) after expression");
                    return expression;
                }
                default -> {
                }
            }
            if (token.isKeyword("NULL")) {
                next();
                return Expression.nullLiteral();
            }
            if (token.isKeyword("TRUE") || token.isKeyword("FALSE")) {
                next();
                return Expression.booleanLiteral(token.isKeyword("TRUE"));
            }
            if (token.isKeyword("CASE")) {
                return parseCase();
            }
            if (token.isKeyword("CAST")) {
                next();
                expect(TokenType.LEFT_PAREN, "expected ( after CAST");
                Expression operand = parseExpression(0);
                expectKeyword("AS");
                Token typeName = expectIdentifier();
                expect(TokenType.RIGHT_PAREN, "expected ) after CAST");
                return Expression.cast(operand, typeName.text());
            }
            if (token.type() == TokenType.IDENTIFIER) {
                next();
                return parseIdentifierTail(Expression.identifier(null, token.text()));
            }
            throw new ParseException(token.offset(), "expected expression");
        }

        private Expression parseIdentifierTail(Expression expression) {
            while (current.type() == TokenType.DOT) {
                next();
                if (current.type() == TokenType.STAR) {
                    next();
                    return Expression.star(List.of(identifierText(expression)));
                }
                Token name = expectIdentifier();
                expression = Expression.identifier(identifierText(expression), name.text());
            }
            if (current.type() == TokenType.LEFT_PAREN) {
                next();
                List<Expression> arguments = new ArrayList<>();
                if (current.type() != TokenType.RIGHT_PAREN) {
                    do {
                        arguments.add(parseExpression(0));
                    } while (consume(TokenType.COMMA));
                }
                expect(TokenType.RIGHT_PAREN, "expected ) after function arguments");
                WindowSpecification window = null;
                if (current.isKeyword("OVER")) {
                    next();
                    if (current.type() == TokenType.LEFT_PAREN) {
                        next();
                        window = parseWindowSpecification(true);
                        expect(TokenType.RIGHT_PAREN, "expected ) after OVER");
                    } else {
                        Token name = expectIdentifier();
                        window = WindowSpecification.of();
                        window.referencedName(name.text());
                    }
                }
                return Expression.function(identifierText(expression), arguments, window);
            }
            return expression;
        }

        private Expression parseCase() {
            expectKeyword("CASE");
            Expression operand = null;
            if (!current.isKeyword("WHEN")) {
                operand = parseExpression(0);
            }
            List<Expression.WhenClause> clauses = new ArrayList<>();
            while (current.isKeyword("WHEN")) {
                next();
                Expression condition = parseExpression(0);
                expectKeyword("THEN");
                clauses.add(new Expression.WhenClause(condition, parseExpression(0)));
            }
            Expression defaultValue = null;
            if (current.isKeyword("ELSE")) {
                next();
                defaultValue = parseExpression(0);
            }
            expectKeyword("END");
            return Expression.caseExpression(operand, clauses, defaultValue);
        }

        private WindowSpecification parseWindowSpecification(boolean inline) {
            WindowSpecification window = WindowSpecification.of();
            if (!inline && current.type() == TokenType.RIGHT_PAREN) {
                return window;
            }
            if (current.isKeyword("PARTITION")) {
                next();
                expectKeyword("BY");
                do {
                    window.partitionBy().add(parseExpression(0));
                } while (consume(TokenType.COMMA));
            }
            if (current.isKeyword("ORDER")) {
                next();
                expectKeyword("BY");
                do {
                    Expression expression = parseExpression(0);
                    String direction = null;
                    if (current.isKeyword("ASC") || current.isKeyword("DESC")) {
                        direction = current.text().toUpperCase(java.util.Locale.ROOT);
                        next();
                    }
                    window.orderBy().add(OrderItem.of(expression, direction, null));
                } while (consume(TokenType.COMMA));
            }
            return window;
        }

        private record Binding(PredicateShape predicate, boolean negated, int leftPower, int rightPower,
                               java.util.function.BinaryOperator<Expression> finish) {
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
            PredicateShape predicate = predicateShape(negated ? lexer.peek() : token);
            if (predicate != null) {
                return new Binding(predicate, negated,
                        ExpressionPrecedence.PREDICATE.leftBinding(dialect, predicate),
                        ExpressionPrecedence.PREDICATE.rightBinding(dialect, predicate), null);
            }
            if (token.type() == TokenType.CONCAT) {
                return binding(ExpressionPrecedence.PIPES, (left, right) -> Expression.binary(left, "||", right));
            }
            if (token.type() == TokenType.PLUS || token.type() == TokenType.MINUS) {
                String arithmeticOperator = token.text();
                return binding(ExpressionPrecedence.ADDITIVE,
                        (left, right) -> Expression.binary(left, arithmeticOperator, right));
            }
            if (token.type() == TokenType.STAR || token.type() == TokenType.SLASH || token.type() == TokenType.PERCENT) {
                return binding(ExpressionPrecedence.MULTIPLICATIVE,
                        (left, right) -> Expression.binary(left, token.text(), right));
            }
            return null;
        }

        private Binding binding(ExpressionPrecedence precedence, PredicateShape predicateShape,
                                java.util.function.BinaryOperator<Expression> finish) {
            int leftPower = precedence.leftBinding(dialect, predicateShape);
            return new Binding(null, false, leftPower, precedence.rightBinding(dialect, predicateShape), finish);
        }

        private Binding binding(ExpressionPrecedence precedence,
                                java.util.function.BinaryOperator<Expression> finish) {
            int leftPower = precedence.leftBinding(dialect);
            return new Binding(null, false, leftPower, precedence.rightBinding(dialect), finish);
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
                    expect(TokenType.LEFT_PAREN, "expected ( after IN");
                    if (current.isKeyword("SELECT") || current.isKeyword("WITH")) {
                        Query subquery = parseQuery(dialect != Dialect.MYSQL_8_4);
                        expect(TokenType.RIGHT_PAREN, "expected ) after IN subquery");
                        yield Expression.inSubquery(left, subquery, negated);
                    }
                    List<Expression> values = new ArrayList<>();
                    values.add(parseExpression(0));
                    while (consume(TokenType.COMMA)) {
                        values.add(parseExpression(0));
                    }
                    expect(TokenType.RIGHT_PAREN, "expected ) after IN values");
                    yield Expression.in(left, values, negated);
                }
                case BETWEEN -> {
                    Expression low = parseExpression(rightPower);
                    expectKeyword("AND");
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

        private String unescapeString(String token) {
            String value = token.substring(1, token.length() - 1);
            return value.replace("\\'", "'").replace("\\\"", "\"").replace("\\\\", "\\");
        }

        private Token next() {
            Token token = current;
            current = lexer.next();
            return token;
        }

        private Token peek() {
            return current;
        }

        private boolean consume(TokenType type) {
            if (current.type() == type) {
                next();
                return true;
            }
            return false;
        }

        private boolean consumeKeyword(String keyword) {
            if (current.isKeyword(keyword)) {
                next();
                return true;
            }
            return false;
        }

        private void expect(TokenType type, String reason) {
            if (current.type() != type) {
                throw new ParseException(current.offset(), reason);
            }
            next();
        }

        private void expectKeyword(String keyword) {
            if (!current.isKeyword(keyword)) {
                throw new ParseException(current.offset(), "expected " + keyword);
            }
            next();
        }

        private Token expectIdentifier() {
            if (current.type() != TokenType.IDENTIFIER
                    && current.type() != TokenType.DOUBLE_QUOTED_IDENTIFIER
                    && current.type() != TokenType.BACKTICK_QUOTED_IDENTIFIER) {
                throw new ParseException(current.offset(), "expected identifier");
            }
            return next();
        }

        private Token current() {
            return current;
        }

        private String identifierText(Expression expression) {
            if (!(expression instanceof Expression.Identifier identifier)) {
                throw new ParseException(current.offset(), "expected identifier");
            }
            String name = identifier.quote()
                    .map(quote -> quote + identifier.name() + quote)
                    .orElse(identifier.name());
            return identifier.qualifier()
                    .map(qualifier -> qualifier + "." + name)
                    .orElse(name);
        }

    }

    private enum TokenType {
        END,
        SEMICOLON,
        COMMA,
        DOT,
        STAR,
        LEFT_PAREN,
        RIGHT_PAREN,
        PLUS,
        MINUS,
        SLASH,
        PERCENT,
        CONCAT,
        EQUAL,
        NOT_EQUAL,
        LESS,
        LESS_EQUAL,
        GREATER,
        GREATER_EQUAL,
        NUMBER,
        IDENTIFIER,
        DOUBLE_QUOTED_IDENTIFIER,
        BACKTICK_QUOTED_IDENTIFIER,
        SINGLE_QUOTED_TEXT,
        DOUBLE_QUOTED_TEXT,
        ESCAPED_TEXT,
        DOLLAR_QUOTED_TEXT,
        OPAQUE_LEXICAL_FORM
    }

    private record Token(TokenType type, String text, int offset) {
        private boolean isKeyword(String keyword) {
            return type == TokenType.IDENTIFIER && text.equalsIgnoreCase(keyword);
        }
    }

    private static final class Lexer {
        private final String sql;
        private final Dialect dialect;
        private final boolean boundary;
        private int offset;

        private Lexer(String sql, Dialect dialect) {
            this(sql, dialect, false);
        }

        private Lexer(String sql, Dialect dialect, boolean boundary) {
            this.sql = sql;
            this.dialect = dialect;
            this.boundary = boundary;
        }

        private int offset() {
            return offset;
        }

        private Token peek() {
            int savedOffset = offset;
            try {
                return next();
            } finally {
                offset = savedOffset;
            }
        }

        private Token next() {
            skipIgnorable();
            if (offset >= sql.length()) {
                return new Token(TokenType.END, "", offset);
            }
            char first = sql.charAt(offset);
            int start = offset;
            if (boundary && dialect == Dialect.MYSQL_8_4 && isExecutableCommentStart(start)) {
                return executableMySqlComment(start);
            }
            if (dialect == Dialect.POSTGRESQL_18 && (first == 'E' || first == 'e')
                    && offset + 1 < sql.length() && sql.charAt(offset + 1) == '\'') {
                return postgresEscapeString(start);
            }
            if (boundary && dialect == Dialect.POSTGRESQL_18 && isUnicodeStringStart(start)) {
                return unicodeString(start);
            }
            if (first == '$') {
                if (dialect != Dialect.POSTGRESQL_18) {
                    if (boundary) {
                        return postgresDollarQuotedString(start);
                    }
                    throw new ParseException(start, "dollar-quoted strings are only supported by PostgreSQL");
                }
                return postgresDollarQuotedString(start);
            }
            switch (first) {
                case ',' -> {
                    offset++;
                    return new Token(TokenType.COMMA, ",", start);
                }
                case '.' -> {
                    offset++;
                    return new Token(TokenType.DOT, ".", start);
                }
                case '*' -> {
                    offset++;
                    return new Token(TokenType.STAR, "*", start);
                }
                case '(' -> {
                    offset++;
                    return new Token(TokenType.LEFT_PAREN, "(", start);
                }
                case ')' -> {
                    offset++;
                    return new Token(TokenType.RIGHT_PAREN, ")", start);
                }
                case '+' -> {
                    offset++;
                    return new Token(TokenType.PLUS, "+", start);
                }
                case '-' -> {
                    offset++;
                    return new Token(TokenType.MINUS, "-", start);
                }
                case '/' -> {
                    offset++;
                    return new Token(TokenType.SLASH, "/", start);
                }
                case '%' -> {
                    offset++;
                    return new Token(TokenType.PERCENT, "%", start);
                }
                case ';' -> {
                    offset++;
                    return new Token(TokenType.SEMICOLON, ";", start);
                }
                case '"' -> {
                    return dialect == Dialect.POSTGRESQL_18
                            ? quoted(start, '"', TokenType.DOUBLE_QUOTED_IDENTIFIER, false)
                            : quoted(start, '"', TokenType.DOUBLE_QUOTED_TEXT, true);
                }
                case '`' -> {
                    return quoted(start, '`', TokenType.BACKTICK_QUOTED_IDENTIFIER, false);
                }
                case '\'' -> {
                    if (dialect == Dialect.MYSQL_8_4) {
                        return quoted(start, '\'', TokenType.SINGLE_QUOTED_TEXT, true);
                    }
                    return quoted(start, '\'', TokenType.SINGLE_QUOTED_TEXT, false);
                }
                default -> {
                }
            }
            if (Character.isDigit(first)) {
                offset++;
                while (offset < sql.length() && Character.isLetterOrDigit(sql.charAt(offset))) {
                    offset++;
                }
                return new Token(TokenType.NUMBER, sql.substring(start, offset), start);
            }
            if (Character.isJavaIdentifierStart(first)) {
                offset++;
                while (offset < sql.length()
                        && (Character.isJavaIdentifierPart(sql.charAt(offset)) || sql.charAt(offset) == '_')) {
                    offset++;
                }
                return new Token(TokenType.IDENTIFIER, sql.substring(start, offset), start);
            }
            String remainder = sql.substring(start);
            if (remainder.startsWith("<>")) {
                offset += 2;
                return new Token(TokenType.NOT_EQUAL, "<>", start);
            }
            if (remainder.startsWith("!=")) {
                offset += 2;
                return new Token(TokenType.NOT_EQUAL, "!=", start);
            }
            if (remainder.startsWith("<=")) {
                offset += 2;
                return new Token(TokenType.LESS_EQUAL, "<=", start);
            }
            if (remainder.startsWith(">=")) {
                offset += 2;
                return new Token(TokenType.GREATER_EQUAL, ">=", start);
            }
            if (remainder.startsWith("||")) {
                offset += 2;
                return new Token(TokenType.CONCAT, "||", start);
            }
            if (first == '<') {
                offset++;
                return new Token(TokenType.LESS, "<", start);
            }
            if (first == '>') {
                offset++;
                return new Token(TokenType.GREATER, ">", start);
            }
            if (first == '=') {
                offset++;
                return new Token(TokenType.EQUAL, "=", start);
            }
            offset++;
            return new Token(TokenType.IDENTIFIER, String.valueOf(first), start);
        }

        private void skipIgnorable() {
            while (offset < sql.length()) {
                int before = offset;
                skipWhitespace();
                skipComments();
                if (offset == before) {
                    return;
                }
            }
        }

        private void skipWhitespace() {
            while (offset < sql.length() && Character.isWhitespace(sql.charAt(offset))) {
                offset++;
            }
        }

        private void skipComments() {
            while (offset < sql.length()) {
                int start = offset;
                char first = sql.charAt(offset);
                if (dialect == Dialect.POSTGRESQL_18 && sql.startsWith("--", start)) {
                    skipToLineEnd(start + 2);
                } else if (dialect == Dialect.MYSQL_8_4 && sql.startsWith("--", start)
                        && isLineCommentCharacter(start + 2)) {
                    skipToLineEnd(start + 2);
                } else if (dialect == Dialect.MYSQL_8_4 && first == '#') {
                    skipToLineEnd(start + 1);
                } else if (first == '/' && offset + 1 < sql.length() && sql.charAt(offset + 1) == '*') {
                    if (boundary && dialect == Dialect.MYSQL_8_4 && isExecutableCommentStart(start)) {
                        return;
                    }
                    if (dialect == Dialect.POSTGRESQL_18) {
                        skipPostgreSqlBlockComment(start);
                    } else {
                        skipMySqlBlockComment(start);
                    }
                } else {
                    return;
                }
            }
        }

        private void skipToLineEnd(int position) {
            offset = position;
            while (offset < sql.length() && sql.charAt(offset) != '\n' && sql.charAt(offset) != '\r') {
                offset++;
            }
        }

        private boolean isLineCommentCharacter(int position) {
            if (position >= sql.length()) {
                return false;
            }
            char character = sql.charAt(position);
            return Character.isWhitespace(character) || Character.isISOControl(character);
        }

        private void skipPostgreSqlBlockComment(int start) {
            int depth = 0;
            while (offset < sql.length()) {
                if (sql.startsWith("/*", offset)) {
                    depth++;
                    offset += 2;
                } else if (sql.startsWith("*/", offset)) {
                    depth--;
                    offset += 2;
                    if (depth == 0) {
                        return;
                    }
                } else {
                    offset++;
                }
            }
            if (boundary) {
                return;
            }
            throw new ParseException(start, "unterminated block comment");
        }

        private void skipMySqlBlockComment(int start) {
            if (offset + 2 < sql.length()
                    && (sql.charAt(offset + 2) == '!' || sql.charAt(offset + 2) == '+')) {
                throw new ParseException(start,
                        "executable MySQL comments are not supported", ParseErrorKind.UNSUPPORTED_CONSTRUCT);
            }
            offset += 2;
            while (offset < sql.length() && !sql.startsWith("*/", offset)) {
                offset++;
            }
            if (offset >= sql.length()) {
                if (boundary) {
                    return;
                }
                throw new ParseException(start, "unterminated block comment");
            }
            offset += 2;
        }

        private boolean isExecutableCommentStart(int start) {
            return start + 2 < sql.length()
                    && sql.startsWith("/*", start)
                    && (sql.charAt(start + 2) == '!' || sql.charAt(start + 2) == '+');
        }

        private Token executableMySqlComment(int start) {
            offset = start + 2;
            while (offset < sql.length() && !sql.startsWith("*/", offset)) {
                offset++;
            }
            if (offset < sql.length()) {
                offset += 2;
            }
            return new Token(TokenType.OPAQUE_LEXICAL_FORM, sql.substring(start, offset), start);
        }

        private boolean isUnicodeStringStart(int start) {
            return start + 2 < sql.length()
                    && (sql.charAt(start) == 'U' || sql.charAt(start) == 'u')
                    && sql.charAt(start + 1) == '&'
                    && sql.charAt(start + 2) == '\'';
        }

        private Token unicodeString(int start) {
            offset = start + 3;
            while (offset < sql.length()) {
                if (sql.charAt(offset) == '\'') {
                    if (offset + 1 < sql.length() && sql.charAt(offset + 1) == '\'') {
                        offset += 2;
                        continue;
                    }
                    offset++;
                    return new Token(TokenType.SINGLE_QUOTED_TEXT, sql.substring(start, offset), start);
                }
                offset++;
            }
            return new Token(TokenType.SINGLE_QUOTED_TEXT, sql.substring(start), start);
        }

        private Token postgresEscapeString(int start) {
            if (boundary) {
                offset = start + 2;
                while (offset < sql.length()) {
                    if (sql.charAt(offset) == '\'') {
                        if (offset + 1 < sql.length() && sql.charAt(offset + 1) == '\'') {
                            offset += 2;
                            continue;
                        }
                        offset++;
                        return new Token(TokenType.ESCAPED_TEXT, sql.substring(start, offset), start);
                    }
                    if (sql.charAt(offset) == '\\' && offset + 1 < sql.length()) {
                        offset += 2;
                        continue;
                    }
                    offset++;
                }
                return new Token(TokenType.ESCAPED_TEXT, sql.substring(start), start);
            }
            offset = start + 2;
            while (offset < sql.length()) {
                char character = sql.charAt(offset);
                if (character == '\'') {
                    if (offset + 1 < sql.length() && sql.charAt(offset + 1) == '\'') {
                        offset += 2;
                        continue;
                    }
                    offset++;
                    return new Token(TokenType.ESCAPED_TEXT, sql.substring(start, offset), start);
                }
                if (character == '\\') {
                    consumePostgreSqlEscape();
                    continue;
                }
                offset++;
            }
            throw new ParseException(start, "unterminated escape string");
        }

        private void consumePostgreSqlEscape() {
            int escapeStart = offset;
            if (offset + 1 >= sql.length()) {
                throw new ParseException(escapeStart, "invalid escape sequence");
            }
            char marker = sql.charAt(offset + 1);
            offset += 2;
            switch (marker) {
                case '\'', '"', '\\', 'b', 'f', 'n', 'r', 't' -> {
                }
                case 'x', 'X' -> {
                    int digits = 0;
                    while (digits < 2 && offset < sql.length() && isHexDigit(sql.charAt(offset))) {
                        offset++;
                        digits++;
                    }
                    if (digits == 0) {
                        throw new ParseException(escapeStart, "invalid escape sequence");
                    }
                }
                case 'u' -> requireHexDigits(escapeStart, 4);
                case 'U' -> requireHexDigits(escapeStart, 8);
                default -> {
                    if (marker >= '0' && marker <= '7') {
                        int digits = 1;
                        while (digits < 3 && offset < sql.length()
                                && sql.charAt(offset) >= '0' && sql.charAt(offset) <= '7') {
                            offset++;
                            digits++;
                        }
                    } else {
                        throw new ParseException(escapeStart, "invalid escape sequence");
                    }
                }
            }
        }

        private void requireHexDigits(int escapeStart, int requiredDigits) {
            for (int index = 0; index < requiredDigits; index++) {
                if (offset >= sql.length() || !isHexDigit(sql.charAt(offset))) {
                    throw new ParseException(escapeStart, "invalid escape sequence");
                }
                offset++;
            }
        }

        private boolean isHexDigit(char character) {
            return (character >= '0' && character <= '9')
                    || (character >= 'a' && character <= 'f')
                    || (character >= 'A' && character <= 'F');
        }

        private Token postgresDollarQuotedString(int start) {
            offset = start + 1;
            String tag;
            if (offset < sql.length() && sql.charAt(offset) == '$') {
                tag = "";
            } else {
                if (offset >= sql.length() || !isPostgreSqlIdentifierStart(sql.charAt(offset))) {
                    if (boundary) {
                        offset = sql.length();
                        return new Token(TokenType.DOLLAR_QUOTED_TEXT, sql.substring(start), start);
                    }
                    throw new ParseException(start, dollarTagDiagnostic(sql, offset));
                }
                int tagStart = offset;
                offset++;
                while (offset < sql.length() && sql.charAt(offset) != '$'
                        && isPostgreSqlIdentifierPart(sql.charAt(offset))) {
                    offset++;
                }
                if (offset >= sql.length() || sql.charAt(offset) != '$') {
                    if (boundary) {
                        offset = sql.length();
                        return new Token(TokenType.DOLLAR_QUOTED_TEXT, sql.substring(start), start);
                    }
                    throw new ParseException(start, dollarTagDiagnostic(sql, offset));
                }
                tag = sql.substring(tagStart, offset);
            }
            offset++;
            String closing = "$" + tag + "$";
            int closingOffset = sql.indexOf(closing, offset);
            if (closingOffset < 0) {
                if (boundary) {
                    offset = sql.length();
                    return new Token(TokenType.DOLLAR_QUOTED_TEXT, sql.substring(start), start);
                }
                throw new ParseException(start, "unterminated dollar-quoted string");
            }
            offset = closingOffset + closing.length();
            return new Token(TokenType.DOLLAR_QUOTED_TEXT, sql.substring(start, offset), start);
        }

        private boolean isPostgreSqlIdentifierStart(char character) {
            return Character.isLetter(character) || character == '_';
        }

        private String dollarTagDiagnostic(String sql, int offset) {
            return offset >= sql.length()
                    ? "invalid dollar-quote tag at input end"
                    : "invalid dollar-quote tag at character " + sql.charAt(offset);
        }

        private boolean isPostgreSqlIdentifierPart(char character) {
            return Character.isLetterOrDigit(character) || character == '_';
        }

        private Token quoted(int start, char quote, TokenType type, boolean escapesBackslashes) {
            offset = start + 1;
            while (offset < sql.length()) {
                char character = sql.charAt(offset);
                if (character == '\\' && escapesBackslashes && offset + 1 < sql.length()) {
                    offset += 2;
                    continue;
                }
                if (character == quote) {
                    if (offset + 1 < sql.length() && sql.charAt(offset + 1) == quote) {
                        offset += 2;
                        continue;
                    }
                    offset++;
                    return new Token(type, sql.substring(start, offset), start);
                }
                offset++;
            }
            if (boundary) {
                return new Token(type, sql.substring(start), start);
            }
            throw new ParseException(start, "unterminated quoted token");
        }
    }
}
