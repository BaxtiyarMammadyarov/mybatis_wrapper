package az.mbm.wapper.core;

import az.mbm.wapper.model.Op;
import az.mbm.wapper.model.Agg;
import az.mbm.wapper.model.MathOp;
import az.mbm.wapper.query.QueryContext;
import az.mbm.wapper.query.QueryContext.JoinClause;
import az.mbm.wapper.query.QueryContext.FilterClause;
import az.mbm.wapper.query.QueryContext.AggregateColumn;
import az.mbm.wapper.query.QueryContext.OrderByColumn;
import az.mbm.wapper.provider.DynamicSqlProvider;
import az.mbm.wapper.mapper.GenericMyBatisMapper;
import org.apache.ibatis.session.SqlSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * MyBatis Fluent Query Builder
 * Zəncirvari (fluent) API ilə SQL sorğuları quran əsas sinif
 */
public class MyBatisQuery {
    private static final Logger logger = LoggerFactory.getLogger(MyBatisQuery.class);

    private QueryContext context;
    private JoinBuilder currentJoinBuilder;

    private MyBatisQuery(String tableName, String alias) {
        this.context = new QueryContext();
        this.context.setFromTable(tableName);
        this.context.setFromAlias(alias);
    }

    /**
     * Giriş nöqtəsi - Sorğuya başlamaq üçün
     * Entry point - To start a query
     */
    public static MyBatisQuery from(String tableName, String alias) {
        return new MyBatisQuery(tableName, alias);
    }

    public static MyBatisQuery from(String tableName) {
        return new MyBatisQuery(tableName, null);
    }

    // ============ SELECT Methods ============

    public MyBatisQuery select(String... columns) {
        for (String col : columns) {
            context.getSelectColumns().add(col);
        }
        return this;
    }

    public MyBatisQuery selectAs(String column, String alias) {
        context.getSelectColumns().add(column + " AS " + alias);
        return this;
    }

    public MyBatisQuery selectRound(String column, Integer scale, String alias) {
        context.getSelectColumns().add("ROUND(" + column + ", " + scale + ") AS " + alias);
        return this;
    }

    public MyBatisQuery concat(String alias, String separator, String... columns) {
        StringBuilder sb = new StringBuilder("CONCAT(");
        for (int i = 0; i < columns.length; i++) {
            if (i > 0) {
                sb.append(", '").append(separator).append("'");
            }
            sb.append(", ").append(columns[i]);
        }
        sb.append(") AS ").append(alias);
        context.getSelectColumns().add(sb.toString());
        return this;
    }

    public MyBatisQuery coalesce(String alias, String defaultValue, String... columns) {
        StringBuilder sb = new StringBuilder("COALESCE(");
        for (int i = 0; i < columns.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(columns[i]);
        }
        sb.append(", '").append(defaultValue).append("') AS ").append(alias);
        context.getSelectColumns().add(sb.toString());
        return this;
    }

    public MyBatisQuery computedColumn(String alias, String table, MathOp op,
                                       String col1, String table2, String col2) {
        String computation = "(" + table + "." + col1 + " " + op.getOperator() + " " + table2 + "." + col2 + ")";
        context.getSelectColumns().add(computation + " AS " + alias);
        return this;
    }

    public MyBatisQuery caseWhen(String alias, Op operator, String value, String trueValue, String falseValue, String columnAlias) {
        String caseStmt = "CASE WHEN " + alias + " " + operator.getOperator() + " '" + value + "' THEN '" +
                          trueValue + "' ELSE '" + falseValue + "' END AS " + columnAlias;
        context.getSelectColumns().add(caseStmt);
        return this;
    }

    public MyBatisQuery distinct() {
        context.setDistinct(true);
        return this;
    }

    // ============ JOIN Methods ============

    public JoinBuilder leftJoin(String table, String alias) {
        currentJoinBuilder = new JoinBuilder(this, JoinClause.JoinType.LEFT, table, alias);
        return currentJoinBuilder;
    }

    public JoinBuilder innerJoin(String table, String alias) {
        currentJoinBuilder = new JoinBuilder(this, JoinClause.JoinType.INNER, table, alias);
        return currentJoinBuilder;
    }

    public JoinBuilder rightJoin(String table, String alias) {
        currentJoinBuilder = new JoinBuilder(this, JoinClause.JoinType.RIGHT, table, alias);
        return currentJoinBuilder;
    }

    public JoinBuilder fullJoin(String table, String alias) {
        currentJoinBuilder = new JoinBuilder(this, JoinClause.JoinType.FULL, table, alias);
        return currentJoinBuilder;
    }

    // ============ WHERE / FILTER Methods ============

    public MyBatisQuery filter(String column, Op operator, Object value) {
        if (value == null || "".equals(value)) {
            return this; // Skip null/empty filters
        }
        String paramKey = context.addParameter(value);
        context.getFilters().add(new FilterClause(column, operator, "#{params." + paramKey + "}"));
        return this;
    }

    public MyBatisQuery filter(String column, Op operator) {
        context.getFilters().add(new FilterClause(column, operator, null));
        return this;
    }

    public MyBatisQuery orFilter(String group, String column, Op operator, Object value) {
        if (value == null || "".equals(value)) {
            return this;
        }
        String paramKey = context.addParameter(value);
        context.getFilters().add(new FilterClause(group, column, operator, "#{params." + paramKey + "}"));
        return this;
    }

