package com.parsejet.sql.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.baseline.antlr.AntlrBaselineParser;
import java.util.List;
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
}
