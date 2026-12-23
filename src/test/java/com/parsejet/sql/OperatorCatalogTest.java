package com.parsejet.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.parsejet.sql.SqlLexer.Token;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class OperatorCatalogTest {
    private static Stream<OperatorDescriptor> descriptors() {
        return Arrays.stream(OperatorDescriptor.values());
    }

    @Test
    void symbolicTokenTypesBindToExactlyOneDescriptor() {
        Set<SqlLexer.TokenType> tokenTypes = new HashSet<>();
        for (OperatorDescriptor descriptor : OperatorDescriptor.values()) {
            tokenTypes.add(descriptor.tokenType());
        }

        assertEquals(OperatorDescriptor.values().length, tokenTypes.size());
    }

    @ParameterizedTest
    @MethodSource("descriptors")
    void descriptorBindsTokenAndEveryOperatorTextToOnePrecedence(
            OperatorDescriptor descriptor) {
        for (String operator : descriptor.operators()) {
            Token token = new Token(descriptor.tokenType(), operator, 0);

            assertSame(descriptor, OperatorDescriptor.forToken(token), operator);
            assertSame(descriptor.precedence(),
                    OperatorDescriptor.precedenceForBinaryOperator(operator), operator);
        }
    }

    @Test
    void keywordBinaryOperatorsResolveThroughTheSamePrecedenceLookup() {
        assertSame(ExpressionPrecedence.AND,
                OperatorDescriptor.precedenceForBinaryOperator("AND"));
        assertSame(ExpressionPrecedence.OR,
                OperatorDescriptor.precedenceForBinaryOperator("or"));
    }
}
