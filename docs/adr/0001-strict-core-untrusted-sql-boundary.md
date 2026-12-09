# Strict core untrusted SQL boundary

ParseJet's first public release parses only `SELECT`, `WITH ... SELECT`, `INSERT`, `UPDATE`, and `DELETE` into full ASTs. It rejects recognized DDL, transaction-control, session-control, privilege, utility, and copy statement families with structured, positioned unsupported-statement results instead of adding a broad statement classifier.

This keeps the first API small and its guarantees verifiable. ParseJet validates syntax and provides structure for caller policy; it does not decide whether a statement is authorized or safe for a database account. A broad classifier or two-layer classification API can be added later without changing the strict-core result model.
