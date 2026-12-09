package com.parsejet.baseline.javacc;

import com.parsejet.sql.Dialect;
import com.parsejet.sql.ParseResult;
import com.parsejet.sql.TestResultFactory;
import com.parsejet.sql.ast.Statement;
import java.io.StringReader;

public final class JavaCcBaselineParser {
    private final Dialect dialect;

    private JavaCcBaselineParser(Dialect dialect) {
        this.dialect = dialect;
    }

    public static JavaCcBaselineParser forDialect(Dialect dialect) {
        return new JavaCcBaselineParser(dialect);
    }

    public ParseResult parseSingle(String sql) {
        SelectBaseline parser = new SelectBaseline(new StringReader(sql));
        parser.dialect(dialect);
        try {
            return TestResultFactory.ast(dialect, parser.Statement());
        } catch (SelectBaseline.DialectRejection rejection) {
            return TestResultFactory.syntaxError(sql, offset(sql, rejection.token), rejection.getMessage());
        } catch (ParseException exception) {
            Token offending = exception.currentToken == null ? null : exception.currentToken.next;
            return offending == null
                    ? TestResultFactory.syntaxError(sql, sql.length(), "syntax error")
                    : TestResultFactory.syntaxError(sql, offset(sql, offending), "syntax error");
        } catch (TokenMgrError error) {
            return TestResultFactory.syntaxError(sql, 0, "lexical error");
        }
    }

    private static int offset(String sql, Token token) {
        int line = 1;
        int column = 1;
        for (int index = 0; index < sql.length(); index++) {
            if (line == token.beginLine && column == token.beginColumn) {
                return index;
            }
            if (sql.charAt(index) == '\n') {
                line++;
                column = 1;
            } else {
                column++;
            }
        }
        return sql.length();
    }
}
