package az.mbm.wapper.provider;

import az.mbm.wapper.model.Op;
import az.mbm.wapper.model.Agg;
import az.mbm.wapper.query.LockClause;
import az.mbm.wapper.query.OrderByResolver;
import az.mbm.wapper.query.QueryContext;
import az.mbm.wapper.query.QueryContext.*;
import org.apache.ibatis.jdbc.SQL;
import az.mbm.wapper.core.SqlLogging;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * MyBatis Dynamic SQL Provider
 * SQL string-ini QueryContext-dən generasiya edir
 * Generates SQL string from QueryContext
 */
public class DynamicSqlProvider {

    @SuppressWarnings("unchecked")
    public static String buildSelectSql(Map<String, Object> context) {
        QueryContext query = (QueryContext) context.get("query");
        String sql = buildSelectQuery(query);
        SqlLogging.logSql("select", sql, (Map<String, Object>) context.get("params"));
        return sql;
    }

    /** MyBatisInsert / MyBatisUpdate artıq hazır SQL qurur; burada yalnız loglanır və qaytarılır */
    @SuppressWarnings("unchecked")
    public static String buildWriteSql(Map<String, Object> context) {
        String sql = (String) context.get("sql");
        SqlLogging.logSql(String.valueOf(context.get("kind")), sql, (Map<String, Object>) context.get("params"));
        return sql;
    }

    @SuppressWarnings("unchecked")
    public static String buildCountSql(Map<String, Object> context) {
        QueryContext query = (QueryContext) context.get("query");
        String sql = buildCountQuery(query);
        SqlLogging.logSql("count", sql, (Map<String, Object>) context.get("params"));
        return sql;
    }

    private static String buildSelectQuery(QueryContext query) {
        StringBuilder sql = new StringBuilder();

        sql.append("SELECT ");

        if (query.isDistinct()) {
            sql.append("DISTINCT ");
        }

        // Build SELECT clause (plain columns + aggregate columns)
        List<String> selectParts = new ArrayList<>(query.getSelectColumns());
        for (AggregateColumn agg : query.getAggregates()) {
            selectParts.add(buildAggregateExpression(agg) + " AS " + quoteAlias(agg.getAlias()));
        }
        if (selectParts.isEmpty()) {
            sql.append("*");
        } else {
            sql.append(String.join(", ", selectParts));
        }

        // Build FROM clause
        sql.append(" FROM ").append(query.getFromTable());
        if (query.getFromAlias() != null) {
            sql.append(" ").append(query.getFromAlias());
        }

        // Build JOIN clauses
        for (JoinClause join : query.getJoins()) {
            sql.append(" ").append(join.getType().getSql()).append(" ").append(join.getTable());
            if (join.getAlias() != null) {
                sql.append(" ").append(join.getAlias());
            }

            // Build ON conditions
            for (int i = 0; i < join.getOnConditions().size(); i++) {
                OnCondition cond = join.getOnConditions().get(i);
                if (i == 0) {
                    sql.append(" ON ");
                } else {
                    sql.append(" AND ");
                }

                if (cond.isColumnToColumn()) {
                    sql.append(cond.getLeftColumn()).append(" = ").append(cond.getRightColumn());
                } else if (cond.isNullCheck()) {
                    sql.append(cond.getLeftColumn()).append(" ").append(cond.getOperator().getOperator());
                } else {
                    sql.append(cond.getLeftColumn()).append(" ").append(cond.getOperator().getOperator())
                       .append(" ").append(cond.getRightValue());
                }
            }
        }

        // Build WHERE clause
        if (!query.getFilters().isEmpty()) {
            sql.append(" WHERE ");
            buildFilterClause(sql, query.getFilters());
        }

        // Build GROUP BY clause
        if (!query.getGroupByColumns().isEmpty()) {
            sql.append(" GROUP BY ").append(String.join(", ", query.getGroupByColumns()));
        }

        // Build HAVING clause
        if (!query.getHavingFilters().isEmpty()) {
            sql.append(" HAVING ");
            buildHavingClause(sql, query.getHavingFilters());
        }

        // Build ORDER BY clause (explicit, aggregate, frontend-dən gələn, default)
        List<String> orderParts = OrderByResolver.resolve(query);
        if (!orderParts.isEmpty()) {
            sql.append(" ORDER BY ").append(String.join(", ", orderParts));
        }

        // Build LIMIT and OFFSET for pagination
        if (query.getLimitParamKey() != null && query.getOffsetParamKey() != null) {
            sql.append(" LIMIT #{params.").append(query.getLimitParamKey()).append("}");
            sql.append(" OFFSET #{params.").append(query.getOffsetParamKey()).append("}");
        }

        // Pessimistic kilid (COUNT konteksti kilid daşımır)
        sql.append(LockClause.render(query));

        return applyTableAliases(sql.toString(), query);
    }

