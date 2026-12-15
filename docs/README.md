# ParseJet documentation

This directory separates durable guides, reference material, specifications,
benchmarks, and release evidence. Agent workflow rules remain under
[`agents/`](agents/) and architecture decisions remain under [`adr/`](adr/).

## Start here

- [Security boundary guide](reference/security.md): strict-core scope, limits,
  thread safety, and caller responsibilities.
- [Expression precedence](reference/expression-precedence.md): precedence and
  grouping rules for parser and generator behavior.
- [DML coverage](reference/dml-coverage.md): current DML statement families and
  unsupported boundaries.

## Specifications and decisions

- Parser requirements, dialect scope, and acceptance criteria live in
  [`superpowers/specs/`](superpowers/specs/).
- Architecture decisions live in [`adr/`](adr/).
- Agent operating instructions live in [`agents/`](agents/).

## Benchmarks

Benchmark corpora, method guides, baseline notes, and durable formal runs live
under [`benchmarks/`](benchmarks/). Start with
[the benchmark layout](benchmarks/README.md).

## Releases

- [Release checklist](release/checklist.md): verification, artifact, benchmark,
  documentation, and publication gates.
- [v0.1.0 evidence](release/v0.1.0/evidence.md): the completed release-candidate
  verification record.
