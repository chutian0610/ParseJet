package com.parsejet.sql;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.Expression;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ExpressionGenerationCoverageTest {
    @Test
    void everyPermittedExpressionSubtypeIsRecognizedByCanonicalTraversal()
            throws IOException {
        String traversal = Files.readString(
                Path.of("src/main/java/com/parsejet/sql/SqlGenerationTraversal.java"),
                UTF_8);

        for (Class<?> subtype : Expression.class.getPermittedSubclasses()) {
            String reference = "Expression." + subtype.getSimpleName();
            assertTrue(traversal.contains("instanceof " + reference),
                    "Add an " + reference + " handling branch to the canonical generation traversal");
        }
    }
}
