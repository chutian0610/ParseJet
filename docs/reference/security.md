# Security boundary guide

ParseJet provides a bounded syntactic boundary for untrusted SQL. This guide is
for service authors who receive SQL from callers, queues, clients, or internal
integrations.

## What ParseJet does

ParseJet accepts a selected SQL dialect and returns structured results:

- successful parsing into a typed AST (`Ast` or `MultiStatementAst`)
- stable parse errors (`ParseError`)
- stable SQL generation results (`GeneratedSql` or `GenerationError`)

It does not connect to a database, execute SQL, authorize a user, enforce row-
or table-level access, estimate cost, or identify semantically dangerous intent.
Those decisions belong to the calling service and its database policy.

## Dialects and strict-core scope

The v0 parser supports exactly two immutable dialect entry points:

- `SqlParser.postgreSql18()` for `Dialect.POSTGRESQL_18`
- `SqlParser.mySql84()` for `Dialect.MYSQL_8_4`

The strict core is:

| Statement family | Examples |
| --- | --- |
| `SELECT` | `SELECT id FROM account` |
| `WITH ... SELECT` | `WITH recent AS (SELECT 1) SELECT * FROM recent` |
| `INSERT` | `INSERT INTO account (id) VALUES (1)` |
| `UPDATE` | `UPDATE account SET name = 'Ada'` |
| `DELETE` | `DELETE FROM account WHERE id = 1` |

The boundary scanner treats comments, quoted identifiers, quoted text,
PostgreSQL dollar quotes, and other supported lexical forms as indivisible
ranges. A semicolon inside one of those ranges does not split statements.

Recognized statements outside the strict core return
`ParseErrorKind.UNSUPPORTED_STATEMENT`. A recognized family may be DDL,
transaction control, session control, privilege control, utility, or another
outside-core statement. This result is not evidence that the submitted text is
syntactically valid.

Known dialect-only constructs return
`ParseErrorKind.UNSUPPORTED_CONSTRUCT`. For example, MySQL rejects PostgreSQL
`RETURNING`, and PostgreSQL rejects MySQL `UPDATE`/`DELETE LIMIT`.

## Parsing entry points

Use `parseSingle` for one statement:

```java
SqlParser parser = SqlParser.postgreSql18();
ParseOptions options = ParseOptions.builder().build();
ParseResult result = parser.parseSingle(sql, options);
```

A trailing semicolon is accepted. A second statement, empty statement, or
unsupported statement is an error.

Use `parseAll` for a bounded batch:

```java
MultiStatementResult result = parser.parseAll(sql, options);
```

`MultiStatementAst.statements()` is unmodifiable. Each `ParsedStatement`
exposes its zero-based index, wrapped `Ast`, and inclusive-start/exclusive-end
UTF-16 source offsets; derive dialect, statement kind, and typed statement from
that `Ast`. Parsing is
fail-fast: the first syntax, resource, unsupported-construct, or unsupported-
statement failure stops the batch.

## Stable failures

Classify errors by `ParseError.kind()`, not by message text:

| Kind | Meaning |
| --- | --- |
| `SYNTAX` | The selected dialect grammar reached an invalid or incomplete sequence. |
| `UNSUPPORTED_CONSTRUCT` | A supported statement family contains a construct rejected by the selected dialect. |
| `RESOURCE_LIMIT` | Input length, nesting depth, or statement count exceeded the configured limit. |
| `UNSUPPORTED_STATEMENT` | The input starts a recognized family outside the strict core. |

`ParseError` also exposes a non-empty reason, UTF-16 offset, optional end
offset, one-based line and column, statement index where applicable, and optional
`UnsupportedStatementFamily`. Empty input, comment-only input, redundant
semicolons, and a second statement in `parseSingle` are `SYNTAX` failures.

## Resource limits

`ParseOptions` has these defaults:

| Option | Default | Maximum |
| --- | ---: | ---: |
| `maxInputLength` | 1,000,000 UTF-16 code units | 1,000,000 |
| `maxNestingDepth` | 100 | 100 |
| `maxStatements` | 64 for `parseAll` | 1,000 |

`parseSingle` ignores `maxStatements` and always enforces one statement.
Input length and statement count apply to the whole submission. Nesting depth
resets for each statement in a batch.

There is no universally correct production setting. Treat the defaults as a
ceiling, not a recommendation. Tighten limits from your endpoint's maximum
legitimate request shape, then record why each value is safe.

These are **non-normative** examples:

```java
ParseOptions singleStatementFromQueue = ParseOptions.builder()
        .maxInputLength(16_384)
        .maxNestingDepth(20)
        .build();

ParseOptions interactiveBatch = ParseOptions.builder()
        .maxInputLength(32_768)
        .maxNestingDepth(24)
        .maxStatements(8)
        .build();
```

A small internal form may use far lower limits; an analytical service may need
higher input or nesting limits. If legitimate traffic exceeds the maximum, use
more granular chunking or a different tool rather than raising limits blindly.

## Thread safety

`SqlParser` and `ParseOptions` are immutable and safe to share across threads.
Each parse call owns its parse state and limits. One request cannot consume
another request's nesting or statement budget.

AST nodes are mutable and not thread-safe. If one `Ast` is shared across
threads, callers own synchronization. Owning AST nodes validate shape and reject
mutations that would turn completed structural state into incomplete state.
Dialect applicability is still evaluated each time generation is called.

## SQL generation

Use the AST's dialect for generation:

```java
GenerationResult result = SqlGenerator.generate(ast);

switch (result) {
    case GeneratedSql generated -> use(generated.text());
    case GenerationError error -> reject(error.reason(), error.constructPath());
}
```

`SqlGenerator.generate(Ast)` is the sole public generation seam. AST nodes expose
structure and mutation, not SQL rendering; `GeneratedSql.text()` is the only exit
for generated SQL text.

The `Expression`, `QueryBody`, and `Relation` AST roots are sealed. Their existing
implementations are the only reachable node shapes, so callers cannot introduce a
third-party implementation through public mutation.

Generation rejects null ASTs with `IllegalArgumentException`, returns a stable
`GenerationError` for dialect violations, and does not emit SQL in those cases.
Pure structural shape is validated by owning AST nodes before `Ast` completion;
therefore a publicly constructed malformed shape fails with
`IllegalArgumentException` instead of becoming a reachable generation input.
`constructPath()` remains unmodifiable and describes a generation-failing AST
area without depending on parser internals.

Relation joins are typed by `JoinKind` and carry at most one `JoinCriterion`.
PostgreSQL rejects a bare qualified join while parsing. MySQL accepts it as a
cartesian product. Generation remains the dialect-aware final defense for a
manually built PostgreSQL bare qualified join.

Dialect clause checks run before structural traversal. Generation still retains
defensive checks for internal or unreachable states, while the public AST API
owns structural completion and mutation transitions. All generation failures
use the same structured `GenerationError` contract.

Dialect-sensitive literal forms are preserved during generation so the parser's
lexical interpretation and the generated SQL stay consistent.

## Authorization is separate

Do not infer authorization from a successful parse. A valid `SELECT` is not a
grant to read the referenced tables, and a valid `DELETE` is not safe merely
because it parsed. Run ParseJet before or alongside policy checks, not as a
replacement for them. Never forward SQL to a database solely because ParseJet
returned an AST.
