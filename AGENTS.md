## Agent skills

### Issue tracker

Issues and specs are tracked in this repo's GitHub Issues. See `docs/agents/issue-tracker.md`.

Every repository change must follow the Issue and PR workflow.

1. Before editing, identify an existing GitHub Issue for the work or create one that records the scope.
2. Commit the work on a topic branch and open a pull request against `main` that references the issue.
3. Merge the work into `main` through that pull request.
4. Complete a code review before merging.

### Triage labels

Use the default labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, and `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Use the single-context layout. See `docs/agents/domain.md`.

### Specification and benchmarks

Parser requirements, dialect scope and acceptance criteria live in `spec/spec-design-parsejet-parser.md`. Benchmark corpora, reports and runner instructions live in `docs/benchmarks/`; run SELECT with `scripts/run-select-jmh.sh` and DML with `scripts/run-dml-jmh.sh`. Shared terms are defined in `GLOSSARY.md`.
When changing expression precedence, AST grouping or dialect binding, read `docs/expression-precedence.md`.

### Refactor verification and review

- For behavior-preserving changes to keyword matching or dialect checks, run representative edge cases against the base revision first. Capture the observed parse result, error reason and offset, or generated SQL in regression tests as applicable.
- For working-tree reviews, use `git status --short` alongside the diff and inspect new files that belong to the change.
