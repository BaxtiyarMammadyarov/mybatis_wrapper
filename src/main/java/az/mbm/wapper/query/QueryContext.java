package az.mbm.wapper.query;

import az.mbm.wapper.model.Op;
import az.mbm.wapper.model.Agg;
import az.mbm.wapper.model.LockMode;
import az.mbm.wapper.model.LockWait;
import java.util.*;

/**
 * Sorğu Konteksti - SQL quruluşunun AST modeli
 * Query Context - AST model of SQL structure
 */
public class QueryContext {
    private String fromTable;
    private String fromAlias;
    private List<String> selectColumns = new ArrayList<>();
    private List<JoinClause> joins = new ArrayList<>();
    private List<FilterClause> filters = new ArrayList<>();
    private List<String> groupByColumns = new ArrayList<>();
    private List<AggregateColumn> aggregates = new ArrayList<>();
    private List<FilterClause> havingFilters = new ArrayList<>();
    private List<OrderByColumn> orderByColumns = new ArrayList<>();
    private List<Map<String, String>> requestedOrders = new ArrayList<>();
    private List<OrderByColumn> defaultOrders = new ArrayList<>();
    // Pessimistic kilid: SELECT ... FOR UPDATE [OF ...] [NOWAIT | SKIP LOCKED]
    private LockMode lockMode;
    private LockWait lockWait = LockWait.WAIT;
    private List<String> lockOf = new ArrayList<>();
    private Integer pageNumber;
    private Integer pageSize;
    private String limitParamKey;
    private String offsetParamKey;
    private boolean distinct = false;
    private boolean withCount = false;
    private boolean skipCount = false;
    private boolean onlyCount = false;
    private Map<String, Object> parameters = new LinkedHashMap<>();
    private int parameterCounter = 0;

    // Getters and Setters
    public String getFromTable() {
        return fromTable;
    }

    public void setFromTable(String fromTable) {
        this.fromTable = fromTable;
    }

    public String getFromAlias() {
        return fromAlias;
    }

    public void setFromAlias(String fromAlias) {
        this.fromAlias = fromAlias;
    }

    public List<String> getSelectColumns() {
        return selectColumns;
    }

    public List<JoinClause> getJoins() {
        return joins;
    }

    public List<FilterClause> getFilters() {
        return filters;
    }

    public List<String> getGroupByColumns() {
        return groupByColumns;
    }

    public List<AggregateColumn> getAggregates() {
        return aggregates;
    }

    public List<FilterClause> getHavingFilters() {
        return havingFilters;
    }

    public List<OrderByColumn> getOrderByColumns() {
        return orderByColumns;
    }

    /** Frontend-dən gələn sıralama: [{"productName": "asc"}] */
    public List<Map<String, String>> getRequestedOrders() {
        return requestedOrders;
    }

    /** Heç bir sıralama verilmədikdə istifadə olunur */
    public List<OrderByColumn> getDefaultOrders() {
        return defaultOrders;
    }

    public Integer getPageNumber() {
        return pageNumber;
    }

