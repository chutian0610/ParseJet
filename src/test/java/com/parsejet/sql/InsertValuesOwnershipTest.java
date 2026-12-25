package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.parsejet.sql.ast.Expression;
import com.parsejet.sql.ast.InsertStatement;
import com.parsejet.sql.ast.InsertValueRow;
import com.parsejet.sql.ast.Table;
import java.util.List;
import org.junit.jupiter.api.Test;

class InsertValuesOwnershipTest {
    @Test
    void valuesGetterReturnsImmutableStatementAndRowSnapshots() {
        InsertStatement insert = InsertStatement.of(Table.of("account", null));
        insert.addValueRow(List.of(Expression.numericLiteral("1")));

        List<InsertValueRow> values = insert.values();
        assertThrows(UnsupportedOperationException.class,
                () -> values.add(InsertValueRow.of(List.of(Expression.numericLiteral("2")))));
        assertThrows(UnsupportedOperationException.class,
                () -> values.get(0).values().add(Expression.numericLiteral("2")));
        assertThrows(UnsupportedOperationException.class,
                () -> values.get(0).values().set(0, Expression.numericLiteral("2")));
        assertThrows(UnsupportedOperationException.class,
                () -> values.get(0).values().remove(0));

        assertEquals("1", TestResultFactory.expression(
                insert.values().get(0).values().get(0)));
    }

    @Test
    void explicitMutationGoesThroughTheOwningContainer() {
        InsertStatement insert = InsertStatement.of(Table.of("account", null));
        insert.addValueRow(List.of(Expression.numericLiteral("1")));

        insert.setValueRow(0, List.of(Expression.numericLiteral("2")));

        assertEquals("2", TestResultFactory.expression(
                insert.values().get(0).values().get(0)));
    }

    @Test
    void addingValueRowCopiesTheCallerSuppliedList() {
        var row = new java.util.ArrayList<Expression>();
        row.add(Expression.numericLiteral("1"));
        InsertStatement insert = InsertStatement.of(Table.of("account", null));

        insert.addValueRow(row);
        row.add(Expression.numericLiteral("2"));

        assertEquals(1, insert.values().get(0).values().size());
    }
}
