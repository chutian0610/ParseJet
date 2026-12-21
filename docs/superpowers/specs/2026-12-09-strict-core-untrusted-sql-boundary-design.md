# Strict Core Untrusted SQL Boundary Design

## Intent

Prepare ParseJet's first externally consumable JVM release for services that receive SQL from callers or clients. The first release will parse a strict core grammar, enforce caller-configurable resource limits, report every parse failure with a stable position, and reject recognized unsupported statement families instead of pretending they were validated. "Safe" describes this bounded, predictable parsing behavior; it does not mean semantic danger detection. The calling service remains responsible for authorization and policy; ParseJet will provide the predictable syntactic boundary those policies need.

This design supports Issue #52.
It was synthesized and approved as spec Issue #53.

## Why now

The parser already has PostgreSQL 18 and MySQL 8.4 SELECT/DML support, positioned parse errors, deterministic AST generation, thread-local parse state, and resource-safety tests. The remaining gap is the external contract: callers cannot yet configure limits, parse multiple statements safely, distinguish unsupported statement families from syntax errors, or receive structured generation failures.

## Goals

- Treat SQL input as untrusted at the public API boundary.
- Enforce explicit input-length, nesting-depth, and statement-count limits.
- Parse one or more statements without string splitting on semicolons.
- Return a positioned error for the first invalid or unsupported statement.
- Let callers distinguish syntax, resource-limit, and unsupported-statement failures.
- Return structured generation failures instead of ad-hoc runtime exceptions.
- Keep PostgreSQL and MySQL parse state isolated across concurrent calls.
- Accept SQL comments as insignificant syntax and PostgreSQL dollar-quoted strings as string literals.
- Produce a standard Java 17 JAR with sources, javadoc, and a stable automatic module name.
- Document the security model, supported grammar boundary, and release checklist.

## Non-goals

- Executing SQL or connecting to a database.
- Deciding whether a syntactically valid statement is authorized or safe for a particular account.
- Semantic analysis, query optimization, or cross-dialect translation.
- Preserving comments, whitespace, or source formatting.
- Supporting PostgreSQL or MySQL modes beyond the existing reference configurations.
- Claiming complete PostgreSQL 18 or MySQL 8.4 grammar coverage.

## Anti-goals

- Silently accepting an unsupported statement as "validated."
- Letting parser limits depend on mutable global state.
- Turning a missing authorization check, destructive DML, or unsafe data access into a parser-level security guarantee.
- Expanding grammar breadth faster than the coverage tables and equivalence tests can constrain it.

## Constraints

- The supported strict core remains PostgreSQL 18 and MySQL 8.4 `SELECT`, `WITH ... SELECT`, `INSERT`, `UPDATE`, and `DELETE`.
- DML dialect rules remain immutable per parser and dialect.
- Parse failures must expose offsets that can produce line and column values.
- Existing benchmark corpora and comparable baselines must remain semantically comparable.
- The first library release must not depend on test-only ANTLR, JavaCC, JMH, or JUnit artifacts.

## Approaches considered

### 1. Strict core — selected

Complete the contracts needed by an untrusted-input boundary, but support only the existing strict grammar. Recognized DDL, transaction-control, session-control, privilege-control, and utility statements, including `COPY`, return a positioned unsupported-statement error. This gives the first release a small API, predictable behavior, and a security model the current tests can actually support.

### 2. Broad statement classifier

Recognize many statement families without building full ASTs. This would serve a general SQL gateway sooner, but it would require a second classifier API, many family-specific boundary rules, and coverage claims far beyond the current parser. It would delay the first trustworthy release.

### 3. Two-layer supported and unsupported results

Return full ASTs for the strict core and classification ranges for many unsupported families. This is the most flexible API, but it combines two products in the first release and forces callers to reason about which classifications are reliable. It can follow later without breaking the strict-core design.

Decision: build approach 1. A later broad-classifier layer can be additive after the strict-core result contract is stable.

## Public parsing contract

### Parse configuration

Add an immutable `ParseOptions` value with a builder:

