package com.parsejet.sql;

enum DmlClause {
    RETURNING(Dialect.POSTGRESQL_18, "RETURNING is only supported by PostgreSQL"),
    LIMIT(Dialect.MYSQL_8_4, "LIMIT is only supported by MySQL");

    private final Dialect supportedDialect;
    private final String rejectionReason;

    DmlClause(Dialect supportedDialect, String rejectionReason) {
        this.supportedDialect = supportedDialect;
        this.rejectionReason = rejectionReason;
    }

    boolean supports(Dialect dialect) {
        return dialect == supportedDialect;
    }

    String rejectionReason() {
        return rejectionReason;
    }
}
