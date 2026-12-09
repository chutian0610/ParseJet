# GLOSSARY

Shared vocabulary for the parser API, benchmarks and agent reviews. Add a term when a public name, benchmark label or recurring document word needs one definition.

## Parser API

| Term | Definition |
| --- | --- |
| Statement | Sealed root for one successfully parsed SQL statement. |
| SelectStatement | `Statement` wrapper around a SELECT `Query`. |
| InsertStatement | `Statement` for an INSERT target, optional column list, VALUES rows or source query, and optional `RETURNING`. |
| UpdateStatement | `Statement` for an UPDATE target, ordered assignments that preserve duplicate columns, and optional `WHERE`, `LIMIT` or `RETURNING`. |
| DeleteStatement | `Statement` for a DELETE target and optional `WHERE`, `LIMIT` or `RETURNING`. |
| Dialect | Immutable parse and generate configuration: PostgreSQL 18 default semantics or MySQL 8.4 default SQL mode. |
| Ast | Successful `ParseResult` carrying its dialect and `Statement`. |
| ParseError | Failed `ParseResult` carrying a source offset, reason, and calculated line and column. |
| Normalized SQL | Dialect-aware SQL generated from an AST; quoted identifiers and semantic structure remain visible. |
| Expression precedence family | Shared parser and renderer classification for an operator; declared in `ExpressionPrecedence` and documented in `docs/expression-precedence.md`. |
| Predicate shape | Typed precedence classification for comparison and predicate forms; declared as `Expression.PredicateShape`. |

## Benchmarks

| Term | Definition |
| --- | --- |
| corpus | Fixed, declared JSON sample set used by equivalence tests and JMH; the JSON files are the source of truth. |
| baseline | Reference parser path that produces the same production AST interface as ParseJet for comparison on a shared corpus. |
