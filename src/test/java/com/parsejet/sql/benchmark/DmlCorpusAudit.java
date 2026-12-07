package com.parsejet.sql.benchmark;

import com.parsejet.sql.Dialect;
import com.parsejet.sql.SqlParser;
import java.util.List;

public final class DmlCorpusAudit {
    private DmlCorpusAudit() {
    }

    public static void main(String[] args) {
        List<DmlCorpus> samples = DmlCorpusLoader.load();
        int parsed = 0;
        int rejected = 0;
        for (DmlCorpus sample : samples) {
            DmlCorpusEquivalenceValidator.validate(sample);
            if (sample.outcome() == DmlCorpus.Outcome.SUCCESS) {
                parsed++;
            } else {
                rejected++;
            }
        }
        System.out.printf("ParseJet\t%d\t%d%n", parsed, rejected);
    }
}
