package com.parsejet.sql;

import java.io.IOException;
import java.net.URISyntaxException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.Objects;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.Cte;
import com.parsejet.sql.ast.DeleteStatement;
import com.parsejet.sql.ast.DerivedTable;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.InsertValueRow;
import com.parsejet.sql.ast.Join;
import com.parsejet.sql.ast.JoinCriterion;
import com.parsejet.sql.ast.JoinKind;
import com.parsejet.sql.ast.OrderItem;
import com.parsejet.sql.ast.Query;
import com.parsejet.sql.ast.QueryBody;
import com.parsejet.sql.ast.Relation;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.Statement;
import com.parsejet.sql.ast.SelectStatement;
import com.parsejet.sql.ast.SetOperation;
import com.parsejet.sql.ast.Table;
import com.parsejet.sql.ast.UpdateStatement;
import com.parsejet.sql.ast.WindowSpecification;
import com.parsejet.sql.ast.SelectItem;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class AstContractTest {
    @Test
    void astNodesDoNotExposeSqlGeneration() {
        ArrayDeque<Class<?>> pending = new ArrayDeque<>(List.of(
                Statement.class,
                Expression.class,
                Query.class,
                QueryBody.class,
                Relation.class,
                OrderItem.class,
                WindowSpecification.class,
                Cte.class
        ));
        Set<Class<?>> visited = new java.util.HashSet<>();

        while (!pending.isEmpty()) {
            Class<?> type = pending.removeFirst();
            if (!visited.add(type)) {
                continue;
            }
            for (var method : type.getDeclaredMethods()) {
                assertTrue(!method.getName().equals("generate")
                                || !Modifier.isPublic(method.getModifiers()),
                        () -> type + " must not expose public SQL generation");
            }
            if (type.getSuperclass() != null) {
                pending.add(type.getSuperclass());
            }
            for (var interfaceType : type.getInterfaces()) {
                pending.add(interfaceType);
            }
            for (var nestedType : type.getDeclaredClasses()) {
                pending.add(nestedType);
            }
        }
    }

    @Test
    void astTypeRootsPermitOnlyKnownImplementations() {
        assertSealedImplementations(Expression.class, List.of(
                Expression.Binary.class,
                Expression.Case.class,
                Expression.Cast.class,
                Expression.Function.class,
                Expression.Identifier.class,
                Expression.Literal.class,
                Expression.Predicate.class,
                Expression.PreservedLiteral.class,
                Expression.Subquery.class,
                Expression.Unary.class
        ));
        assertSealedImplementations(QueryBody.class,
                List.of(SelectBody.class, SetOperation.class));
        assertSealedImplementations(Relation.class,
                List.of(Table.class, DerivedTable.class, Join.class));
    }

    private static void assertSealedImplementations(
            Class<?> root, List<Class<?>> expectedImplementations) {
        assertTrue(root.isSealed(), () -> root + " must be sealed");

        List<Class<?>> permittedImplementations = Arrays.stream(root.getPermittedSubclasses())
                .toList();
        assertEquals(
                expectedImplementations.stream().map(Class::getName).sorted().toList(),
                permittedImplementations.stream().map(Class::getName).sorted().toList());
        for (Class<?> implementation : permittedImplementations) {
            assertTrue(Modifier.isFinal(implementation.getModifiers()),
                    () -> implementation + " must be final");
            assertEquals(root, implementation.getSuperclass(),
                    () -> implementation + " must directly extend " + root);
        }
    }

    @Test
    void preservedLiteralFactoryRejectsNullLexicalForm() {
        assertThrows(IllegalArgumentException.class, () -> Expression.preservedLiteral(null));
    }

    @Test
    void preservedLiteralSetLexicalFormRejectsNull() {
        var literal = assertInstanceOf(Expression.PreservedLiteral.class,
                Expression.preservedLiteral("$$body$$"));

        assertThrows(IllegalArgumentException.class, () -> literal.setLexicalForm(null));
        assertEquals("$$body$$", literal.lexicalForm());
    }

    @Test
    void preservedLiteralSupportsApprovedMutation() {
        var literal = assertInstanceOf(Expression.PreservedLiteral.class,
                Expression.preservedLiteral("E'old'"));

        literal.setLexicalForm("E'new'");

        assertEquals("E'new'", TestResultFactory.expression(literal));
    }

    @Test
    void literalFactoryAndSetterRejectNullRequiredReferences() {
        assertThrows(IllegalArgumentException.class,
                () -> Expression.stringLiteral(null, Expression.QuoteStyle.SINGLE));

        var literal = assertInstanceOf(Expression.Literal.class, Expression.numericLiteral("1"));
        assertThrows(IllegalArgumentException.class, () -> literal.setValue(null));
    }

    @Test
    void literalSupportsApprovedMutation() {
        var literal = assertInstanceOf(Expression.Literal.class, Expression.numericLiteral("1"));

        literal.setValue("2");

        assertEquals("2", TestResultFactory.expression(literal));
    }

    @Test
    void identifierFactoryAndSetterRejectNullRequiredReferences() {
        assertThrows(IllegalArgumentException.class, () -> Expression.identifier(null, null));
        assertThrows(IllegalArgumentException.class, () -> Expression.quotedIdentifier(null, '"'));

        var identifier = assertInstanceOf(Expression.Identifier.class,
                Expression.identifier("table", "column"));
        assertThrows(IllegalArgumentException.class, () -> identifier.setName(null));
    }

    @Test
    void identifierSupportsApprovedMutation() {
        var identifier = assertInstanceOf(Expression.Identifier.class,
                Expression.identifier("table", "column"));

        identifier.setName("renamed");

        assertEquals("table.renamed", TestResultFactory.expression(identifier));
    }

    @Test
    void castFactoryAndSetterRejectNullRequiredReferences() {
        Expression operand = Expression.numericLiteral("1");
        assertThrows(IllegalArgumentException.class, () -> Expression.cast(null, "integer"));
        assertThrows(IllegalArgumentException.class, () -> Expression.cast(operand, null));

        var cast = assertInstanceOf(Expression.Cast.class,
                Expression.cast(Expression.numericLiteral("1"), "integer"));
        assertThrows(IllegalArgumentException.class, () -> cast.operand(null));
    }

    @Test
    void castSupportsApprovedMutation() {
        var cast = assertInstanceOf(Expression.Cast.class,
                Expression.cast(Expression.numericLiteral("1"), "integer"));

        cast.operand(Expression.numericLiteral("2"));

        assertEquals("CAST(2 AS integer)", TestResultFactory.expression(cast));
    }

    @Test
    void unaryFactoryAndSetterRejectNullRequiredReferences() {
        assertThrows(IllegalArgumentException.class, () -> Expression.unary(null, Expression.numericLiteral("1")));
        assertThrows(IllegalArgumentException.class, () -> Expression.unary("-", null));

        var unary = assertInstanceOf(Expression.Unary.class,
                Expression.unary("-", Expression.numericLiteral("1")));
        assertThrows(IllegalArgumentException.class, () -> unary.operand(null));
    }

    @Test
    void unarySupportsApprovedMutation() {
        var unary = assertInstanceOf(Expression.Unary.class,
                Expression.unary("-", Expression.numericLiteral("1")));

        unary.operand(Expression.numericLiteral("2"));

        assertEquals("-2", TestResultFactory.expression(unary));
    }

    @Test
    void binaryFactoryAndSettersRejectNullRequiredReferences() {
        Expression operand = Expression.numericLiteral("1");
        assertThrows(IllegalArgumentException.class,
                () -> Expression.binary(null, "=", Expression.numericLiteral("2")));
        assertThrows(IllegalArgumentException.class, () -> Expression.binary(operand, null, operand));
        assertThrows(IllegalArgumentException.class,
                () -> Expression.binary(operand, "=", null));

        var binary = assertInstanceOf(Expression.Binary.class,
                Expression.binary(operand, "=", Expression.numericLiteral("2")));
        assertThrows(IllegalArgumentException.class, () -> binary.left(null));
        assertThrows(IllegalArgumentException.class, () -> binary.right(null));
    }

    @Test
    void binarySupportsApprovedMutation() {
        var binary = assertInstanceOf(Expression.Binary.class,
                Expression.binary(Expression.numericLiteral("1"), "=",
                        Expression.numericLiteral("2")));

        binary.left(Expression.numericLiteral("3"));
        binary.right(Expression.numericLiteral("4"));

        assertEquals("3 = 4", TestResultFactory.expression(binary));
    }

    @Test
    void replaceWithRejectsNullAndSupportsApprovedMutation() {
        var binary = assertInstanceOf(Expression.Binary.class,
                Expression.binary(Expression.numericLiteral("1"), "=",
                        Expression.numericLiteral("2")));
        Expression operand = binary.left();

        assertThrows(IllegalArgumentException.class, () -> operand.replaceWith(null));
        operand.replaceWith(Expression.numericLiteral("3"));

        assertEquals("3 = 2", TestResultFactory.expression(binary));
    }

    @Test
    void functionFactoryRejectsNullRequiredReferences() {
        assertThrows(IllegalArgumentException.class,
                () -> Expression.function(null, List.of(), null));
        assertThrows(IllegalArgumentException.class,
                () -> Expression.function("count", null, null));
    }

    @Test
    void caseFactoryRejectsNullRequiredReferences() {
        assertThrows(IllegalArgumentException.class,
                () -> Expression.caseExpression(null, null, null));
    }

    @Test
    void predicateFactoriesRejectNullRequiredReferences() {
        assertThrows(IllegalArgumentException.class,
                () -> Expression.in(null, List.of(), false));
        assertThrows(IllegalArgumentException.class,
                () -> Expression.in(Expression.numericLiteral("1"), null, false));
        assertThrows(IllegalArgumentException.class,
                () -> Expression.inSubquery(null, null, false));
        assertThrows(IllegalArgumentException.class,
                () -> Expression.between(null, null, null, false));
        assertThrows(IllegalArgumentException.class,
                () -> Expression.pattern(null, null, false));
        assertThrows(IllegalArgumentException.class,
                () -> Expression.isNull(null, false));
    }

    @Test
    void predicateSupportsApprovedMutation() {
        var predicate = assertInstanceOf(Expression.Predicate.class,
                Expression.in(Expression.numericLiteral("1"), List.of(Expression.numericLiteral("2")),
                        false));
        Expression operand = predicate.operand();

        operand.replaceWith(Expression.numericLiteral("3"));

        assertEquals("3 IN (2)", TestResultFactory.expression(predicate));
    }

    @Test
    void caseSupportsApprovedMutation() {
        var caseExpression = assertInstanceOf(Expression.Case.class,
                Expression.caseExpression(Expression.numericLiteral("1"),
                        List.of(new Expression.WhenClause(Expression.booleanLiteral(true),
                                Expression.numericLiteral("2"))),
                        Expression.numericLiteral("3")));

        caseExpression.operand(null);
        caseExpression.defaultValue(Expression.numericLiteral("4"));

        assertEquals("CASE WHEN true THEN 2 ELSE 4 END",
                TestResultFactory.expression(caseExpression));
    }

    @Test
    void recordContainersRejectNullRequiredReferences() {
        assertThrows(IllegalArgumentException.class,
                () -> new Expression.WhenClause(null, Expression.numericLiteral("1")));
        assertThrows(IllegalArgumentException.class,
                () -> new Expression.WhenClause(Expression.numericLiteral("1"), null));
        assertThrows(IllegalArgumentException.class,
                () -> new UpdateStatement.Assignment(null, Expression.numericLiteral("1")));
        assertThrows(IllegalArgumentException.class,
                () -> new UpdateStatement.Assignment("status", null));
    }

    @Test
    void cteFactoryRejectsNullRequiredReferences() {
        Query query = Query.of(SelectBody.of(false));
        assertThrows(IllegalArgumentException.class, () -> Cte.of(null, query));
        assertThrows(IllegalArgumentException.class, () -> Cte.of("cte", null));
    }

    @Test
    void queryFactoryAndBodySetterRejectNullRequiredReferences() {
        SelectBody body = SelectBody.of(false);
        assertThrows(IllegalArgumentException.class, () -> Query.of(null));

        Query query = Query.of(body);
        assertThrows(IllegalArgumentException.class, () -> query.body(null));
        query.body(SelectBody.of(true));
        assertTrue(assertInstanceOf(SelectBody.class, query.body()).distinct());
    }

    @Test
    void queryLimitAndOffsetSupportApprovedMutation() {
        Query query = Query.of(selectBody(false));

        query.limit(Expression.numericLiteral("1"));
        query.offset(Expression.numericLiteral("2"));

        assertEquals("SELECT * LIMIT 1 OFFSET 2", TestResultFactory.query(query));
    }

    @Test
    void tableFactoryRejectsNullNameAndAliasSupportsMutation() {
        assertThrows(IllegalArgumentException.class, () -> Table.of(null, null));

        Table table = Table.of("account", null);
        table.alias("a");

        assertEquals("account AS a", TestResultFactory.relation(table));
    }

    @Test
    void derivedTableFactoryRejectsNullQueryAndAliasSupportsMutation() {
        Query query = Query.of(selectBody(false));
        assertThrows(IllegalArgumentException.class, () -> DerivedTable.of(null, null));

        DerivedTable table = DerivedTable.of(query, null);
        table.alias("derived");

        assertEquals("(SELECT *) AS derived", TestResultFactory.relation(table));
    }

    @Test
    void joinFactoryAndSettersRejectNullRequiredReferences() {
        Table left = Table.of("left_table", null);
        Table right = Table.of("right_table", null);
        assertThrows(IllegalArgumentException.class,
                () -> Join.of(null, left, right, null));
        assertThrows(IllegalArgumentException.class,
                () -> Join.of(JoinKind.INNER, null, right, null));
        assertThrows(IllegalArgumentException.class,
                () -> Join.of(JoinKind.INNER, left, null, null));
        assertThrows(IllegalArgumentException.class, () -> Join.of(JoinKind.COMMA,
                left, right, JoinCriterion.on(Expression.booleanLiteral(true))));
        assertThrows(IllegalArgumentException.class, () -> Join.of(JoinKind.CROSS,
                left, right, JoinCriterion.using(List.of("id"))));
        assertThrows(IllegalArgumentException.class, () -> Join.of(JoinKind.LEFT,
                left, right, null));

        Join join = Join.of(JoinKind.INNER, left, right, null);
        assertThrows(IllegalArgumentException.class, () -> join.left(null));
        assertThrows(IllegalArgumentException.class, () -> join.right(null));
        join.criterion(JoinCriterion.on(Expression.booleanLiteral(true)));
        assertEquals("left_table JOIN right_table ON true", TestResultFactory.relation(join));
    }

    @Test
    void orderItemFactoryRejectsNullRequiredReferences() {
        assertThrows(IllegalArgumentException.class, () -> OrderItem.of(null, null, null));

        OrderItem item = OrderItem.of(Expression.numericLiteral("1"), "ASC", "FIRST");
        assertEquals("1 ASC NULLS FIRST", TestResultFactory.orderItem(item));
    }

    @Test
    void selectBodyOptionalRelationsSupportApprovedMutation() {
        SelectBody body = selectBody(false);

        body.from(Table.of("account", null));
        body.where(Expression.booleanLiteral(true));
        body.having(Expression.booleanLiteral(true));
        body.from(null);
        body.where(null);
        body.having(null);

        assertEquals("SELECT *", TestResultFactory.queryBody(body));
    }

    @Test
    void selectItemFactoriesAndSetterRejectRequiredNullReferences() {
        assertThrows(IllegalArgumentException.class, () -> SelectItem.star(null));
        assertThrows(IllegalArgumentException.class,
                () -> SelectItem.star(java.util.Arrays.asList((String) null)));
        assertThrows(IllegalArgumentException.class, () -> SelectItem.of(null));
        assertThrows(IllegalArgumentException.class, () -> SelectItem.of(null, "alias"));

        var item = SelectItem.of(Expression.numericLiteral("1"));
        item.alias("value");
        assertEquals("1 AS value", TestResultFactory.selectItem(item));
    }

    @Test
    void setOperationFactoryAndSettersRejectNullRequiredReferences() {
        SelectBody left = selectBody(false);
        SelectBody right = selectBody(true);
        assertThrows(IllegalArgumentException.class,
                () -> SetOperation.of(null, null, left, right));
        assertThrows(IllegalArgumentException.class,
                () -> SetOperation.of("UNION", null, null, right));
        assertThrows(IllegalArgumentException.class,
                () -> SetOperation.of("UNION", null, left, null));

        SetOperation operation = SetOperation.of("UNION", null, left, right);
        assertThrows(IllegalArgumentException.class, () -> operation.left(null));
        assertThrows(IllegalArgumentException.class, () -> operation.right(null));
        operation.left(selectBody(true));
        operation.right(selectBody(false));
        operation.left(selectBody(true));
        operation.right(selectBody(false));
        assertEquals("SELECT DISTINCT * UNION SELECT *",
                TestResultFactory.queryBody(operation));
    }

    @Test
    void selectStatementFactoryRejectsNullQuery() {
        assertThrows(IllegalArgumentException.class, () -> SelectStatement.of(null));
    }

    @Test
    void insertStatementFactoryAndReturningRejectNullRequiredReferences() {
        Table table = Table.of("account", null);
        assertThrows(IllegalArgumentException.class, () -> InsertStatement.of(null));

        InsertStatement statement = InsertStatement.of(table);
        assertThrows(IllegalArgumentException.class, () -> statement.returning(null));
        assertThrows(IllegalArgumentException.class,
                () -> statement.returning(java.util.Arrays.asList((Expression) null)));
        statement.returning(List.of(Expression.identifier(null, "id")));
        statement.addValueRow(List.of(Expression.identifier(null, "id")));
        assertEquals("INSERT INTO account VALUES (id) RETURNING id",
                TestResultFactory.sql(Dialect.POSTGRESQL_18, statement));
    }

    @Test
    void insertQuerySupportsApprovedMutation() {
        InsertStatement statement = InsertStatement.of(Table.of("account", null));

        assertThrows(IllegalArgumentException.class, () -> statement.query(null));
        statement.query(Query.of(selectBody(false)));

        assertTrue(statement.query().isPresent());
    }

    @Test
    void updateStatementFactoryAndReturningRejectNullRequiredReferences() {
        Table target = Table.of("account", null);
        assertThrows(IllegalArgumentException.class, () -> UpdateStatement.of(null));

        UpdateStatement statement = UpdateStatement.of(target);
        statement.addAssignment(new UpdateStatement.Assignment(
                "status", Expression.stringLiteral("active", Expression.QuoteStyle.SINGLE)));
        assertThrows(IllegalArgumentException.class, () -> statement.returning(null));
        assertThrows(IllegalArgumentException.class,
                () -> statement.returning(java.util.Arrays.asList((Expression) null)));
        statement.returning(List.of(Expression.identifier(null, "id")));
        assertEquals("UPDATE account SET status = 'active' RETURNING id",
                TestResultFactory.sql(Dialect.POSTGRESQL_18, statement));
    }

    @Test
    void updateOptionalClausesSupportApprovedMutation() {
        UpdateStatement statement = UpdateStatement.of(Table.of("account", null));
        statement.addAssignment(new UpdateStatement.Assignment(
                "status", Expression.stringLiteral("active", Expression.QuoteStyle.SINGLE)));

        statement.where(Expression.booleanLiteral(true));
        statement.limit(Expression.numericLiteral("1"));
        statement.where(null);
        statement.limit(null);

        assertEquals("UPDATE account SET status = 'active'",
                TestResultFactory.sql(Dialect.POSTGRESQL_18, statement));
    }

    @Test
    void deleteStatementFactoryAndReturningRejectNullRequiredReferences() {
        Table target = Table.of("account", null);
        assertThrows(IllegalArgumentException.class, () -> DeleteStatement.of(null));

        DeleteStatement statement = DeleteStatement.of(target);
        assertThrows(IllegalArgumentException.class, () -> statement.returning(null));
        assertThrows(IllegalArgumentException.class,
                () -> statement.returning(java.util.Arrays.asList((Expression) null)));
        statement.returning(List.of(Expression.identifier(null, "id")));
        assertEquals("DELETE FROM account RETURNING id",
                TestResultFactory.sql(Dialect.POSTGRESQL_18, statement));
    }

    @Test
    void deleteOptionalClausesSupportApprovedMutation() {
        DeleteStatement statement = DeleteStatement.of(Table.of("account", null));

        statement.where(Expression.booleanLiteral(true));
        statement.limit(Expression.numericLiteral("1"));
        statement.where(null);
        statement.limit(null);

        assertEquals("DELETE FROM account",
                TestResultFactory.sql(Dialect.POSTGRESQL_18, statement));
    }

    @Test
    void windowReferencedNameSupportsApprovedMutation() {
        WindowSpecification window = WindowSpecification.of();

        window.referencedName("named_window");

        assertEquals("named_window", window.referencedName());
    }

    @Test
    void statementContainersOwnTheirCollectionsAndPreserveWindowOrder() {
        SelectBody selectBody = SelectBody.of(false);
        SelectItem item = SelectItem.of(Expression.numericLiteral("1"));
        WindowSpecification firstWindow = WindowSpecification.of();
        WindowSpecification secondWindow = WindowSpecification.of();

        selectBody.addItem(item);
        selectBody.putWindow("w2", secondWindow);
        selectBody.putWindow("w1", firstWindow);

        assertThrows(UnsupportedOperationException.class, () -> selectBody.items().add(item));
        assertThrows(UnsupportedOperationException.class,
                () -> selectBody.groupBy().add(Expression.numericLiteral("1")));
        assertThrows(UnsupportedOperationException.class,
                () -> selectBody.windows().put("w3", WindowSpecification.of()));
        assertEquals(List.of("w2", "w1"), List.copyOf(selectBody.windows().keySet()));

        InsertStatement insert = InsertStatement.of(Table.of("account", null));
        insert.addValueRow(List.of(Expression.numericLiteral("1")));
        assertThrows(UnsupportedOperationException.class, () -> insert.columns().add("id"));
        assertThrows(UnsupportedOperationException.class,
                () -> insert.values().add(InsertValueRow.of(List.of(
                        Expression.numericLiteral("2")))));
        assertThrows(UnsupportedOperationException.class,
                () -> insert.values().get(0).values().add(Expression.numericLiteral("3")));
        assertThrows(IllegalArgumentException.class, () -> insert.setColumn(0, null));
        assertThrows(IllegalArgumentException.class, () -> insert.setValueRow(0, null));

        UpdateStatement update = UpdateStatement.of(Table.of("account", null));
        update.addAssignment(new UpdateStatement.Assignment(
                "status", Expression.numericLiteral("1")));
        assertThrows(UnsupportedOperationException.class,
                () -> update.assignments().add(update.assignments().get(0)));
        assertThrows(IllegalArgumentException.class, () -> update.setAssignment(0, null));

        DeleteStatement delete = DeleteStatement.of(Table.of("account", null));
        delete.addReturning(Expression.identifier(null, "id"));
        assertThrows(UnsupportedOperationException.class,
                () -> delete.returning().add(Expression.identifier(null, "id")));
        assertThrows(IllegalArgumentException.class, () -> delete.addReturning(null));
    }

    private static SelectBody selectBody(boolean distinct) {
        SelectBody body = SelectBody.of(distinct);
        body.addItem(SelectItem.star());
        return body;
    }

    @Test
    void publicAstNodeClassesDoNotExposePublicConstructors() throws IOException, URISyntaxException {
        List<Class<?>> astNodeClasses = publicAstNodeClasses();

        assertFalse(astNodeClasses.isEmpty());
        for (Class<?> astNodeClass : astNodeClasses) {
            assertFalse(Arrays.stream(astNodeClass.getConstructors()).findAny().isPresent(),
                    astNodeClass.getName() + " must not expose a public constructor");
        }
    }

    private static List<Class<?>> publicAstNodeClasses() throws IOException, URISyntaxException {
        String resourcePath = "com/parsejet/sql/ast";
        var packageUrl = Thread.currentThread().getContextClassLoader().getResource(resourcePath);
        Objects.requireNonNull(packageUrl, () -> resourcePath + " was not found on the classpath");

        List<Class<?>> classes = new ArrayList<>();
        try (var paths = Files.walk(Path.of(packageUrl.toURI()))) {
            paths.filter(path -> path.toString().endsWith(".class"))
                    .filter(path -> !path.toString().contains("package-info"))
                    .map(path -> className(path, resourcePath))
                    .forEach(className -> addPublicClasses(classes, className));
        }
        return List.copyOf(classes);
    }

    private static String className(Path path, String resourcePath) {
        String filePath = path.toString().substring(path.toString().indexOf(resourcePath));
        return filePath
                .substring(0, filePath.length() - ".class".length())
                .replace('/', '.');
    }

    private static void addPublicClasses(List<Class<?>> classes, String className) {
        try {
            Class<?> type = Class.forName(className, false, AstContractTest.class.getClassLoader());
            if (isDeliberatePublicRecordContainer(type) || type.isEnum() || type.isInterface()
                    || type.isAnonymousClass()
                    || type.isHidden()) {
                return;
            }
            if (java.lang.reflect.Modifier.isPublic(type.getModifiers()) && !classes.contains(type)) {
                classes.add(type);
            }
            Arrays.stream(type.getDeclaredClasses())
                    .forEach(nestedClass -> addPublicClasses(classes, nestedClass.getName()));
        } catch (ClassNotFoundException | NoClassDefFoundError exception) {
            throw new IllegalStateException("Unable to load AST contract class: " + className, exception);
        }
    }

    private static boolean isDeliberatePublicRecordContainer(Class<?> type) {
        return Set.of(
                "com.parsejet.sql.ast.Expression$WhenClause",
                "com.parsejet.sql.ast.UpdateStatement$Assignment"
        ).contains(type.getName());
    }
}