| Option | Default | Meaning |
| --- | ---: | --- |
| `maxInputLength` | 1,000,000 UTF-16 code units | Reject longer input before tokenization. Inclusive range: 1 to 1,000,000. |
| `maxNestingDepth` | 100 | Replace the parser-wide constant and bound recursive query/expression descent. Inclusive range: 1 to 100. |
| `maxStatements` | 64 | Bound statements accepted by the multi-statement entry point. Inclusive range: 1 to 1,000. |

`maxNestingDepth` counts the parser's existing logical descent depth: each recursive query or expression parser entry increments the same counter, rather than counting individual Java stack frames. The 100 maximum preserves the existing verified recursion ceiling. Callers can lower limits for tighter service boundaries. A zero statement limit is invalid because both entry points must process one detected statement. The no-option methods retain these defaults so existing programmatic callers can migrate incrementally.

### Single statement

`SqlParser.parseSingle(String, ParseOptions)` remains the strict single-statement entry point. A trailing semicolon is accepted. A second non-empty statement, empty statement, or unsupported statement is an error. The current no-options overload delegates to the defaults.

`Ast` exposes the stable `StatementKind`; multi-statement callers derive it from `ParsedStatement.ast()`, so both single-statement and multi-statement callers can apply policy without instanceof chains.

`Ast` retains `dialect()`, `asStatement()`, and `asSelectStatement()`. `asSelectStatement()` keeps its existing typed access behavior and throws `NoSuchElementException` for another statement family. The unused `Ast.asError()` is removed. `ParseResult` remains a sealed marker interface; callers discriminate its `Ast` and `ParseError` cases with Java pattern matching rather than paired conversion methods.

`Ast.dialect()` is a required reference. Every parse entry point sets it from the selected dialect, and generation always uses that AST dialect rather than a separate generation-time dialect setting.

The existing `parse(String)` alias is removed. V0 exposes `parseSingle(String, ParseOptions)`, `parseSingle(String)`, `parseAll(String, ParseOptions)`, and `parseAll(String)`. The no-options overloads delegate to the default options. `maxStatements` applies only to `parseAll`; `parseSingle` always enforces its own one-statement boundary and ignores that option. The parse and generation entry points reject a null input or AST with `IllegalArgumentException`; null is a programming-interface failure, not an untrusted-SQL parse result.

`maxInputLength` and `maxStatements` apply to the whole input and whole batch. `maxNestingDepth` resets to zero for each statement in a batch, so earlier statements cannot consume the resource budget of later statements.

### Multiple statements

Add `SqlParser.parseAll(String, ParseOptions)` returning a sealed `MultiStatementResult` with `MultiStatementAst` and `ParseError` cases. The parser advances through its lexer, preserves statement start and end offsets, and treats only semicolons as terminators. Semicolons inside quoted values, quoted identifiers, comments, dollar-quoted text, or other supported token forms never split statements.

A successful `MultiStatementAst` contains an ordered, unmodifiable list of `ParsedStatement` items. `Ast` continues to represent one parsed statement. Each `ParsedStatement` exposes:

- zero-based `statementIndex`
- source start offset
- source end offset after the final token, before a terminating semicolon when present
- wrapped `Ast` carrying the dialect, stable `StatementKind`, and typed `Statement`

`MultiStatementAst.statements()` returns an unmodifiable `List<ParsedStatement>`. `ParsedStatement` exposes `statementIndex()`, `ast()`, `startOffset()`, and `endOffset()`. `startOffset()` and `endOffset()` are primitive `int` values because every successful parsed statement has a known source boundary.

Source offsets use inclusive start and exclusive end positions in UTF-16 code units. A statement's end excludes its terminating semicolon, trailing whitespace, and trailing comments. For an unsupported statement whose boundary scan reaches input inside an unclosed lexical form, the exclusive end is the input length.

The first syntax, resource, or unsupported-statement failure returns a `ParseError` containing the failed statement index and stops the batch. This preserves fail-fast parsing and avoids recovery behavior. A batch with more than `maxStatements` statements fails with `ParseErrorKind.RESOURCE_LIMIT`; its reason identifies the statement-count boundary. Empty input fails at offset zero. An extra semicolon creates an empty statement and fails at that semicolon; consecutive semicolons are not silently skipped.

Comments never create statements. A trailing comment after the final semicolon is ignored. Comment-only input is an empty statement whose error offset is the first comment opening. Comments between statements do not consume statement indexes.

