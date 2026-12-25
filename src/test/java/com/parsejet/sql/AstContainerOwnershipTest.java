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
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class AstContainerOwnershipTest {
    private static final Pattern PUBLIC_COLLECTION_GETTER = Pattern.compile(
            "public\\s+(?:final\\s+)?(?:List|Map|Set)<[^>]+>\\s+\\w+\\(\\)\\s*\\{(?s)(.*?)\\n\\s*\\}");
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
        List<String> violations = new java.util.ArrayList<>();
        for (Class<?> type : astClasses()) {
            for (Method method : type.getDeclaredMethods()) {
                if (!Modifier.isPublic(method.getModifiers())
                        || method.getParameterCount() != 0
                        || !isContainer(method.getReturnType())) {
                    continue;
                }
                Set<Type> visited = java.util.Collections.newSetFromMap(
                        new java.util.IdentityHashMap<>());
                if (getterExposesNestedContainer(method.getGenericReturnType(), visited)) {
                    violations.add(type.getName() + "." + method.getName());
                }
            }
        }

        assertTrue(violations.isEmpty(), () -> "AST collection getters expose nested collections: "
                + String.join(", ", violations));
    }

    @Test
    void nestedCollectionGetterGuardUnderstandsGenericContainerShapes() {
        assertTrue(getterExposesNestedContainer(
                genericFieldType("NESTED_LIST"), new HashSet<>()));
        assertTrue(getterExposesNestedContainer(
                genericFieldType("UPPER_WILDCARD_NESTED"), new HashSet<>()));
        assertTrue(getterExposesNestedContainer(
                genericFieldType("LOWER_WILDCARD_NESTED"), new HashSet<>()));
        assertFalse(getterExposesNestedContainer(
                genericFieldType("FLAT_LIST"), new HashSet<>()));
        assertFalse(getterExposesNestedContainer(
                genericFieldType("FLAT_SET"), new HashSet<>()));
        assertFalse(getterExposesNestedContainer(
                genericFieldType("FLAT_MAP"), new HashSet<>()));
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

    private static List<Class<?>> astClasses() throws IOException {
        ArrayDeque<Class<?>> pending = new ArrayDeque<>();
        try (Stream<Path> sources = Files.walk(Path.of("src", "main", "java",
                "com", "parsejet", "sql", "ast"))) {
            sources.filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> !path.getFileName().toString().equals("package-info.java"))
                    .forEach(path -> {
                        String fileName = path.getFileName().toString();
                        String className = "com.parsejet.sql.ast."
                                + fileName.substring(0, fileName.length() - ".java".length());
                        try {
                            pending.add(Class.forName(className));
                        } catch (ClassNotFoundException e) {
                            throw new IllegalStateException("Failed to load " + className, e);
                        }
                    });
        }

        List<Class<?>> classes = new java.util.ArrayList<>();
        Set<Class<?>> visited = new HashSet<>();
        while (!pending.isEmpty()) {
            Class<?> type = pending.removeFirst();
            if (!visited.add(type)) {
                continue;
            }
            classes.add(type);
            for (Class<?> nestedType : type.getDeclaredClasses()) {
                pending.add(nestedType);
            }
        }
        return classes;
    }

    static boolean getterExposesNestedContainer(Type returnType, Set<Type> visited) {
        if (!(returnType instanceof ParameterizedType parameterizedType)) {
            return false;
        }
        for (Type typeArgument : parameterizedType.getActualTypeArguments()) {
            if (exposesNestedContainer(typeArgument, visited)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isContainer(Class<?> type) {
        return Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type);
    }

    private static boolean exposesNestedContainer(Type type, Set<Type> visited) {
        if (!visited.add(type)) {
            return false;
        }
        if (type instanceof Class<?> rawType) {
            return isContainer(rawType);
        }
        if (type instanceof ParameterizedType parameterizedType
                && parameterizedType.getRawType() instanceof Class<?> rawType) {
            if (isContainer(rawType)) {
                return true;
            }
            for (Type typeArgument : parameterizedType.getActualTypeArguments()) {
                if (exposesNestedContainer(typeArgument, visited)) {
                    return true;
                }
            }
        }
        if (type instanceof WildcardType wildcardType) {
            for (Type upperBound : wildcardType.getUpperBounds()) {
                if (exposesNestedContainer(upperBound, visited)) {
                    return true;
                }
            }
            for (Type lowerBound : wildcardType.getLowerBounds()) {
                if (exposesNestedContainer(lowerBound, visited)) {
                    return true;
                }
            }
        }
        if (type instanceof GenericArrayType genericArrayType) {
            return exposesNestedContainer(genericArrayType.getGenericComponentType(), visited);
        }
        return false;
    }

    private static Type genericFieldType(String shape) {
        try {
            return AstContainerOwnershipTest.class.getDeclaredField(shape).getGenericType();
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("Missing generic shape " + shape, e);
        }
    }

    private static final List<String> FLAT_LIST = null;

    private static final List<List<String>> NESTED_LIST = null;

    private static final List<? extends Map<String, Set<String>>> UPPER_WILDCARD_NESTED = null;

    private static final List<? super List<Set<String>>> LOWER_WILDCARD_NESTED = null;

    private static final Set<String> FLAT_SET = null;

    private static final Map<String, String> FLAT_MAP = null;
}
