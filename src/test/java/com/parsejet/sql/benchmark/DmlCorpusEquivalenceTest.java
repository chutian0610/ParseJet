package com.parsejet.sql.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class DmlCorpusEquivalenceTest {
    private static final List<DmlCorpus> SAMPLES = DmlCorpusLoader.load();

    @Test
    void loadsDeclaredCorpusVersion() {
        assertEquals("dml-corpus-v1", DmlCorpusLoader.VERSION);
        assertEquals(12, SAMPLES.size());
        assertEquals(12, DmlCorpusLoader.jsonFileCount());
        assertEquals(51, SAMPLES.get(10).sql().lines()
                .filter(line -> line.startsWith("(")).count());
        assertTrue(SAMPLES.get(10).sql().contains(
                "(1, 'system', 'bootstrap')"));
    }

    @Test
    void validatesEveryDeclaredSample() {
        for (DmlCorpus sample : SAMPLES) {
            DmlCorpusEquivalenceValidator.validate(sample);
        }
    }

    @Test
    void coversBothDialectsAndAllDeclaredCategories() {
        for (var category : DmlCorpus.Category.values()) {
            for (var dialect : com.parsejet.sql.Dialect.values()) {
                assertTrue(SAMPLES.stream().anyMatch(sample ->
                                sample.category() == category && sample.dialect() == dialect),
                        "missing samples for " + category + "/" + dialect);
            }
        }
    }
}