`statementIndex()` returns `Optional<Integer>` and is present for every statement-scoped parse failure. Indexes are zero-based. Empty input reports index 0. `parseSingle` reports index 0. If `maxStatements` is 64, a rejected 65th statement reports index 64. An empty statement after one valid statement reports index 1.

### Error classification and positions

Add a stable `ParseErrorKind`:

| Kind | Use |
| --- | --- |
| `SYNTAX` | Recognized grammar reached an invalid or incomplete token sequence. |
| `UNSUPPORTED_CONSTRUCT` | A supported statement family contains a construct the selected dialect rejects. |
| `RESOURCE_LIMIT` | Input length, nesting depth, or statement count exceeded. |
| `UNSUPPORTED_STATEMENT` | The input begins a recognized family outside the strict core. |

`ParseError` exposes kind, reason, character offset, line, column, optional end offset, statement index where applicable, and optional unsupported family. `endOffset()` is present for `UNSUPPORTED_STATEMENT`, points to the end of the recognized statement before its terminating semicolon, and is empty for syntax and resource-limit failures. The family is the stable enum `UnsupportedStatementFamily` with exactly these v0 values: `DDL`, `TRANSACTION_CONTROL`, `SESSION_CONTROL`, `PRIVILEGE_CONTROL`, `UTILITY`, and `OTHER_UNSUPPORTED`. A future minor release may add values and must document them in release notes; callers select policy from `ParseErrorKind` first, because the family list is open across versions.

Empty input, comment-only input, a redundant semicolon, and a second non-empty statement after a single statement are `SYNTAX` errors. Input-length failures are `RESOURCE_LIMIT` errors at offset zero. Nesting-depth failures are `RESOURCE_LIMIT` errors at the offset of the token whose recursive descent would exceed the limit. Statement-count failures are `RESOURCE_LIMIT` errors at the start offset of the first rejected statement.

`line()` and `column()` remain `Optional<Integer>` for compatibility and are always present on a `ParseError`. Both are one-based. Their units and line breaks follow the source-range rules above: columns count UTF-16 code units, and `\n`, `\r\n`, and a lone `\r` each advance to the next line.

`reason()` remains a human-readable diagnostic field. It must be non-empty and useful, but callers select policy from `ParseErrorKind`, source position, statement index, and unsupported family. Exact reason wording may improve in patch or minor releases.

The v0 classifier recognizes exactly the DDL first keywords (`CREATE`, `ALTER`, `DROP`, `TRUNCATE`, `RENAME`, `COMMENT`), transaction-control first keywords (`BEGIN`, `START`, `COMMIT`, `ROLLBACK`, `SAVEPOINT`, `RELEASE`), session or context first keywords (`SET`, `RESET`, `USE`, `SHOW`), privilege first keywords (`GRANT`, `REVOKE`), utility first keywords (`EXPLAIN`, `ANALYZE`, `VACUUM`, `CHECKPOINT`, `CALL`, `COPY`, `LOCK`, `KILL`, `LISTEN`, `NOTIFY`), and `DESCRIBE`/`DESC`. The classifier checks identifier-shaped tokens case-insensitively without converting non-ASCII input. Unknown tokens continue through the normal grammar and produce `SYNTAX` errors rather than being guessed as statement families. A future minor release may extend this catalog.

### Lexical comments and dollar quotes

The lexer accepts insignificant comments in both reference dialects. PostgreSQL accepts `-- comment` and nested `/* block comment */`. MySQL accepts `# comment`, non-nested `/* block comment */`, and `-- comment` only when whitespace or a control character follows the two dashes. Comments are skipped during tokenization, do not participate in statement splitting, and are not represented in the AST. Unterminated comments produce positioned `SYNTAX` errors. MySQL executable comments are recognized only as `/*` immediately followed by `!`; an optional five-digit version number may follow. They are not skipped as ordinary comments and are rejected as `UNSUPPORTED_CONSTRUCT` at the comment opening so executable syntax is never silently discarded. MySQL optimizer hints beginning `/*+` are also rejected as `UNSUPPORTED_CONSTRUCT` rather than discarded as comments.

PostgreSQL accepts ordinary single-quoted strings with doubled single-quote escapes and treats backslashes as literal characters under default `standard_conforming_strings`. It also accepts `E'...'` strings with PostgreSQL escape sequences. `U&'...'` strings remain unsupported and produce `SYNTAX` errors in this release.

