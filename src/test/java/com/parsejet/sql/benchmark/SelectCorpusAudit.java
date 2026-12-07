package com.parsejet.sql.benchmark;

import com.parsejet.baseline.antlr.AntlrBaselineParser;
import com.parsejet.baseline.javacc.JavaCcBaselineParser;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.SqlParser;
import java.util.List;
import java.util.function.Function;

public final class SelectCorpusAudit {
    private SelectCorpusAudit() {
    }

    public static void main(String[] args) {
        List<SelectCorpus> samples = SelectCorpusLoader.load();
        audit("ParseJet", samples, dialect -> (dialect == Dialect.POSTGRESQL_18
                ? SqlParser.postgreSql18() : SqlParser.mySql84())::parseSingle);
        audit("ANTLR4", samples, dialect -> AntlrBaselineParser.forDialect(dialect)::parseSingle);
        audit("JavaCC", samples, dialect -> JavaCcBaselineParser.forDialect(dialect)::parseSingle);
    }

    private static void audit(String name, List<SelectCorpus> samples,
            Function<Dialect, SelectCorpusEquivalenceValidator.ParseFunction> parserForDialect) {
        int parsed = 0;
        int rejected = 0;
        for (SelectCorpus sample : samples) {
            SelectCorpusEquivalenceValidator.validate(sample, parserForDialect.apply(sample.dialect()));
            if (sample.outcome() == SelectCorpus.Outcome.SUCCESS) {
                parsed++;
            } else {
                rejected++;
            }
        }
        System.out.printf("%s\t%d\t%d%n", name, parsed, rejected);
    }
}
