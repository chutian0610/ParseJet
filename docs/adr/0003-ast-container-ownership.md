# AST container ownership

AST containers return immutable snapshots from public collection getters and preserve the order in which the parser encountered their entries. Callers mutate collections only through explicit methods on the owning container. Those methods validate required references and reject null children at the ownership boundary, rather than allowing raw list or map handles to construct invalid AST states.

When a container owns `Expression` children, replacement goes through the owning container so the prior child detaches and the replacement becomes owned by the enclosing `Expression`. Containers themselves are not `Expression` nodes and do not participate in the Expression parent chain.

This design keeps collection ownership in one testable seam. It prevents accidental aliasing between parser-constructed and caller-constructed AST state, makes invalid child references fail close to the mutation, and preserves canonical validation and rendering order. The change to immutable public snapshots is intentional for the current AST interface; callers that previously relied on raw mutable handles migrate to the container methods.

Public AST collection getters must not expose a collection of collections. A recurring row-like concept gets a named container, such as `InsertValueRow`, so each level of nesting has an explicit ownership and mutation boundary.
