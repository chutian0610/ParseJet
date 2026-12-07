package com.parsejet.sql.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SelectCorpusEquivalenceTest {
    private static final List<SelectCorpus> SAMPLES = SelectCorpusLoader.load();

    @Test
    void loadsDeclaredCorpusVersion() {
        assertEquals("select-corpus-v1", SelectCorpusLoader.VERSION);
        assertEquals(12, SAMPLES.size());
        assertEquals(12, SelectCorpusLoader.jsonFileCount());
        assertEquals("SELECT \"user\".id FROM \"user\"", SAMPLES.get(6).sql());
    }

    @Test
    void validatesEveryDeclaredSample() {
        for (SelectCorpus sample : SAMPLES) {
            SelectCorpusEquivalenceValidator.validate(sample);
        }
    }

    @Test
    void coversBothDialectsAndAllDeclaredCategories() {
        for (var category : SelectCorpus.Category.values()) {
            for (var dialect : com.parsejet.sql.Dialect.values()) {
                assertTrue(SAMPLES.stream().anyMatch(sample ->
                                sample.category() == category && sample.dialect() == dialect),
                        "missing samples for " + category + "/" + dialect);
            }
        }
    }
}
