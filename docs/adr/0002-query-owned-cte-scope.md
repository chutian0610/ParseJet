# Query-owned CTE scope

A `WITH` clause introduces one ordered **CTE scope** for the whole **Query**, whether its body is a `SELECT` or a set operation. ParseJet stores and exposes that scope only on `Query`; the former `SelectBody` ownership and dual validation path were removed in the `0.2.0` AST interface rather than preserved through a compatibility adapter, because one owner gives the public interface a single testable seam and keeps generation diagnostics canonical.
