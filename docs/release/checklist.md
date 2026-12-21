# v0.1.0 release checklist

Use this checklist for the release candidate. The release-candidate POM version
is `0.1.0`. Tagging, publication, pushing, and merging remain maintainer-gated.
Record commands, tool versions, commit, artifact hashes, and evidence links in
the release issue or artifact bundle.

## 1. Verify the clean checkout

Run from a clean checkout of the release-candidate commit:

```bash
mvn -B -ntp clean verify
```

The run must include:

- parser, AST, round-trip, precedence, and resource-safety tests
- SELECT and DML corpus equivalence tests
- `StrictCoreCoverageTableTest`
- dialect lexical and unsupported-boundary tests
- ANTLR4 and JavaCC test-only baselines
- Java 17 main, sources, and javadoc artifact builds

Record the Java version, Maven version, operating system, and build command.

## 2. Build release artifacts

```bash
VERSION=0.1.0
mvn -B -ntp clean package
```

Confirm these files exist under `target/`:

- `parsejet-${VERSION}.jar`
- `parsejet-${VERSION}-sources.jar`
- `parsejet-${VERSION}-javadoc.jar`

Do not publish snapshots as release artifacts.

## 3. Inspect packaging identity

Inspect the main JAR manifest:

```bash
unzip -p "target/parsejet-${VERSION}.jar" META-INF/MANIFEST.MF
```

Confirm:

- `Automatic-Module-Name` is `com.parsejet.sql`
- the implementation title, version, and vendor are present
- no generated test baseline classes are in the main JAR

Inspect the effective Maven metadata:

```bash
mvn -B -ntp help:effective-pom | sed -n '/<project>/,/<\\/project>/p'
```

Confirm the project URL, description, Apache-2.0 license, developer/project
identity, and SCM details are present.

## 4. Inspect dependencies

Show the runtime dependency graph:

```bash
mvn -B -ntp dependency:tree -Dscope=runtime
```

The graph must be empty: ParseJet's public v0.1.0 artifact has no required
runtime dependencies. JUnit, ANTLR4 runtime, and JMH remain test-scope-only.

Record the complete test dependency inventory:

```bash
mvn -B -ntp dependency:list -DincludeScope=test -DoutputFile=target/dependency-list.txt
cat target/dependency-list.txt
```

For each test dependency, confirm its artifact, version, scope, transitive
dependencies, license, and source are recorded. If the project defines an
approved dependency-vulnerability scanner, run it and retain its report; the
scanner report must cover the dependencies resolved for the release build.

Additionally inspect the main JAR's packaged classes:

```bash
jar tf "target/parsejet-${VERSION}.jar"
```

The JAR must contain only `com.parsejet` namespace production classes and
metadata. Test frameworks, baseline parsers, benchmark classes, and generated
baseline sources must not leak into the artifact.

## 5. Run corpus equivalence

Run the full offline verification suite and record its result. The SELECT and
DML corpus tests in `mvn clean verify` are the automated equivalence gate.

If a corpus is changed, update its documentation and rerun the suite. A release
candidate may not change a corpus without a fresh complete verification run.

## 6. Record formal JMH evidence

Run both official benchmark workflows once against the same release-candidate
commit:

```bash
bash scripts/run-select-jmh.sh
bash scripts/run-dml-jmh.sh
```

For each run, retain:

- the complete report
- raw JMH JSON
- corpus outcomes
- environment information: commit, JDK, Maven, operating system, CPU, and build
  command

Call-stack profiles may remain as GitHub Actions artifacts; do not commit them.

## 7. Review documentation

Review and validate:

- `README.md` quick start and scope summary
- `docs/reference/security.md` dialects, strict-core scope, errors, limits,
  thread
  safety, generation, and authorization boundary
- `docs/benchmarks/jmh/select.md`
- `docs/benchmarks/jmh/dml.md`
- `docs/adr/0001-strict-core-untrusted-sql-boundary.md`
- POM metadata and license notice

Check all relative links and commands rendered in the documentation.

## 8. Audit release metadata and source license

Confirm:

- `LICENSE` contains the complete Apache License, Version 2.0 text
- POM declares Apache-2.0 with the canonical license URL
- the project URL and SCM point to the ParseJet repository
- source and javadoc JARs build without warnings that indicate missing sources
- no credential, token, or local-only configuration is included in artifacts

## 9. Record artifact hashes

After a clean final build:

```bash
mvn -B -ntp clean package
VERSION=0.1.0
shasum -a 256 "target/parsejet-${VERSION}.jar" \
  "target/parsejet-${VERSION}-sources.jar" \
  "target/parsejet-${VERSION}-javadoc.jar"
```

Repeat the same clean package command and compare the two hash sets. They must
match for the documented toolchain. Record both runs with the documented JDK,
Maven, OS, build command, and commit.

## 10. Gate version, tag, push, publication, and merge

Maintainers must explicitly confirm each release action separately:

1. all earlier checklist items pass for the same commit
2. the release version is set in `pom.xml`
3. release notes reference the commit and evidence bundle
4. the tag name is `v0.1.0`
5. `tagging` may proceed only after maintainer confirmation
6. `pushing` the tag or release artifacts may proceed only after maintainer
   confirmation
7. `publication` may proceed only after maintainer confirmation
8. `merging` the release-candidate pull request may proceed only after
   maintainer confirmation

Do not delete or retag a published release without an explicit maintainer
decision. Publication to Maven Central itself is out of scope for v0.1.0.
