# DML syntax coverage

This table records the DML grammar accepted or explicitly rejected for each reference dialect. It is the source for `DmlCoverageTest`; every declared case is executed.

A row whose construct names another dialect is a cross-dialect negative case. The positive PostgreSQL forms are UPDATE RETURNING and DELETE RETURNING; the positive MySQL forms are UPDATE LIMIT and DELETE LIMIT. PostgreSQL and MySQL share the INSERT positive forms.

The machine-readable copy used to generate this run was local-only SQLite; it is not committed because parse coverage must remain reviewable in the repository.

## PostgreSQL 18

| Construct | Example | Behavior | Normalized SQL | Error offset | Error reason |
| --- | --- | --- | --- | --- | --- |
| INSERT VALUES | `INSERT INTO account (id, name) VALUES (1, 'Ada'), (2, NULL)` | parse/traverse/rewrite/generate | `INSERT INTO account (id, name) VALUES (1, 'Ada'), (2, NULL)` | — | — |
| INSERT SELECT | `INSERT INTO audit (id, name) SELECT id, name FROM account` | parse/traverse/rewrite/generate | `INSERT INTO audit (id, name) SELECT id, name FROM account` | — | — |
| UPDATE RETURNING | `UPDATE account SET status = 'active' WHERE id = 7 RETURNING id` | parse/traverse/rewrite/generate | `UPDATE account SET status = 'active' WHERE id = 7 RETURNING id` | — | — |
| DELETE RETURNING | `DELETE FROM account WHERE status = 'closed' RETURNING id` | parse/traverse/rewrite/generate | `DELETE FROM account WHERE status = 'closed' RETURNING id` | — | — |
| UPDATE LIMIT (MySQL) | `UPDATE account SET status = 'open' WHERE id = 7 LIMIT 1` | reject positioned error | `UPDATE account SET status = 'open' WHERE id = 7 LIMIT 1` | 48 | LIMIT is only supported by MySQL |
| DELETE LIMIT (MySQL) | `DELETE FROM account WHERE id = 7 LIMIT 1` | reject positioned error | `DELETE FROM account WHERE id = 7 LIMIT 1` | 33 | LIMIT is only supported by MySQL |
| INSERT ON CONFLICT | `INSERT INTO account (id) VALUES (1) ON CONFLICT DO NOTHING` | reject positioned error | `INSERT INTO account (id) VALUES (1) ON CONFLICT DO NOTHING` | 36 | INSERT clause |
| extra single-statement input | `INSERT INTO account (id) VALUES (1); SELECT 1;` | reject positioned error | `INSERT INTO account (id) VALUES (1); SELECT 1;` | 37 | single statement parser rejects additional statements |

## MySQL 8.4

| Construct | Example | Behavior | Normalized SQL | Error offset | Error reason |
| --- | --- | --- | --- | --- | --- |
| INSERT VALUES | ``INSERT INTO `order` (id, name) VALUES (1, 'Ada')`` | parse/traverse/rewrite/generate | ``INSERT INTO `order` (id, name) VALUES (1, 'Ada')`` | — | — |
| INSERT without column list | ``INSERT INTO `order` VALUES (1, 'Ada')`` | parse/traverse/rewrite/generate | ``INSERT INTO `order` VALUES (1, 'Ada')`` | — | — |
| UPDATE LIMIT | ``UPDATE `order` SET status = 'open' WHERE id = 7 LIMIT 1`` | parse/traverse/rewrite/generate | ``UPDATE `order` SET status = 'open' WHERE id = 7 LIMIT 1`` | — | — |
| UPDATE without LIMIT | ``UPDATE `order` SET status = 'open' WHERE id = 7`` | parse/traverse/rewrite/generate | ``UPDATE `order` SET status = 'open' WHERE id = 7`` | — | — |
| DELETE LIMIT | ``DELETE FROM `order` WHERE status = 'closed' LIMIT 1`` | parse/traverse/rewrite/generate | ``DELETE FROM `order` WHERE status = 'closed' LIMIT 1`` | — | — |
| DELETE without LIMIT | ``DELETE FROM `order` WHERE status = 'closed'`` | parse/traverse/rewrite/generate | ``DELETE FROM `order` WHERE status = 'closed'`` | — | — |
| INSERT RETURNING (PostgreSQL) | `INSERT INTO account (id) VALUES (1) RETURNING id` | reject positioned error | `INSERT INTO account (id) VALUES (1) RETURNING id` | 36 | RETURNING is only supported by PostgreSQL |
| UPDATE RETURNING (PostgreSQL) | `UPDATE account SET status = 'open' WHERE id = 7 RETURNING id` | reject positioned error | `UPDATE account SET status = 'open' WHERE id = 7 RETURNING id` | 48 | RETURNING is only supported by PostgreSQL |
| DELETE RETURNING (PostgreSQL) | `DELETE FROM account WHERE id = 7 RETURNING id` | reject positioned error | `DELETE FROM account WHERE id = 7 RETURNING id` | 33 | RETURNING is only supported by PostgreSQL |
| INSERT ON DUPLICATE KEY UPDATE | `INSERT INTO account (id) VALUES (1) ON DUPLICATE KEY UPDATE name = 'Ada'` | reject positioned error | `INSERT INTO account (id) VALUES (1) ON DUPLICATE KEY UPDATE name = 'Ada'` | 36 | INSERT clause |

## Limits

- INSERT supports an optional column list with VALUES rows, or an explicit column list with a SELECT/WITH source query.
- UPDATE and DELETE target one named table; UPDATE assignments use simple column names.
- PostgreSQL supports RETURNING for INSERT, UPDATE, and DELETE; MySQL does not.
- MySQL supports LIMIT for UPDATE and DELETE; PostgreSQL rejects it at the clause keyword offset.
- INSERT conflict clauses and additional statements remain rejected.
- A clause manually added to an AST is checked again during generation, so a MySQL AST cannot generate RETURNING and a PostgreSQL AST cannot generate UPDATE/DELETE LIMIT.
- Both dialects support `IN` with an expression list, `BETWEEN` with two bounds, and `LIKE` with a pattern expression, including their negated forms. Each negated form uses the binding rules and positioned errors of its positive form.
- Both dialects support `IN` and `NOT IN` with a direct subquery starting with `SELECT` or `WITH` in SELECT and DML expressions. Callers can access and rewrite the query through `Expression.Predicate.subquery()`. MySQL rejects a top-level `LIMIT` in this form at the `LIMIT` keyword, while PostgreSQL accepts it.
