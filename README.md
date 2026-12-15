# ParseJet
A high-performance multi-dialect SQL parser for the JVM

ParseJet provides a bounded, untrusted-SQL boundary for PostgreSQL 18 and
MySQL 8.4. It parses strict-core statements into typed Java ASTs and reports
stable, positioned failures for syntax, resource limits, unsupported statements,
and unsupported dialect constructs.

ParseJet validates syntax only. It does not authorize statements, enforce data
access policy, or decide whether SQL is safe to execute.

## Quick start

```java
var parser = SqlParser.postgreSql18();
var options = ParseOptions.builder().build();
var result = parser.parseSingle("SELECT id FROM account WHERE id = 1", options);

switch (result) {
    case Ast ast -> System.out.println(SqlGenerator.generate(ast));
    case ParseError error -> System.out.printf(
            "%s at offset %d%n", error.kind(), error.offset());
}
```

`SqlParser.parseAll` accepts a bounded multi-statement batch without splitting
the input on semicolons. Semicolons inside strings, quoted identifiers,
comments, and dialect-specific lexical forms remain statement content.

## Supported scope

- PostgreSQL 18 and MySQL 8.4
- `SELECT`, `WITH ... SELECT`, `INSERT`, `UPDATE`, and `DELETE`
- Resource limits for input length, nesting depth, and statement count
- Stable source positions and structured generation results

Read [the security boundary guide](docs/reference/security.md) before handling
untrusted input. See [the release checklist](docs/release/checklist.md) for
artifact, benchmark, and publication checks.

## License

ParseJet is available under the [Apache License 2.0](LICENSE).
