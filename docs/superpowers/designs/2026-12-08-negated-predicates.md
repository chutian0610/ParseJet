# Negated Predicate Design

## Scope

Support `NOT IN` with an expression list, `NOT BETWEEN` with two bounds, and `NOT LIKE` with a pattern expression in PostgreSQL 18 and MySQL 8.4. The shared expression parser makes these forms available in the existing SELECT and DML expression positions. Subquery operands for `IN`, `LIKE … ESCAPE`, and dialect-wide precedence changes are separate work.

## Decision

Recognize `NOT` followed by `IN`, `BETWEEN`, or `LIKE` after a left operand. Reuse each positive predicate's binding powers, operand parser, and AST factory with negation enabled. The `Ast` then generates normalized SQL in the same syntactic form, including after a child expression is rewritten.

Expose the left operand through `Expression.Predicate.operand()`. Callers rewrite this child with the existing `Expression.replaceWith` method.

Wrapping a positive predicate in unary `NOT` would also represent negation. It would give callers a different AST shape and emit a prefix form, so the existing predicate AST with its negation flag fits the chosen SQL output.

## Acceptance

- Exercise all three forms through both dialects, with representative SELECT and DML statements. Test mixed-case keywords, quoted identifiers, and a negated predicate alongside a logical operator.
- Assert that `score NOT BETWEEN 1 AND 5 AND active = 1` is a conjunction with the full range predicate on the left. Check `AND` and `OR` grouping through AST structure.
- Rewrite an operand through the existing AST traversal API, generate normalized SQL, and reparse it. Check that both the rewrite and the negation survive.
- For incomplete recognized predicates, assert the existing predicate-specific error reason and source offset. At end of input, `id NOT IN` reports `expected ( after IN`, `score NOT BETWEEN 1` reports `expected AND`, and `name NOT LIKE` reports `expected expression`. In `id NOT foo`, `unexpected token` points to `NOT`.
- Keep the new cases in ParseJet tests. Run the existing tests for prefix `NOT` and positive predicates, plus the shared corpus tests against ParseJet, ANTLR4, and JavaCC. Update the parser coverage documentation with the feature.
