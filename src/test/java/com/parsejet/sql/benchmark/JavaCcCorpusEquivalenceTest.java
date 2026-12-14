package com.parsejet.sql.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.parsejet.baseline.javacc.JavaCcBaselineParser;
import com.parsejet.sql.Ast;
import com.parsejet.sql.Dialect;
import com.parsejet.sql.ParseError;
import com.parsejet.sql.SqlGenerator;
import com.parsejet.sql.TestResultFactory;
import com.parsejet.sql.ast.SelectBody;
import com.parsejet.sql.ast.SetOperation;
import java.util.List;
import org.junit.jupiter.api.Test;

class JavaCcCorpusEquivalenceTest {
    private static final List<SelectCorpus> SAMPLES = SelectCorpusLoader.load();

    @Test
    void coversTheDeclaredCorpusWithJavaCc() {
        assertEquals(12, SAMPLES.size());
        for (SelectCorpus sample : SAMPLES) {
            SelectCorpusEquivalenceValidator.validate(
                    sample,
                    JavaCcBaselineParser.forDialect(sample.dialect())::parseSingle
            );
        }
    }

    @Test
    void retainsTheComplexQueryStructureAndEveryLongProjection() {
        Ast complex = parseSuccess("postgres-complex-long");
        SelectBody complexBody = assertInstanceOf(SelectBody.class,
                complex.asSelectStatement().query().body());
        assertEquals(2, complexBody.ctes().size());
        assertEquals(3, assertInstanceOf(SelectBody.class,
                complexBody.ctes().get(0).query().body()).items().size());
        assertTrue(TestResultFactory.generatedSql(SqlGenerator.generate(complex))
                .contains("OVER (PARTITION BY"));
        assertInstanceOf(SetOperation.class, parseSuccess("mysql-set-operation")
                .asSelectStatement().query().body());

        SelectBody longList = assertInstanceOf(SelectBody.class,
                parseSuccess("postgresql-long-list").asSelectStatement().query().body());
        assertEquals(10_000, longList.items().size());
    }

    @Test
    void mysqlTreatsDoubleQuotesAsStrings() {
        JavaCcBaselineParser parser = JavaCcBaselineParser.forDialect(Dialect.MYSQL_8_4);
        Ast literal = assertInstanceOf(Ast.class, parser.parseSingle("SELECT \"user\""));
        assertTrue(TestResultFactory.generatedSql(SqlGenerator.generate(literal))
                .contains("\"user\""));

        ParseError invalidQualification = assertInstanceOf(ParseError.class,
                parser.parseSingle("SELECT \"user\".id FROM users"));
        assertEquals(13, invalidQualification.offset());
    }

    private static Ast parseSuccess(String id) {
        SelectCorpus sample = SAMPLES.stream().filter(entry -> entry.id().equals(id))
                .findFirst().orElseThrow();
        return assertInstanceOf(Ast.class,
                JavaCcBaselineParser.forDialect(sample.dialect()).parseSingle(sample.sql()));
    }
}
