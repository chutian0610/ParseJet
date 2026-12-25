# AST shape ownership

## Status

Accepted

## Context

The AST is intentionally mutable so callers can build and transform statements
incrementally. Earlier SQL generation therefore carried checks for public
structural failures such as an empty SELECT list, an INSERT without exactly one
source, an empty VALUES row, an empty assignment list, an empty CASE list, and
an empty IN list. That arrangement discovered invalid caller-built state only
late and made the generator responsible for ownership rules it did not own.

The container ownership model already gives each container an explicit
mutation boundary. It does not, by itself, say when a whole statement is
complete enough to render or prevent a completed statement from decaying.

## Decision

Pure AST shape and arity constraints are owned by the AST node that owns the
failing collection or references. Owners reject invalid canonical child shape
close to the mutation and allow intentionally incomplete intermediate state.

`Ast` construction is the public completion seam. When a statement is wrapped
with its dialect, its owning statement validates its complete shape. DELETE has
no source or cardinality completion constraint, but its optional expressions
still validate nested query shape. The completion check reports
`IllegalArgumentException` with
the owning node's stable reason and does not expose a generation construct path
because generation has not started.

`Ast` and the AST node packages are intentionally separated. Owning statement
classes expose minimal idempotent completion bridges so `Ast` can call
package-private owning-node validation without moving the completion rule into a
central validator.

Completed shape is transition-safe. An owner rejects a mutation that would turn
completed state into incomplete state or create a forbidden alternative source.
For example, a completed query body cannot be replaced with an empty body, a
complete query cannot receive an incomplete CTE, INSERT VALUES and source query
remain mutually exclusive, and the last IN value cannot be removed.

SQL generation retains null defenses, dialect checks, and defenses for internal
or unreachable states. It no longer owns shape failures reachable through the
public AST API.

## Consequences

Public API callers get shape failures at mutation or AST completion instead of
receiving a `GenerationError` for known-invalid AST state. This keeps structural
ownership near the mutable node while preserving generation as the final
dialect-aware boundary.

Adding a new AST shape constraint requires the owning node to validate canonical
construction, reject completion-invalid state at `Ast`, preserve transition
safety for completed state, and remove the corresponding public-reachable check
from generation traversal.