PostgreSQL dollar-quoted strings are accepted as string literals. A literal has the form `$tag$body$tag$`; the opening and closing tags must match, and an empty tag is valid. The tag uses the same character repertoire as a PostgreSQL unquoted identifier, including non-ASCII identifier characters, but a `$` may not occur inside the tag. PostgreSQL `E'...'` strings are validated according to PostgreSQL escape syntax; an invalid escape produces a positioned `SYNTAX` error at the start of that escape. The AST preserves enough information to reproduce the original dollar-quote spelling and body during generation; comments and whitespace inside the literal body remain part of the literal. MySQL input using dollar quoting produces a positioned `SYNTAX` error.

The statement-boundary scanner uses this same dialect-aware lexical model. A semicolon inside a comment, quoted identifier, ordinary string, or dollar-quoted string cannot terminate a statement.

For boundary computation, the scanner recognizes a dialect-aware lexical superset, including forms outside the strict core such as PostgreSQL `U&'...'` and MySQL executable comments. These are opaque ranges used only to find statement boundaries; the scanner does not validate their contents or represent them as AST. An unsupported statement remains `UNSUPPORTED_STATEMENT` even when it contains such a form. A supported statement containing a MySQL executable comment remains `UNSUPPORTED_CONSTRUCT`.

For an unsupported statement, the parser returns the first-token offset, does not produce an AST, and uses a lexer-driven boundary scan to expose the statement end before the terminating semicolon. String literals, quoted identifiers, comments, and supported lexical forms cannot terminate that scan. This result is explicitly not proof that the unsupported statement is syntactically valid.

Malformed lexical input inside an unsupported statement, including an unterminated quote or comment, remains `UNSUPPORTED_STATEMENT`; it is not reclassified as `SYNTAX`. The boundary scanner stops at input end in that case. This result explicitly makes no syntactic-validity claim.

Known dialect-only constructs inside a supported family use `UNSUPPORTED_CONSTRUCT`. Examples include PostgreSQL `RETURNING` parsed with the MySQL parser and MySQL update/delete `LIMIT` parsed with the PostgreSQL parser. Unsupported syntax within an otherwise supported family that is not already a named dialect rule remains `SYNTAX`.

The initial named catalog is PostgreSQL `RETURNING`, PostgreSQL `ON CONFLICT`, MySQL update/delete `LIMIT`, and MySQL `ON DUPLICATE KEY UPDATE`, each checked against the dialect that does not support it. Catalog additions may occur in minor releases. Parse-time callers classify with `UNSUPPORTED_CONSTRUCT` and use its stable position and `reason()` diagnostics; AST-generation callers additionally receive the failing construct in `GenerationError.constructPath()`.

A `WITH` clause whose top-level statement is `INSERT`, `UPDATE`, or `DELETE` remains outside the strict core in this release. It returns `UNSUPPORTED_STATEMENT` with family `OTHER_UNSUPPORTED`; the error offset is the first non-`SELECT` statement keyword after the CTE definitions.

Leading comments do not change statement classification. A statement whose first semantic token is `CREATE`, `BEGIN`, `GRANT`, or another recognized unsupported keyword is classified by that token. A supported statement containing a MySQL executable comment fails as `UNSUPPORTED_CONSTRUCT` at the executable comment, even when its other text would parse.

## Structured generation contract

Add a sealed `GenerationResult` with `GeneratedSql` and `GenerationError`. `GenerationError` carries a stable reason, optional unsupported construct path, and the dialect. It does not carry a source position in this release because AST nodes do not retain source ranges. Adding source positions to every AST node is a separate, later API project.

Public constructors and mutators reject null required references with `IllegalArgumentException`. Dialect violations and semantic unsupported constructs encountered during generation return `GenerationError`. In particular, adding PostgreSQL `RETURNING` to a MySQL AST or MySQL update/delete `LIMIT` to a PostgreSQL AST must not emit SQL. A malformed but non-null AST reachable through public mutation also returns `GenerationError` with a construct path; it is a caller-facing validation failure, not an internal crash.

The v0 API exposes one generation path. It does not add a `generateOrThrow` convenience or another exception-based shortcut.

