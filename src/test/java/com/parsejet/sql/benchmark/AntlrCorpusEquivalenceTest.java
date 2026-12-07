package com.parsejet.sql.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.baseline.antlr.AntlrBaselineParser;
import com.parsejet.baseline.javacc.JavaCcBaselineParser;
import com.parsejet.sql.Ast;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.ParseError;
import com.parsejet.sql.ParseResult;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class AntlrCorpusEquivalenceTest {
    private static final List<SelectCorpus> SAMPLES = SelectCorpusLoader.load();

    @Test
    void coversTheDeclaredCorpusWithAntlr() {
        assertEquals(12, SAMPLES.size());
        for (SelectCorpus sample : SAMPLES) {
            SelectCorpusEquivalenceValidator.validate(
                    sample,
                    AntlrBaselineParser.forDialect(sample.dialect())::parseSingle
            );
        }
    }

    @Test
    void antlrAcceptsEveryDeclaredSuccessSample() {
        for (SelectCorpus sample : SAMPLES) {
            if (sample.outcome() == SelectCorpus.Outcome.SUCCESS) {
                assertTrue(AntlrBaselineParser.forDialect(sample.dialect()).parseSingle(sample.sql())
                                instanceof com.parsejet.sql.Ast,
                        sample.id() + ": expected ANTLR AST");
            }
        }
    }

    @Test
    void baselineLimitJudgementsMatch() {
        List<Function<String, ParseResult>> parsers = List.of(
                AntlrBaselineParser.forDialect(Dialect.POSTGRESQL_18)::parseSingle,
                JavaCcBaselineParser.forDialect(Dialect.POSTGRESQL_18)::parseSingle);
        for (Function<String, ParseResult> parser : parsers) {
            assertInstanceOf(Ast.class, parser.apply("SELECT id FROM users LIMIT 10"));
            assertInstanceOf(ParseError.class, parser.apply("SELECT id FROM users LIMIT 5, 10"));
        }
    }
}
