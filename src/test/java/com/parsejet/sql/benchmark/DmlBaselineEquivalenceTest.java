package com.parsejet.sql.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.parsejet.baseline.antlr.AntlrBaselineParser;
import com.parsejet.baseline.javacc.JavaCcBaselineParser;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class DmlBaselineEquivalenceTest {
    private static final List<DmlCorpus> SAMPLES = DmlCorpusLoader.load();

    private static List<DmlCorpus> coverage() {
        return SAMPLES;
    }

    @ParameterizedTest(name = "ANTLR4 {0}")
    @MethodSource("coverage")
    void antlrValidatesDeclaredDmlCorpus(DmlCorpus sample) {
        DmlCorpusEquivalenceValidator.validate(
                sample,
                AntlrBaselineParser.forDialect(sample.dialect())::parseSingle
        );
    }

    @ParameterizedTest(name = "JavaCC {0}")
    @MethodSource("coverage")
    void javaCcValidatesDeclaredDmlCorpus(DmlCorpus sample) {
        DmlCorpusEquivalenceValidator.validate(
                sample,
                JavaCcBaselineParser.forDialect(sample.dialect())::parseSingle
        );
    }

    @org.junit.jupiter.api.Test
    void loadsAllDeclaredDmlSamples() {
        assertEquals(12, SAMPLES.size());
    }
}
