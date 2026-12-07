package com.parsejet.sql.benchmark;

import com.parsejet.baseline.antlr.AntlrBaselineParser;
import com.parsejet.baseline.javacc.JavaCcBaselineParser;
import com.parsejet.sql.Dialect;
import java.util.List;
import java.util.function.Function;

public final class DmlCorpusAudit {
    private DmlCorpusAudit() {
    }

    public static void main(String[] args) {
        List<DmlCorpus> samples = DmlCorpusLoader.load();
        audit("ParseJet", samples,
                dialect -> DmlCorpusEquivalenceValidator.parseJetParser(dialect)::parseSingle);
        audit("ANTLR4", samples, dialect -> AntlrBaselineParser.forDialect(dialect)::parseSingle);
        audit("JavaCC", samples, dialect -> JavaCcBaselineParser.forDialect(dialect)::parseSingle);
    }

    private static void audit(String name, List<DmlCorpus> samples,
            Function<Dialect, DmlCorpusEquivalenceValidator.ParseFunction> parserForDialect) {
        int parsed = 0;
        int rejected = 0;
        for (DmlCorpus sample : samples) {
            DmlCorpusEquivalenceValidator.validate(sample, parserForDialect.apply(sample.dialect()));
            if (sample.outcome() == DmlCorpus.Outcome.SUCCESS) {
                parsed++;
            } else {
                rejected++;
            }
        }
        System.out.printf("%s\t%d\t%d%n", name, parsed, rejected);
    }
}
