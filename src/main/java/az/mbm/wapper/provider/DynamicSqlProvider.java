package az.mbm.wapper.provider;

import az.mbm.wapper.model.Op;
import az.mbm.wapper.model.Agg;
import az.mbm.wapper.query.QueryContext;
import az.mbm.wapper.query.QueryContext.*;
import org.apache.ibatis.jdbc.SQL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

/**
 * MyBatis Dynamic SQL Provider
 * SQL string-ini QueryContext-dən generasiya edir
 * Generates SQL string from QueryContext
 */
public class DynamicSqlProvider {
    private static final Logger logger = LoggerFactory.getLogger(DynamicSqlProvider.class);

    public static String buildSelectSql(Map<String, Object> context) {
        QueryContext query = (QueryContext) context.get("query");
        return buildSelectQuery(query);
    }

    public static String buildCountSql(Map<String, Object> context) {
        QueryContext query = (QueryContext) context.get("query");
        return buildCountQuery(query);
    }

    private static String buildSelectQuery(QueryContext query) {
        StringBuilder sql = new StringBuilder();

        sql.append("SELECT ");

        if (query.isDistinct()) {
            sql.append("DISTINCT ");
        }

        // Build SELECT clause
        if (query.getSelectColumns().isEmpty()) {
            sql.append("*");
        } else {
            sql.append(String.join(", ", query.getSelectColumns()));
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

        // Build ORDER BY clause
        if (!query.getOrderByColumns().isEmpty()) {
            sql.append(" ORDER BY ");
            for (int i = 0; i < query.getOrderByColumns().size(); i++) {
                if (i > 0) sql.append(", ");
                OrderByColumn col = query.getOrderByColumns().get(i);
                sql.append(col.getColumn()).append(" ").append(col.getDirection());
            }
        }

        // Build LIMIT and OFFSET for pagination
        if (query.getPageNumber() != null && query.getPageSize() != null) {
            sql.append(" LIMIT #{params.p").append(query.getParameterCounter() - 2).append("}");
            sql.append(" OFFSET #{params.p").append(query.getParameterCounter() - 1).append("}");
        }

        logger.debug("Generated SELECT SQL: {}", sql);
        return sql.toString();
    }

    private static String buildCountQuery(QueryContext query) {
        if (!query.getGroupByColumns().isEmpty() || !query.getJoins().isEmpty()) {
            // For GROUP BY or JOIN, use subquery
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

            logger.debug("Generated COUNT SQL: {}", sql);
            return sql.toString();
        }
    }

    private static void buildFilterClause(StringBuilder sql, List<FilterClause> filters) {
        for (int i = 0; i < filters.size(); i++) {
            if (i > 0) {
                FilterClause prev = filters.get(i - 1);
                FilterClause curr = filters.get(i);
                // If current has orGroup and it's different, use OR; otherwise use AND
                if (curr.getOrGroup() != null && !curr.getOrGroup().equals(prev.getOrGroup())) {
                    sql.append(" OR ");
                } else {
                    sql.append(" AND ");
                }
            }

            FilterClause filter = filters.get(i);

            if (filter.isNullCheck()) {
                sql.append(filter.getColumn()).append(" ").append(filter.getOperator().getOperator());
            } else if (Op.IN == filter.getOperator() || Op.NOT_IN == filter.getOperator()) {
                sql.append(filter.getColumn()).append(" ").append(filter.getOperator().getOperator())
                   .append(" ").append(filter.getValue());
            } else {
                sql.append(filter.getColumn()).append(" ").append(filter.getOperator().getOperator())
                   .append(" ").append(filter.getValue());
            }
        }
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