`GenerationError.constructPath()` returns an unmodifiable `List<String>` from the AST root to the failing construct. Empty means the path is unknown. Path labels are stable and testable; `reason()` remains diagnostic wording.

Path labels describe AST structure rather than implementation internals. Examples include `ast`, `statement.kind`, `insert.values[0][1]`, `update.returning[0]`, `query.limit`, and `expression.binary.left`. A list value uses its zero-based position; a missing optional node is never part of the path.

AST nodes remain mutable and are not thread-safe in v0. Callers own synchronization when one AST is shared across threads. Generation validates the AST reachable at invocation time; validating a prior AST does not freeze later mutations.

Ordinary single-quoted strings continue to round-trip through the existing escaped literal model. PostgreSQL `E'...'` strings and PostgreSQL dollar-quoted strings preserve their original lexical form, including dollar tag and literal body, so generation cannot alter escape semantics.

Result constructors are package-private. Only parser entry points produce `Ast`, `ParseError`, `MultiStatementAst`, and related results.

`ParseError` exposes `kind()`, `reason()`, `offset()`, `line()`, `column()`, `endOffset()`, `statementIndex()`, and `unsupportedFamily()`. Optional values use `Optional<Integer>` and `Optional<UnsupportedStatementFamily>`, matching the existing optional line and column style rather than introducing `OptionalInt`. `GeneratedSql` exposes `text()`. `GenerationError` exposes `reason()`, `constructPath()`, and `dialect()`. `SqlGenerator.generate(Ast)` remains the sole public generation entry point and changes its return type from `String` to the structured `GenerationResult`.

AST nodes do not expose SQL rendering methods. Package-private validation and rendering implementations are composed only behind `SqlGenerator.generate(Ast)`; `GeneratedSql.text()` remains the sole exit for generated SQL text.

`Expression`, `QueryBody`, and `Relation` are sealed roots with final permitted implementations. Public mutation can reshape an AST but cannot introduce a third-party node implementation into generation.

Every direct `Expression` child has exactly one owning node. Child collections expose immutable snapshots, and explicit owning mutators validate replacement ownership before detaching the prior child so a rejected mutation cannot corrupt parent links.

`Ast` constructors become package-private along with other result constructors. A test-source-only `com.parsejet.sql.TestResultFactory` package bridge can construct `Ast` and `ParseError` for same-classpath tests. It is absent from the main and published JARs. Existing ANTLR and JavaCC baseline tests use that bridge rather than keeping a public production constructor or null-dialect AST path.

The public Java packages remain `com.parsejet.sql` and `com.parsejet.sql.ast`. Result, options, error, kind, and boundary contracts live in `com.parsejet.sql`; AST types remain in `com.parsejet.sql.ast`. Internal scanner and parser implementation classes stay outside these public packages.

## Security model

ParseJet provides syntactic validation, positioning, structural traversal, and resource containment. It does not decide whether a statement is authorized, benign, economically safe, or allowed for a database role. A service still needs its own policy layer.

The documented caller pattern is:

1. Select the reference dialect explicitly.
2. Apply deployment-specific `ParseOptions` before parsing.
3. Reject every `ParseError`.
4. Traverse the returned AST and apply service policy by statement type and structure.
5. Generate SQL only from the validated and policy-approved AST.

`SELECT` can still be expensive for the database, return sensitive rows, or express policy-legal but operationally undesirable queries. `DELETE` without a WHERE clause is syntactically valid. Those outcomes are policy decisions, not parser defects.

Comment removal happens during tokenization. The resulting AST does not retain the removed text, so ParseJet cannot be used to prove that submitted SQL text exactly matches another SQL string.

`SqlParser` instances are immutable and safe to reuse across threads. Each call receives independent parse state, options enforcement, and dialect isolation. Parsed ASTs remain mutable and not thread-safe; callers own synchronization for shared ASTs.

`docs/reference/security.md` does not define one universal recommended limit. It explains selecting a maximum legitimate input and statement count plus operational headroom, then tightening `maxNestingDepth` to the grammar depth actually used. It gives separate examples for interactive user input and internal batch ingestion and marks them as examples rather than defaults or library-enforced recommendations.

## Library packaging

The first release targets:

- Java 17 bytecode and API level.
- Group `com.parsejet`, artifact `parsejet`.
- Version `0.1.0`, tagged as `v0.1.0`.
- No required runtime dependencies.
- A deterministic `Automatic-Module-Name` of `com.parsejet.sql`.
- Main JAR, sources JAR, and javadoc JAR.
- A Maven POM containing project name, description, license, developers, and SCM metadata.
- The Apache License 2.0, with a root `LICENSE` file and `Apache-2.0` in the POM.

The engineering milestone produces reproducible local and CI artifacts. Actual Maven Central publication is a separate human-credentialed workflow; this design requires the artifact metadata, license, and release checklist to be ready for it. Developer and SCM metadata use the current GitHub project identity unless the maintainer supplies a different publication identity.

Reproducible release evidence means a clean checkout built with the documented toolchain produces the declared artifact contents and a recorded artifact hash. V0 does not promise byte-for-byte reproducibility across JDK vendors or operating systems. The checklist records JDK, Maven, operating system, exact build command, commit, and artifact hash.

## Documentation deliverables

Add a caller-facing security model and API boundary guide at `docs/reference/security.md` covering:

- supported statement families and dialect rules
- unsupported families and why they fail
- every public error kind
- default limits and deployment-specific tightening guidance
- thread-safety guarantees
- the difference between syntax validation and authorization
- rewrite and generation rules after policy approval

Add a release checklist at `docs/release/checklist.md` covering tests, corpus equivalence, benchmark evidence, artifact inspection, dependency audit, documentation review, and version/tag steps.

## Verification plan

- Unit tests cover `ParseOptions` validation and defaults.
- Multi-statement tests cover ordered ASTs, offsets, statement indexes, trailing semicolons, empty statements, statement limits, quoted semicolons, comments, and mixed dialect-only clauses.
- Unsupported-statement tests cover all classified families in both dialects and verify positioned errors without AST output.
- Syntax tests verify that unknown text remains `SYNTAX` and is not misclassified as unsupported.
- Resource tests verify input, nesting, and statement boundaries under bounded time with no stack overflow.
- Concurrency tests reuse one parser across many calls and verify per-call limits, dialect isolation, and stable results.
- Generation tests cover successful SQL, dialect violations, unsupported AST mutations, and error paths.
- Existing SELECT/DML corpus, round-trip, expression precedence, resource-safety, and baseline equivalence tests must remain green.
- Formal release reports exist at `docs/benchmarks/runs/v0.1.0/select/` and `docs/benchmarks/runs/v0.1.0/dml/`. Each directory contains `report.md`, `environment.txt`, JMH JSON files, and corpus outcomes. Parser call-stack profiles remain in GitHub Actions artifacts and are not committed.
- `mvn -o verify` must pass locally before CI review.

## Release criteria

- All public contracts above are implemented and documented.
- No unsupported statement can produce an `Ast`.
- Every parse and generation failure has a stable kind, reason, and position where a source position exists.
- The strict-core coverage tables execute as tests in CI.
- Formal SELECT and DML JMH runs complete once against the release candidate. Their durable repository evidence is stored under `docs/benchmarks/runs/v0.1.0/{select,dml}/` with `report.md`, `environment.txt`, JMH JSON files, and corpus outcomes; call-stack profiles remain in the linked GitHub Actions artifact.
- The formal benchmark runs establish the first public performance baseline; later contract-only changes do not require a full JMH rerun unless parser, AST, or generation hot paths change materially.
- The published POM contains no test-scoped dependency leakage.
- The POM and root license identify Apache-2.0, and the release is tagged `v0.1.0`.
- The API/security guide and release checklist are reviewed.
- The release artifact builds reproducibly from a clean checkout.

## Rollout

Implement as a sequence of independently reviewable tickets:

1. Introduce `ParseOptions` and move parser limits behind it.
2. Add structured generation results.
3. Add statement-boundary scanning and `parseAll`.
4. Add unsupported-family classification and error kinds.
5. Add packaging metadata, API/security documentation, and the release checklist.
6. Run full verification, run formal SELECT and DML JMH once, and prepare the first release change set.

The strict-core boundary and rejected broad-classifier alternative are recorded in `docs/adr/0001-strict-core-untrusted-sql-boundary.md`.

Ticket split and ordering should be confirmed before implementation begins.