    public MyBatisQuery globalFilter(Map<String, Object> filters) {
        for (Map.Entry<String, Object> entry : filters.entrySet()) {
            filter(entry.getKey(), Op.EQUAL, entry.getValue());
        }
        return this;
    }

    // ============ GROUP BY & AGGREGATE Methods ============

    public MyBatisQuery groupBy(String... columns) {
        for (String col : columns) {
            context.getGroupByColumns().add(col);
        }
        return this;
    }

    public MyBatisQuery agg(Agg function, String column, String alias, Integer roundScale, String orderDirection) {
        context.getAggregates().add(new AggregateColumn(function, column, alias, roundScale, orderDirection));
        return this;
    }

    public MyBatisQuery agg(Agg function, String column, String alias) {
        context.getAggregates().add(new AggregateColumn(function, column, alias, null, null));
        return this;
    }

    public MyBatisQuery havingFilter(String alias, Op operator, Object value) {
        String paramKey = context.addParameter(value);
        context.getHavingFilters().add(new FilterClause(alias, operator, "#{params." + paramKey + "}"));
        return this;
    }

    // ============ ORDER BY Methods ============

    public MyBatisQuery orderBy(String column, String direction) {
        context.getOrderByColumns().add(new OrderByColumn(column, direction));
        return this;
    }

    public MyBatisQuery orderBy(String orderString) {
        // Parse "col1 asc, col2 desc" style input
        String[] parts = orderString.split(",");
        for (String part : parts) {
            String[] subParts = part.trim().split("\\s+");
            if (subParts.length >= 2) {
                context.getOrderByColumns().add(new OrderByColumn(subParts[0], subParts[1]));
            }
        }
        return this;
    }

    // ============ Pagination Methods ============

    public MyBatisQuery page(Integer pageNumber, Integer pageSize) {
        context.setPageNumber(pageNumber);
        context.setPageSize(pageSize);
        context.addParameter(pageSize); // limit
        context.addParameter(pageNumber * pageSize); // offset
        return this;
    }

    public MyBatisQuery withCount() {
        context.setWithCount(true);
        return this;
    }

    public MyBatisQuery skipCount() {
        context.setSkipCount(true);
        return this;
    }

    public MyBatisQuery onlyCount() {
        context.setOnlyCount(true);
        return this;
    }

    // ============ Execute Methods ============

    public SelectTable execute(SqlSession session) {
        logger.debug("Executing query with context: {}", context);

        GenericMyBatisMapper mapper = session.getMapper(GenericMyBatisMapper.class);

        List<Map<String, Object>> resultList = new ArrayList<>();
        Integer totalCount = 0;

        // Execute data query
        if (!context.isOnlyCount()) {
            resultList = mapper.selectDynamic(createContext());
        }

        // Execute count query if needed
        if (context.isWithCount() && !context.isSkipCount()) {
            totalCount = mapper.countDynamic(createCountContext());
        }

        SelectTable result = new SelectTable(resultList, totalCount);
        logger.debug("Query result: {}", result);

        return result;
    }

    private Map<String, Object> createContext() {
        Map<String, Object> ctx = new HashMap<>();
        ctx.put("query", context);
        ctx.put("params", new HashMap<>(context.getParameters()));
        return ctx;
    }

    private Map<String, Object> createCountContext() {
        Map<String, Object> ctx = new HashMap<>();

        // Create a separate context for counting
        QueryContext countContext = new QueryContext();
        countContext.setFromTable(context.getFromTable());
        countContext.setFromAlias(context.getFromAlias());
        countContext.getJoins().addAll(context.getJoins());
        countContext.getFilters().addAll(context.getFilters());
        countContext.getGroupByColumns().addAll(context.getGroupByColumns());
        countContext.setParameters(context.getParameters());

        ctx.put("query", countContext);
        ctx.put("params", new HashMap<>(context.getParameters()));
        ctx.put("isCount", true);
        return ctx;
    }

    public QueryContext getContext() {
        return context;
    }

    // ============ JOIN Builder Inner Class ============

    public class JoinBuilder {
        private MyBatisQuery parent;
        private JoinClause joinClause;

        public JoinBuilder(MyBatisQuery parent, JoinClause.JoinType type, String table, String alias) {
            this.parent = parent;
            this.joinClause = new JoinClause(type, table, alias);
        }

        public JoinBuilder on(String leftColumn, String rightColumn) {
            joinClause.addOnCondition(new QueryContext.OnCondition(leftColumn, rightColumn));
            return this;
        }

        public JoinBuilder on(String leftColumn, Op operator, Object value) {
            joinClause.addOnCondition(new QueryContext.OnCondition(leftColumn, operator, value));
            return this;
        }

        public JoinBuilder andOn(String leftColumn, String rightColumn) {
            joinClause.addOnCondition(new QueryContext.OnCondition(leftColumn, rightColumn));
            return this;
        }

        public JoinBuilder andOn(String leftColumn, Op operator, Object value) {
            joinClause.addOnCondition(new QueryContext.OnCondition(leftColumn, operator, value));
            return this;
        }

        public JoinBuilder andOnIsNotNull(String column) {
            joinClause.addOnCondition(new QueryContext.OnCondition(column, Op.IS_NOT_NULL, null));
            return this;
        }

        public JoinBuilder andOnIsNull(String column) {
            joinClause.addOnCondition(new QueryContext.OnCondition(column, Op.IS_NULL, null));
            return this;
        }

        public MyBatisQuery done() {
            parent.context.getJoins().add(joinClause);
            return parent;
        }
    }
}