    public void setPageNumber(Integer pageNumber) {
        this.pageNumber = pageNumber;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    public String getLimitParamKey() {
        return limitParamKey;
    }

    public void setLimitParamKey(String limitParamKey) {
        this.limitParamKey = limitParamKey;
    }

    public String getOffsetParamKey() {
        return offsetParamKey;
    }

    public void setOffsetParamKey(String offsetParamKey) {
        this.offsetParamKey = offsetParamKey;
    }

    public boolean isDistinct() {
        return distinct;
    }

    public void setDistinct(boolean distinct) {
        this.distinct = distinct;
    }

    public boolean isWithCount() {
        return withCount;
    }

    public void setWithCount(boolean withCount) {
        this.withCount = withCount;
    }

    public boolean isSkipCount() {
        return skipCount;
    }

    public void setSkipCount(boolean skipCount) {
        this.skipCount = skipCount;
    }

    public boolean isOnlyCount() {
        return onlyCount;
    }

    public void setOnlyCount(boolean onlyCount) {
        this.onlyCount = onlyCount;
    }

    public Map<String, Object> getParameters() {
        return parameters;
    }

    public String addParameter(Object value) {
        String paramKey = "p" + (parameterCounter++);
        parameters.put(paramKey, value);
        return paramKey;
    }

    public int getParameterCounter() {
        return parameterCounter;
    }

    public void setParameters(Map<String, Object> parameters) {
        this.parameters = parameters;
    }

    // Nested classes for different components
    public LockMode getLockMode() {
        return lockMode;
    }

    public void setLockMode(LockMode lockMode) {
        this.lockMode = lockMode;
    }

    public LockWait getLockWait() {
        return lockWait;
    }

    public void setLockWait(LockWait lockWait) {
        this.lockWait = lockWait;
    }

    public List<String> getLockOf() {
        return lockOf;
    }

    public static class JoinClause {
        public enum JoinType {
            INNER("INNER JOIN"),
            LEFT("LEFT JOIN"),
            RIGHT("RIGHT JOIN"),
            FULL("FULL OUTER JOIN");

            private final String sql;

            JoinType(String sql) {
                this.sql = sql;
            }

            public String getSql() {
                return sql;
            }
        }

        private JoinType type;
        private String table;
        private String alias;
        private List<OnCondition> onConditions = new ArrayList<>();

        public JoinClause(JoinType type, String table, String alias) {
            this.type = type;
            this.table = table;
            this.alias = alias;
        }

        // Getters and Setters
        public JoinType getType() {
            return type;
        }

        public String getTable() {
            return table;
        }

        public String getAlias() {
            return alias;
        }

        public List<OnCondition> getOnConditions() {
            return onConditions;
        }

        public void addOnCondition(OnCondition condition) {
            onConditions.add(condition);
        }
    }

    public static class OnCondition {
        private String leftColumn;
        private Op operator;
        private Object rightValue;
        private String rightColumn;
        private boolean isColumnToColumn;
        private boolean isNullCheck;

        public OnCondition(String leftColumn, String rightColumn) {
            this.leftColumn = leftColumn;
            this.rightColumn = rightColumn;
            this.isColumnToColumn = true;
        }

        public OnCondition(String leftColumn, Op operator, Object rightValue) {
            this.leftColumn = leftColumn;
            this.operator = operator;
            this.rightValue = rightValue;
            this.isColumnToColumn = false;
            this.isNullCheck = (operator == Op.IS_NULL || operator == Op.IS_NOT_NULL);
        }

        // Getters
        public String getLeftColumn() {
            return leftColumn;
        }

        public Op getOperator() {
            return operator;
        }

        public Object getRightValue() {
            return rightValue;
        }

        public String getRightColumn() {
            return rightColumn;
        }

        public boolean isColumnToColumn() {
            return isColumnToColumn;
        }

        public boolean isNullCheck() {
            return isNullCheck;
        }
    }

    public static class FilterClause {
        private String column;
        private Op operator;
        private Object value;
        private String orGroup;
        private boolean isNullCheck;

        public FilterClause(String column, Op operator, Object value) {
            this.column = column;
            this.operator = operator;
            this.value = value;
            this.isNullCheck = (operator == Op.IS_NULL || operator == Op.IS_NOT_NULL);
        }

        public FilterClause(String orGroup, String column, Op operator, Object value) {
            this(column, operator, value);
            this.orGroup = orGroup;
        }

        public String getColumn() {
            return column;
        }

        public Op getOperator() {
            return operator;
        }

        public Object getValue() {
            return value;
        }

        public String getOrGroup() {
            return orGroup;
        }

        public boolean isNullCheck() {
            return isNullCheck;
        }
    }

    public static class AggregateColumn {
        private Agg function;
        private String column;
        private String alias;
        private Integer roundScale;
        private String orderDirection;

        public AggregateColumn(Agg function, String column, String alias, Integer roundScale, String orderDirection) {
            this.function = function;
            this.column = column;
            this.alias = alias;
            this.roundScale = roundScale;
            this.orderDirection = orderDirection;
        }

        public Agg getFunction() {
            return function;
        }

        public String getColumn() {
            return column;
        }

        public String getAlias() {
            return alias;
        }

        public Integer getRoundScale() {
            return roundScale;
        }

        public String getOrderDirection() {
            return orderDirection;
        }
    }

    public static class OrderByColumn {
        private String column;
        private String direction;

        public OrderByColumn(String column, String direction) {
            this.column = column;
            this.direction = direction;
        }

        public String getColumn() {
            return column;
        }

        public String getDirection() {
            return direction;
        }
    }

}
