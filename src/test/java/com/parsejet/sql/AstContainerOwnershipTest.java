package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.Join;
import com.parsejet.sql.ast.JoinCriterion;
import com.parsejet.sql.ast.JoinKind;
import com.parsejet.sql.ast.InsertValueRow;
import com.parsejet.sql.ast.OrderItem;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SelectItem;
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.WindowSpecification;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class AstContainerOwnershipTest {
    private static final Pattern PUBLIC_COLLECTION_GETTER = Pattern.compile(
            "public\\s+(?:final\\s+)?(?:List|Map|Set)<[^>]+>\\s+\\w+\\(\\)\\s*\\{(?s)(.*?)\\n\\s*\\}");
    private static final Pattern NESTED_PUBLIC_COLLECTION_GETTER = Pattern.compile(
            "public\\s+(?:final\\s+)?(?:List|Map|Set)<[^<>]*(?:List|Map|Set)<");
    private static final Pattern DIRECT_FIELD_RETURN = Pattern.compile(
            "return\\s+(?:this\\.)?[A-Za-z_$][A-Za-z0-9_$]*\\s*;");

    @Test
    void publicCollectionGettersDoNotExposeBackingFields() throws IOException {
        try (Stream<Path> sources = Files.walk(Path.of("src", "main", "java",
                "com", "parsejet", "sql", "ast"))) {
            List<Path> violations;
            try (Stream<Path> javaSources = sources
                    .filter(path -> path.toString().endsWith(".java"))
                    .sorted()) {
                violations = javaSources.flatMap(path -> {
                    try {
                        return scanSource(path).stream();
                    } catch (IOException e) {
                        throw new IllegalStateException("Failed to read " + path, e);
                    }
                }).toList();
            }

            assertTrue(violations.isEmpty(), () -> "AST collection getters expose backing fields: "
                    + String.join(", ", violations.stream().map(Object::toString).toList()));
        }
    }

    @Test
    void publicCollectionGettersDoNotExposeNestedCollections() throws IOException {
        try (Stream<Path> javaSources = Files.walk(Path.of("src", "main", "java",
                "com", "parsejet", "sql", "ast"))) {
            List<Path> violations = javaSources
                    .filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> {
                        try {
                            return NESTED_PUBLIC_COLLECTION_GETTER.matcher(
                                    Files.readString(path, StandardCharsets.UTF_8)).find();
                        } catch (IOException e) {
                            throw new IllegalStateException("Failed to read " + path, e);
                        }
                    })
                    .sorted()
                    .toList();

            assertTrue(violations.isEmpty(), () -> "AST collection getters expose nested collections: "
                    + String.join(", ", violations.stream().map(Object::toString).toList()));
        }
    }

    @Test
    void insertValueRowOwnsOrderedExpressions() {
        InsertValueRow row = InsertValueRow.of(List.of(Expression.numericLiteral("1")));

        assertThrows(IllegalArgumentException.class, () -> InsertValueRow.of(null));
        assertThrows(IllegalArgumentException.class,
                () -> InsertValueRow.of(java.util.Arrays.asList((Expression) null)));
        assertThrows(IllegalArgumentException.class, () -> row.addValue(null));
        assertThrows(IllegalArgumentException.class, () -> row.setValue(0, null));
        assertThrows(UnsupportedOperationException.class,
                () -> row.values().add(Expression.numericLiteral("2")));

        row.addValue(Expression.numericLiteral("2"));
        row.setValue(0, Expression.numericLiteral("3"));

        assertEquals(List.of("3", "2"), row.values().stream()
                .map(TestResultFactory::expression)
                .toList());
    }

    @Test
    void queryContainersRejectInvalidEntriesAndPreserveOrder() {
        Query query = Query.of(SelectBody.of(false));
        assertThrows(IllegalArgumentException.class, () -> query.addCte(null));
        assertThrows(IllegalArgumentException.class, () -> query.addOrderBy(null));
        assertThrows(UnsupportedOperationException.class,
                () -> query.ctes().add(Cte.of("added", query)));
        assertThrows(UnsupportedOperationException.class,
                () -> query.orderBy().add(OrderItem.of(Expression.numericLiteral("1"), null, null)));

        query.addCte(Cte.of("second", Query.of(SelectBody.of(false))));
        query.addCte(Cte.of("first", Query.of(SelectBody.of(false))));
        query.addOrderBy(OrderItem.of(Expression.numericLiteral("2"), null, null));
        query.addOrderBy(OrderItem.of(Expression.numericLiteral("1"), null, null));
        query.setOrderBy(0, OrderItem.of(Expression.numericLiteral("3"), null, null));

        assertEquals(List.of("second", "first"),
                query.ctes().stream().map(Cte::name).toList());
        assertEquals(List.of("3", "1"), query.orderBy().stream()
                .map(item -> TestResultFactory.expression(item.expression())).toList());
    }

    @Test
    void scalarStringContainersRejectInvalidEntriesAndPreserveOrder() {
        SelectItem star = SelectItem.star(List.of("catalog", "schema"));
        Join join = Join.of(
                JoinKind.INNER, Table.of("left", null), Table.of("right", null), null);

        assertThrows(UnsupportedOperationException.class, () -> star.starQualifiers().add("other"));
        assertThrows(IllegalArgumentException.class,
                () -> JoinCriterion.using(java.util.Arrays.asList("id", null)));
        assertThrows(IllegalArgumentException.class,
                () -> JoinCriterion.using(List.of()));
        assertThrows(UnsupportedOperationException.class,
                () -> ((JoinCriterion.Using) JoinCriterion.using(List.of("id")))
                        .columns().add("other"));

        join.criterion(JoinCriterion.using(List.of("account_id", "name")));

        assertEquals(List.of("catalog", "schema"), star.starQualifiers());
        assertEquals(JoinCriterion.using(List.of("account_id", "name")),
                join.criterion().orElseThrow());
    }

    @Test
    void windowOrderByExpressionsFollowFunctionOwnership() {
        WindowSpecification window = WindowSpecification.of();
        Expression expression = Expression.numericLiteral("1");
        window.addOrderBy(OrderItem.of(expression, null, null));
        assertFalse(expression.hasParent());

        var function = (Expression.Function) Expression.function(
                "row_number", List.of(), window);
        assertTrue(expression.isOwnedBy(function));
        assertThrows(UnsupportedOperationException.class, () -> window.orderBy().add(null));

        var shared = (Expression.Binary) Expression.binary(
                Expression.numericLiteral("2"), "=", Expression.numericLiteral("3"));
        assertThrows(IllegalArgumentException.class, () -> expression.replaceWith(shared.left()));
        expression.replaceWith(Expression.numericLiteral("3"));
        assertFalse(expression.hasParent());
        assertTrue(window.orderBy().get(0).expression().isOwnedBy(function));
    }

    private static List<Path> scanSource(Path path) throws IOException {
        String source = Files.readString(path, StandardCharsets.UTF_8);
        return PUBLIC_COLLECTION_GETTER.matcher(source).results()
                .filter(result -> DIRECT_FIELD_RETURN.matcher(result.group(1)).find())
                .map(result -> path)
                .toList();
    }
}