    private static String buildCountQuery(QueryContext query) {
        if (!query.getGroupByColumns().isEmpty() || !query.getJoins().isEmpty() || query.isDistinct()) {
            // For GROUP BY, JOIN or DISTINCT, use subquery
            String baseQuery = buildSelectQuery(query);
            return "SELECT COUNT(*) FROM (" + baseQuery + ") AS _count";
        } else {
            // Simple count
            StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ");
            sql.append(query.getFromTable());
            if (query.getFromAlias() != null) {
                sql.append(" ").append(query.getFromAlias());
            }

            // Add WHERE clause if exists
            if (!query.getFilters().isEmpty()) {
                sql.append(" WHERE ");
                buildFilterClause(sql, query.getFilters());
            }

            return applyTableAliases(sql.toString(), query);
        }
    }

    /**
     * Filtrlər AND ilə birləşir. Eyni OR qrupundakılar (orFilter) mötərizə içində OR ilə birləşir;
     * qrup ilk filtrinin yerində durur: a AND (b OR c) AND d
     */
    private static void buildFilterClause(StringBuilder sql, List<FilterClause> filters) {
        Map<Object, List<String>> parts = new LinkedHashMap<>();
        for (FilterClause filter : filters) {
            Object key = filter.getOrGroup() == null ? new Object() : "group:" + filter.getOrGroup();
            parts.computeIfAbsent(key, k -> new ArrayList<>()).add(renderFilter(filter));
        }
        List<String> conditions = new ArrayList<>();
        for (List<String> group : parts.values()) {
            conditions.add(group.size() == 1 ? group.get(0) : "(" + String.join(" OR ", group) + ")");
        }
        sql.append(String.join(" AND ", conditions));
    }

    private static String renderFilter(FilterClause filter) {
        if (filter.isNullCheck() || filter.getValue() == null) {
            return filter.getColumn() + " " + filter.getOperator().getOperator();
        }
        return filter.getColumn() + " " + filter.getOperator().getOperator() + " " + filter.getValue();
    }

    /**
     * Cədvəl adı ilə yazılmış sütunları (cash_flow.id) alias-a çevirir (t.id),
     * əgər həmin cədvələ from()/join()-də alias verilibsə. Alias verilməyibsə SQL olduğu kimi qalır.
     * Eyni cədvəl bir neçə dəfə istifadə olunubsa (self-join), "cash_flow.x" həmişə cədvəlin İLK
     * istifadəsinə aiddir (from, sonra join-lər sırası ilə). İlk istifadə alias-sızdırsa, heç nə çevrilmir.
     * Digər istifadələr üçün alias ilə yazın: "t2." + CashFlow.Col.ID və ya MyBatisQuery.col("t2", CashFlow.ID).
     */
    static String applyTableAliases(String sql, QueryContext query) {
        // cədvəl -> ilk istifadəsinin alias-ı (alias-sızdırsa null)
        Map<String, String> firstUse = new LinkedHashMap<>();
        firstUse.put(query.getFromTable(), query.getFromAlias());
        for (JoinClause join : query.getJoins()) {
            if (!firstUse.containsKey(join.getTable())) {
                firstUse.put(join.getTable(), join.getAlias());
            }
        }
        Map<String, String> aliases = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : firstUse.entrySet()) {
            if (e.getKey() != null && e.getValue() != null && !e.getValue().equals(e.getKey())) {
                aliases.put(e.getKey(), e.getValue());
            }
        }
        for (Map.Entry<String, String> e : aliases.entrySet()) {
            // "cash_flow." -> "t." ; "x.cash_flow." və ya "my_cash_flow." kimi hissələrə toxunmur
            Pattern p = Pattern.compile("(?<![\\w.\"])" + Pattern.quote(e.getKey()) + "\\.(?=[\\w\"])");
            sql = p.matcher(sql).replaceAll(Matcher.quoteReplacement(e.getValue() + "."));
        }
        return sql;
    }

    private static String buildAggregateExpression(AggregateColumn agg) {
        String expr = agg.getFunction().getFunction() + "(" + agg.getColumn() + ")";
        if (agg.getRoundScale() != null) {
            expr = "ROUND(" + expr + ", " + agg.getRoundScale() + ")";
        }
        return expr;
    }

    /**
     * Alias-ı dırnaq içinə alır ki, Postgres onu kiçik hərfə çevirməsin (totalPrice -> totalprice).
     */
    private static String quoteAlias(String alias) {
        if (alias == null || alias.startsWith("\"")) {
            return alias;
        }
        return "\"" + alias + "\"";
    }

    private static void buildHavingClause(StringBuilder sql, List<FilterClause> filters) {
        for (int i = 0; i < filters.size(); i++) {
            if (i > 0) {
                sql.append(" AND ");
            }

            FilterClause filter = filters.get(i);
            if (filter.isNullCheck()) {
                sql.append(filter.getColumn()).append(" ").append(filter.getOperator().getOperator());
            } else {
                sql.append(filter.getColumn()).append(" ").append(filter.getOperator().getOperator())
                   .append(" ").append(filter.getValue());
            }
        }
    }
}
