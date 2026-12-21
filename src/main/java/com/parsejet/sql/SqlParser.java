package com.parsejet.sql;

import com.parsejet.sql.ast.Statement;
import com.parsejet.sql.SqlLexer.Lexer;
import com.parsejet.sql.SqlLexer.ParseException;
import com.parsejet.sql.SqlLexer.Token;
import com.parsejet.sql.SqlLexer.TokenType;
import java.util.ArrayList;
import java.util.List;

public final class SqlParser {
    private static final ParseOptions DEFAULT_OPTIONS = ParseOptions.builder().build();

    private final Dialect dialect;
    private final SqlStatementScanner statementScanner;

    private SqlParser(Dialect dialect) {
        this.dialect = dialect;
        this.statementScanner = new SqlStatementScanner(dialect);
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
        SqlStatementScanner.StatementScanResult scan = statementScanner.scanAll(sql);
        if (scan instanceof SqlStatementScanner.StatementScanResult.Failure failure) {
            return failure.error();
        }
        SqlStatementScanner.StatementScanResult.Success success =
                (SqlStatementScanner.StatementScanResult.Success) scan;
        if (success.plans().isEmpty()) {
            return error(sql, ParseErrorKind.SYNTAX, 0, "empty statement");
        }
        SqlStatementScanner.StatementPlan plan = success.plans().get(0);
        if (success.plans().size() > 1) {
            return error(sql, ParseErrorKind.SYNTAX,
                    success.plans().get(1).startOffset(),
                    "single statement parser rejects additional statements", 0);
        }
        ParseError unsupportedStatement = unsupportedStatementError(sql, plan, 0);
        if (unsupportedStatement != null) {
            return unsupportedStatement;
        }
        int parseEnd = plan.terminatorOffset() >= 0 ? plan.terminatorOffset() : sql.length();
        ParserCore parser = new ParserCore(
                new Lexer(sql.substring(plan.startOffset(), parseEnd), dialect),
                dialect, options.maxNestingDepth());
        try {
            Statement statement = parser.statements().parseStatement();
            if (parser.cursor().current().type() != TokenType.END
                    && parser.cursor().current().type() != TokenType.SEMICOLON) {
                return error(sql, ParseErrorKind.SYNTAX,
                        plan.startOffset() + parser.cursor().current().offset(), "unexpected token");
            }
            Token terminator = parser.cursor().next();
            if (terminator.type() != TokenType.END) {
                if (terminator.type() == TokenType.SEMICOLON) {
                    Token extra = parser.cursor().peek();
                    if (extra.type() != TokenType.END) {
                        return error(sql, ParseErrorKind.SYNTAX,
                                plan.startOffset() + extra.offset(),
                                "single statement parser rejects additional statements");
                    }
                } else {
                    return error(sql, ParseErrorKind.SYNTAX,
                            plan.startOffset() + terminator.offset(), "unexpected token");
                }
            }
            return new Ast(dialect, statement);
        } catch (ParseException exception) {
            return error(sql, exception.kind, plan.startOffset() + exception.offset,
                    exception.reason);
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

        SqlStatementScanner.StatementScanResult scan = statementScanner.scanAll(sql);
        if (scan instanceof SqlStatementScanner.StatementScanResult.Failure failure) {
            return failure.error();
        }
        SqlStatementScanner.StatementScanResult.Success success =
                (SqlStatementScanner.StatementScanResult.Success) scan;

        List<ParsedStatement> statements = new ArrayList<>();
        for (int statementIndex = 0; statementIndex < success.plans().size(); statementIndex++) {
            SqlStatementScanner.StatementPlan plan = success.plans().get(statementIndex);
            if (statementIndex >= options.maxStatements()) {
                return error(sql, ParseErrorKind.RESOURCE_LIMIT, plan.startOffset(),
                        "statement count exceeds maximum supported", statementIndex);
            }
            ParseError unsupportedStatement = unsupportedStatementError(sql, plan, statementIndex);
            if (unsupportedStatement != null) {
                return unsupportedStatement;
            }

            try {
                Ast ast = parseStatementAt(plan.statementText(), options.maxNestingDepth());
                statements.add(new ParsedStatement(
                        statementIndex,
                        ast,
                        plan.startOffset(),
                        plan.endOffset()));
            } catch (ParseException exception) {
                return error(sql, exception.kind, plan.startOffset() + exception.offset,
                        exception.reason, statementIndex);
            }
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
        ParserCore parser = new ParserCore(new Lexer(statementSql, dialect), dialect, maxNestingDepth);
        Statement statement = parser.statements().parseStatement();
        if (parser.cursor().current().type() != TokenType.END) {
            throw new ParseException(parser.cursor().current().offset(), "unexpected token");
        }
        return new Ast(dialect, statement);
    }

    private ParseError unsupportedStatementError(
            String sql, SqlStatementScanner.StatementPlan plan, int statementIndex) {
        if (plan.unsupportedFamily() == null) {
            return null;
        }
        return new ParseError(
                sql,
                ParseErrorKind.UNSUPPORTED_STATEMENT,
                plan.unsupportedOffset(),
                plan.unsupportedFamily() + " statements are not supported by the strict core",
                plan.endOffset(),
                statementIndex,
                plan.unsupportedFamily());
    }

    private static <T> T requireRequired(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        return value;
    }
}
