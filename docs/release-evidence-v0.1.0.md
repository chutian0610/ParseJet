# ParseJet v0.1.0 release-candidate evidence

This record supports the `v0.1.0` release candidate. It does not publish,
tag, or create a release. Those steps remain gated on maintainer confirmation.

## Candidate identity

| Item | Value |
| --- | --- |
| Candidate commit | `721449eee0e2552c4621288c3593829c66754571` |
| Version | `0.1.0` |
| Artifact identity | `com.parsejet:parsejet` |
| Automatic module name | `com.parsejet.sql` |

The candidate POM is version `0.1.0`. The evidence-document commit can add
Markdown files without changing the JAR bytecode; the artifact hashes below are
from a clean package build at the candidate commit.

## Formal benchmark runs

Both runs used the same candidate commit and completed successfully:

| Suite | Result | Evidence |
| --- | --- | --- |
| SELECT JMH | success | [`select`](docs/benchmarks/jmh/v0.1.0/select/README.md) |
| DML JMH | success | [`dml`](docs/benchmarks/jmh/v0.1.0/dml/README.md) |

Each evidence directory contains the generated report, environment record,
raw JMH JSON, and corpus outcomes. Parser call-stack profiles and per-step logs
remain in the linked GitHub Actions artifacts and are not committed.

The SELECT workflow verified 8 successful samples and 4 rejection samples for
each parser path. The DML workflow verified 9 successful samples and 3 rejection
samples for each parser path.

## Verification and coverage

Local offline verification passed:

```bash
mvn -o clean verify
```

- Tests executed: 298
- Failures: 0
- Errors: 0

`StrictCoreCoverageTableTest` executes the supported strict-core table for both
dialects: `SELECT`, `WITH ... SELECT`, `INSERT`, `UPDATE`, and `DELETE`.

## Artifact build and inspection

Local artifact build used:

```bash
mvn -B -ntp clean package
```

Toolchain:

| Item | Value |
| --- | --- |
| JDK | Temurin 17.0.21+9 |
| Maven | 3.6.3 |
| OS | macOS, Apple silicon (`aarch64`) |
| Build command | `mvn -B -ntp clean package` |

Artifact hashes:

| Artifact | SHA-256 |
| --- | --- |
| `parsejet-0.1.0.jar` | `39d72886c9d2fa96d5546409e4f742a1f895301a3c4d56a2cacd31aee72b4d46` |
| `parsejet-0.1.0-sources.jar` | `24128fe5cab0f03f0d998bc07ac1cde55a605a3cd063fe5f929202d3ef6673d1` |
| `parsejet-0.1.0-javadoc.jar` | `b1bbe1e4fc9aff380e0d9a0df89dc2ca513f8aeb9f0bb558553cdffa72761b66` |

Inspection confirmed:

- manifest `Automatic-Module-Name` is `com.parsejet.sql`
- implementation title, vendor, and version are present
- the runtime dependency graph contains only the root artifact
- the main JAR has no ANTLR4, JavaCC, JUnit, or JMH classes
- main, sources, and javadoc artifacts build successfully

## Release gates

All release-candidate evidence is present. The following remain maintainer
decisions and were **not** performed:

- set a release tag at `v0.1.0`
- create a GitHub release
- publish artifacts
