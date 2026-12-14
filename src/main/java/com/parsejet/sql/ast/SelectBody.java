package com.parsejet.sql.ast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class SelectBody extends QueryBody {
    private final List<SelectItem> items = new ArrayList<>();
    private final boolean distinct;
    private Relation from;
    private Expression where;
    private final List<Expression> groupBy = new ArrayList<>();
    private Expression having;
    private final Map<String, WindowSpecification> windows = new LinkedHashMap<>();
    private final List<Cte> ctes = new ArrayList<>();

    public static SelectBody of(boolean distinct) {
        return new SelectBody(distinct);
    }

    SelectBody(boolean distinct) {
        this.distinct = distinct;
    }

    public boolean distinct() {
        return distinct;
    }

    public List<SelectItem> items() {
        return items;
    }

    public Optional<Relation> from() {
        return Optional.ofNullable(from);
    }

    public Optional<Expression> where() {
        return Optional.ofNullable(where);
    }

    public List<Expression> groupBy() {
        return groupBy;
    }

    public Optional<Expression> having() {
        return Optional.ofNullable(having);
    }

    public Map<String, WindowSpecification> windows() {
        return windows;
    }

    public List<Cte> ctes() {
        return ctes;
    }


    public void from(Relation from) {
        this.from = from;
    }

    public void where(Expression where) {
        this.where = where;
    }

    public void having(Expression having) {
        this.having = having;
    }

    @Override
    public String generate() {
        StringBuilder sql = new StringBuilder();
        if (!ctes.isEmpty()) {
            sql.append("WITH ").append(SqlText.joinMap(ctes)).append(" ");
        }
        sql.append("SELECT ");
        if (distinct) {
            sql.append("DISTINCT ");
        }
        sql.append(String.join(", ", items.stream().map(SelectItem::generate).toList()));
        if (from != null) {
            sql.append(" FROM ").append(from.generate());
        }
        if (where != null) {
            sql.append(" WHERE ").append(where.generate());
        }
        if (!groupBy.isEmpty()) {
            sql.append(" GROUP BY ").append(Expression.join(groupBy));
        }
        if (having != null) {
            sql.append(" HAVING ").append(having.generate());
        }
        if (!windows.isEmpty()) {
            sql.append(" WINDOW ").append(SqlText.joinMap(windows));
        }
        return sql.toString();
    }

    private static void require(Object value, String name) {
        AstRequirements.required(value, name);
    }
}
