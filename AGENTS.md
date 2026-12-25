## Agent skills

### Issue tracker

Issues and specs are tracked in this repo's GitHub Issues. See `docs/agents/issue-tracker.md`.

Every repository change must follow the Issue and PR workflow.

1. Before editing, identify an existing GitHub Issue for the work or create one that records the scope.
2. Commit the work on a topic branch and open a pull request against `main` that references the issue.
3. Merge the work into `main` through that pull request.
4. Complete a code review before merging and record it on the PR. See `docs/agents/code-review.md`.

### Triage labels

Use the default labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, and `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Use the single-context layout. See `docs/agents/domain.md`.

### Specification and benchmarks

Use `docs/README.md` as the canonical documentation index. Shared terms are defined in `GLOSSARY.md`.
When changing expression precedence, AST grouping or dialect binding, read `docs/reference/expression-precedence.md`.
When changing SQL generation traversal, generated SQL text, or generation error precedence, read `docs/reference/security.md`.
When changing AST container ownership, read `docs/adr/0003-ast-container-ownership.md`.
When changing AST shape constraints or `Ast` completion validation, read `docs/adr/0004-ast-shape-ownership.md`.
When changing JavaCC baseline grammar actions, read `docs/benchmarks/baselines/javacc.md`.

### Refactor verification and review

- For behavior-preserving changes to keyword matching or dialect checks, run representative edge cases against the base revision first. Capture the observed parse result, error reason and offset, or generated SQL in regression tests as applicable.
- For working-tree reviews, use `git status --short` alongside the diff and inspect new files that belong to the change.
