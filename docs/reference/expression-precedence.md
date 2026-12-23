# Expression precedence contract

This document records the shared precedence contract used by `SqlParser` and `SqlGenerator`. `ExpressionPrecedence` is the executable source of truth for binding powers and rendering ranks. The package-private `OperatorDescriptor` catalog binds each symbolic token to its AST operator text, precedence family, and dialect admissibility. Together they are the precedence matrix and structural guardrails; they are not the complete itemized syntax coverage table required by the parser specification.

## Precedence matrix

The binding columns are Pratt parser binding powers: `left/right`. Prefix columns are the minimum binding power used to parse the operand. The rendering rank orders expression families when deciding whether parentheses are required.

| Family | AST forms | Rendering rank | Associativity | PostgreSQL 18 | MySQL 8.4 |
| --- | --- | ---: | --- | --- | --- |
| `OR` | Binary `OR` | 1 | Left | left 1, right 2 | left 1, right 2 |
| `AND` | Binary `AND` | 2 | Left | left 2, right 3 | left 2, right 3 |
| `NOT` | Unary `NOT` | 3 | Prefix | operand 3 | operand 3 |
| Comparison / `IS NULL` | Binary comparison; Predicate `IS NULL` | 4 | Left for binary; postfix predicate for `IS` | left 4, right 5 | left 4, right 5 |
| `IN` / `BETWEEN` / `LIKE` | Predicate forms | 4 | Left | left 5, right 6 | `IN`/`LIKE` left 4, right 5; `BETWEEN` left 3, right 4 |
| `||` | Binary concatenation / logical alternative | 5 | Left | left 6, right 7 | left 1, right 2 |
| Additive | Binary `+`, `-` | 6 | Left | left 7, right 8 | left 7, right 8 |
| Multiplicative | Binary `*`, `/`, `%` | 7 | Left | left 9, right 10 | left 9, right 10 |
| Sign | Unary `+`, `-` | 8 | Prefix | operand 10 | operand 10 |
| Primary | Literals, identifiers, functions, CASE, CAST, subqueries | 9 | Not applicable | primary | primary |

PostgreSQL gives predicate forms `IN`, `BETWEEN`, and `LIKE` stronger left binding than comparisons and `IS NULL`. MySQL keeps `BETWEEN` weaker than its other predicate forms. `||` has dialect-specific precedence and is consumed by the shared parser through the same precedence model.

## Rendering rules

An AST node does not carry its dialect, so rendering uses a context-free conservative policy:

- Group an operand whose rendering rank is lower than its parent's rank.
- Group an equal-precedence right operand to preserve left associativity.
- Always group equal-precedence predicate operands.
- Always group a non-pipe operand next to a pipe parent and a pipe operand next to a non-pipe parent. This is conservative across both dialects because their `||` binding differs.
- Group a rewritten negative literal under unary minus, for example `-(-5)`.
- Leave primary expressions ungrouped.
- Unary `+` is accepted as syntax and normalized away; the parser returns its operand directly.

## Automated checks

`ExpressionPrecedenceEquivalenceTest` locks the dialect binding contract and generates a deterministic expression pool:

1. Build base literals, identifiers, text, functions, CASE, CAST, and subqueries.
2. Apply prefix `NOT` and `-`, then enumerate supported infix and predicate combinations.
3. Add selected depth-two combinations across precedence families.
4. Place each generated expression in `WHERE`, generate SQL, reparse it, and compare the AST structure with the original expression for both dialects.
5. Verify that generated SQL is stable under a second parse and generation.

`ExpressionGroupingTest` additionally locks exact rendered SQL for arithmetic, boolean, predicate, dialect-sensitive `||`, and AST-rewrite cases.

Run the focused checks with:

```bash
mvn -o -Dtest='ExpressionPrecedenceEquivalenceTest,ExpressionGroupingTest' test
```

Run the complete guardrail with:

```bash
mvn -o verify
```
