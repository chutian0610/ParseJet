package com.parsejet.baseline.antlr;

import com.parsejet.sql.Ast;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.ParseError;
import com.parsejet.sql.ParseResult;
import com.parsejet.sql.TestResultFactory;
import com.parsejet.sql.ast.Statement;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;

public final class AntlrBaselineParser {
    private final Dialect dialect;

    private AntlrBaselineParser(Dialect dialect) {
        this.dialect = dialect;
    }

    public static AntlrBaselineParser forDialect(Dialect dialect) {
        return new AntlrBaselineParser(dialect);
    }

    public ParseResult parseSingle(String sql) {
        RejectionListener listener = new RejectionListener(sql);
        SelectBaselineLexer lexer = new SelectBaselineLexer(CharStreams.fromString(sql));
        SelectBaselineParser parser = new SelectBaselineParser(new CommonTokenStream(lexer));
        configureErrorHandling(lexer, parser, listener);
        try {
            SelectBaselineParser.StatementContext parseTree = parser.statement();
            Statement statement = new AntlrAstBuilder().build(parseTree);
            if (listener.hasErrors()) {
                return listener.error();
            }
            if (hasIncompleteSyntax(parseTree)) {
                return TestResultFactory.syntaxError(sql, sql.length(), "incomplete syntax");
            }
            ParseError dialectError = dialectError(sql, parseTree);
            if (dialectError != null) {
                return dialectError;
            }
            return TestResultFactory.ast(dialect, statement);
        } catch (RuntimeException exception) {
            return listener.error();
        }
    }

    private ParseError dialectError(String sql, SelectBaselineParser.StatementContext parseTree) {
        if (dialect == Dialect.MYSQL_8_4 && usesPostgreSqlQuotedIdentifier(sql)) {
            return TestResultFactory.syntaxError(sql, 0, "unsupported double-quoted identifier");
        }
        if (dialect == Dialect.MYSQL_8_4) {
            ParseError returning = dmlReturningError(sql, parseTree);
            if (returning != null) {
                return returning;
            }
        }
        if (dialect == Dialect.POSTGRESQL_18) {
            if (new AntlrAstBuilder().usesMySqlLimitOffsetCount(parseTree)) {
                int offset = sql.toUpperCase(java.util.Locale.ROOT).indexOf("LIMIT");
                return TestResultFactory.syntaxError(sql, Math.max(offset, 0),
                        "unsupported LIMIT offset, count syntax");
            }
            ParseError limit = dmlUpdateDeleteLimitError(sql, parseTree);
            if (limit != null) {
                return limit;
            }
        }
        return null;
    }

    private ParseError dmlReturningError(String sql, SelectBaselineParser.StatementContext parseTree) {
        SelectBaselineParser.StatementBodyContext body = parseTree.statementBody();
        SelectBaselineParser.ReturningClauseContext returning = null;
        if (body.insertStatement() != null) {
            returning = body.insertStatement().returningClause();
        } else if (body.updateStatement() != null) {
            returning = body.updateStatement().updateTail().returningClause();
        } else if (body.deleteStatement() != null) {
            returning = body.deleteStatement().deleteTail().returningClause();
        }
        return returning == null ? null : clauseError(sql, returning.RETURNING(),
                "RETURNING is only supported by PostgreSQL");
    }

    private ParseError dmlUpdateDeleteLimitError(
            String sql, SelectBaselineParser.StatementContext parseTree
    ) {
        SelectBaselineParser.StatementBodyContext body = parseTree.statementBody();
        org.antlr.v4.runtime.tree.TerminalNode limit = null;
        if (body.updateStatement() != null && body.updateStatement().updateTail().updateLimit() != null) {
            limit = body.updateStatement().updateTail().updateLimit().LIMIT();
        } else if (body.deleteStatement() != null && body.deleteStatement().deleteTail().deleteLimit() != null) {
            limit = body.deleteStatement().deleteTail().deleteLimit().LIMIT();
        }
        return limit == null ? null : clauseError(sql, limit, "LIMIT is only supported by MySQL");
    }

    private ParseError clauseError(String sql, org.antlr.v4.runtime.tree.TerminalNode node, String reason) {
        return TestResultFactory.syntaxError(sql, node.getSymbol().getStartIndex(), reason);
    }

    private boolean usesPostgreSqlQuotedIdentifier(String sql) {
        int index = 0;
        while (index < sql.length()) {
            char character = sql.charAt(index);
            if (character == '\'') {
                index = skipQuoted(sql, index, '\'', '\\');
            } else if (character == '"') {
                return true;
            } else {
                index++;
            }
        }
        return false;
    }

    private int skipQuoted(String sql, int start, char quote, char escape) {
        int index = start + 1;
        while (index < sql.length()) {
            char character = sql.charAt(index);
            if (character == escape && index + 1 < sql.length()) {
                index += 2;
            } else if (character == quote) {
                return index + 1;
            } else {
                index++;
            }
        }
        return sql.length();
    }

    private boolean hasIncompleteSyntax(SelectBaselineParser.StatementContext statement) {
        SelectBaselineParser.QueryExpressionContext query = statement.statementBody().queryExpression();
        if (query == null) {
            return false;
        }
        return query.queryTerm().stream()
                .anyMatch(term -> term.whereClause() != null && term.whereClause().expression() == null)
                || query.queryTerm().stream()
                .anyMatch(term -> term.groupByClause() != null && term.groupByClause().expression().isEmpty())
                || query.queryTerm().stream()
                .anyMatch(term -> term.havingClause() != null && term.havingClause().expression() == null);
    }

    private static void configureErrorHandling(
            SelectBaselineLexer lexer,
            SelectBaselineParser parser,
            RejectionListener listener
    ) {
        lexer.removeErrorListeners();
        parser.removeErrorListeners();
        lexer.addErrorListener(listener);
        parser.addErrorListener(listener);
    }

    private static final class RejectionListener extends BaseErrorListener {
        private final String sql;
        private int offset = -1;

        private RejectionListener(String sql) {
            this.sql = sql;
        }

        @Override
        public void syntaxError(
                Recognizer<?, ?> recognizer,
                Object offendingSymbol,
                int line,
                int column,
                String message,
                RecognitionException exception
        ) {
            if (offset < 0) {
                offset = offendingSymbol instanceof org.antlr.v4.runtime.Token token
                        ? token.getStartIndex()
                        : Math.max(0, column);
            }
        }

        private boolean hasErrors() {
            return offset >= 0;
        }

        private ParseError error() {
            return TestResultFactory.syntaxError(
                    sql, Math.max(offset, 0), hasErrors() ? "syntax error" : "parse failure");
        }
    }

    private static final class ParseConversionException extends IllegalStateException {
    }
}
