# PostgreSQL SELECT Query Family Design

## Intent

Implement issue #3 as a complete PostgreSQL SELECT query-family slice: common query shapes must parse into a traversable, mutable AST and regenerate normalized PostgreSQL SQL.

## Decision

Replace the minimal table-list model with a relation/query model:

- A query owns CTEs, a relation body, ORDER BY, LIMIT, and OFFSET.
- A SELECT body owns projection, FROM relation, WHERE, GROUP BY, HAVING, and window definitions.
- Relations cover named tables, derived tables/subqueries, and INNER/LEFT/RIGHT/FULL/CROSS joins.
- Expressions use precedence parsing for arithmetic, concatenation, comparison, boolean, NULL, IN, BETWEEN, LIKE, CASE, CAST, function calls, aggregates, scalar subqueries, and window calls.
- Set operations cover UNION, INTERSECT, and EXCEPT with DISTINCT/ALL.

The AST exposes mutable child containers and controlled replacement so rewriting remains parent-aware. The generator recursively emits PostgreSQL-only normalized SQL. A PostgreSQL coverage table records each supported construct and unsupported negative cases; every positive case tests parse, rewrite, and generation.

## Non-goals

No MySQL query-family expansion, semantic analysis, optimization, DML, or cross-dialect output. Unsupported PostgreSQL syntax remains an explicit positioned parse error.
