# GLOSSARY

Shared vocabulary for the parser API, benchmarks and agent reviews. Add a term when a public name, benchmark label or recurring document word needs one definition.

## Parser API

| Term | Definition |
| --- | --- |
| Statement | Sealed root for one successfully parsed SQL statement. |
| Container ownership | A container node's responsibility for validating child references and mediating mutation or replacement of its collections; a container itself is not an `Expression`. |
| AST shape ownership | The rule that owning AST nodes validate and preserve their pure structural constraints while `Ast` construction is the completion seam for a public statement. |
| Ownership policy | The shared rule that each owned `Expression` child has one owning `Expression`; container-owned scalar values and non-expression child nodes reject null but do not create an `Expression` parent chain. |
| SelectStatement | `Statement` wrapper around a SELECT `Query`. |
| InsertStatement | `Statement` for an INSERT target, optional column list, VALUES rows or source query, and optional `RETURNING`. |
| InsertValueRow | Named container for one ordered VALUES row; its expressions are validated by the row and exposed as an immutable snapshot. |
| UpdateStatement | `Statement` for an UPDATE target, ordered assignments that preserve duplicate columns, and optional `WHERE`, `LIMIT` or `RETURNING`. |
| DeleteStatement | `Statement` for a DELETE target and optional `WHERE`, `LIMIT` or `RETURNING`. |
| Dialect | Immutable parse and generate configuration: PostgreSQL 18 default semantics or MySQL 8.4 default SQL mode. |
| Ast | Successful `ParseResult` carrying its dialect, `Statement`, and `Statement kind`. |
| CTE scope | Ordered CTE definitions introduced by one `WITH` clause and owned by the whole `Query`. |
| ParseError | Failed `ParseResult` carrying a stable error kind, diagnostic reason, UTF-16 source offsets, one-based line and column, statement index, and unsupported-statement family where applicable. |
| MultiStatementResult | Sealed parse outcome carrying either `MultiStatementAst` or `ParseError`. |
| GenerationResult | Sealed generation outcome carrying either `GeneratedSql` or `GenerationError`. |
| GeneratedSql | Successful generation result exposing dialect-aware SQL text and preserving original lexical forms. |
| GenerationError | Failed generation result carrying a stable diagnostic reason, immutable `Construct path`, and AST `Dialect`; it emits no SQL. |
| MultiStatementAst | Successful ordered result carrying every parsed statement and its source boundary. |
| ParsedStatement | One entry in a `MultiStatementAst`, carrying its `Ast`, index, and `Statement boundary`. |
| ParseOptions | Immutable caller configuration for input length, nesting depth, and statement-count limits. |
| Normalized SQL | Dialect-aware SQL generated from an AST; quoted identifiers and semantic structure remain visible. |
| Expression precedence family | Shared parser and generation traversal classification for an operator; declared in `ExpressionPrecedence` and documented in `docs/reference/expression-precedence.md`. |
| PG_GENERIC precedence family | PostgreSQL catch-all level for native operators not matched by a named family (JSON access, bitwise, and similar); left-associative, between ADDITIVE and PREDICATE. |
| Predicate shape | Typed precedence classification for comparison and predicate forms; declared as `Expression.PredicateShape`. |
| Strict core | The statement families parsed into full ASTs for the first release: `SELECT`, `WITH ... SELECT`, `INSERT`, `UPDATE`, and `DELETE`. |
| Untrusted SQL boundary | ParseJet's bounded syntactic handling of input whose origin and intent are unknown; it validates and positions syntax, while authorization and danger policy belong to the caller. |
| Statement boundary | The source range from a statement's first semantic token through its last semantic token, excluding a terminating semicolon and insignificant comments. |
| Source range | Inclusive start and exclusive end offsets in UTF-16 code units. |
| Join kind | Typed join shape: `COMMA`, `INNER`, `CROSS`, `LEFT`, `RIGHT`, or `FULL`; optional `OUTER` spelling is not part of the model. |
| Join criterion | The `ON` condition or non-empty `USING` column list attached to a qualified join; comma and CROSS joins have no criterion. |
| Statement kind | Stable classification of a strict-core statement as `SELECT`, `INSERT`, `UPDATE`, or `DELETE`. |
| Unsupported statement family | A recognized family outside the strict core, such as DDL or transaction control, returned without an AST. |
| Caller policy | The service's authorization, danger, cost, and operational rules applied to a parsed AST before generation or execution. |
| Boundary scanner | Lexical pass that finds statement source boundaries while treating quoted and comment forms as indivisible ranges. |
| Opaque lexical range | A scanner-recognized form outside the strict core used only for boundary computation; it is neither validated nor represented as AST. |
| Construct path | Ordered stable labels from an AST root to a generation-failing construct. |
| Original lexical form | The submitted spelling of a dialect-sensitive literal that generation preserves to avoid changing escape semantics. |

## Benchmarks

| Term | Definition |
| --- | --- |
| corpus | Fixed, declared JSON sample set used by equivalence tests and JMH; the JSON files are the source of truth. |
| baseline | Reference parser path that produces the same production AST interface as ParseJet for comparison on a shared corpus. |
