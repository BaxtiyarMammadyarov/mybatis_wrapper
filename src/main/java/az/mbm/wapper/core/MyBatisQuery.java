package az.mbm.wapper.core;

import az.mbm.wapper.model.Op;
import az.mbm.wapper.model.Agg;
import az.mbm.wapper.model.LockMode;
import az.mbm.wapper.model.LockWait;
import az.mbm.wapper.model.MathOp;
import az.mbm.wapper.query.QueryContext;
import az.mbm.wapper.query.QueryContext.JoinClause;
import az.mbm.wapper.query.QueryContext.FilterClause;
import az.mbm.wapper.query.QueryContext.AggregateColumn;
import az.mbm.wapper.query.QueryContext.OrderByColumn;
import az.mbm.wapper.provider.DynamicSqlProvider;
import az.mbm.wapper.mapper.GenericMyBatisMapper;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;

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

    /**
     * Cədvəl adı ilə yazılmış sütunu verilən alias ilə yazır: col("t2", CashFlow.ID) -> "t2.id".
     * Eyni cədvəl iki dəfə qoşulanda (self-join) ikinci alias üçün lazımdır.
     */
    public static String col(String alias, String column) {
        String bare = column.substring(column.lastIndexOf('.') + 1);
        return alias == null ? bare : alias + "." + bare;
    }

    // ============ SELECT Methods ============

    public MyBatisQuery select(String... columns) {
        for (String col : columns) {
            context.getSelectColumns().add(col);
        }
        return this;
    }

    /**
     * column AS "alias" - alias dırnaq içində yazılır ki, Postgres onu kiçik hərfə çevirməsin (averageCost qalır).
     */
    public MyBatisQuery selectAs(String column, String alias) {
        context.getSelectColumns().add(column + " AS " + quoteAlias(alias));
        return this;
    }

    /** ROUND(column, scale) AS "alias" */
    public MyBatisQuery selectRound(String column, Integer scale, String alias) {
        context.getSelectColumns().add("ROUND(" + column + ", " + scale + ") AS " + quoteAlias(alias));
        return this;
    }

    /** CONCAT(c1, 'sep', c2, ...) AS "alias". separator null və ya boşdursa ayırıcı qoyulmur. */
    public MyBatisQuery concat(String alias, String separator, String... columns) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < columns.length; i++) {
            if (i > 0 && separator != null && !separator.isEmpty()) {
                parts.add(sqlLiteral(separator));
            }
            parts.add(columns[i]);
        }
        context.getSelectColumns().add("CONCAT(" + String.join(", ", parts) + ") AS " + quoteAlias(alias));
        return this;
    }

    /**
     * COALESCE(c1, c2, ..., 'default') AS "alias". defaultValue null olarsa default əlavə olunmur.
     * defaultValue SQL literal kimi yazılır (dırnaqlar escape olunur) ki, ədədi sütunlarla da işləsin.
     */
    public MyBatisQuery coalesce(String alias, String defaultValue, String... columns) {
        List<String> parts = new ArrayList<>(Arrays.asList(columns));
        if (defaultValue != null) {
            parts.add(sqlLiteral(defaultValue));
        }
        context.getSelectColumns().add("COALESCE(" + String.join(", ", parts) + ") AS " + quoteAlias(alias));
        return this;
    }

    /** (table.col1 op table2.col2) AS "alias" */
    public MyBatisQuery computedColumn(String alias, String table, MathOp op,
                                       String col1, String table2, String col2) {
        String computation = "(" + table + "." + col1 + " " + op.getOperator() + " " + table2 + "." + col2 + ")";
        context.getSelectColumns().add(computation + " AS " + quoteAlias(alias));
        return this;
    }

    /**
     * CASE WHEN column op 'value' THEN 'trueValue' ELSE 'falseValue' END AS "columnAlias".
     * Dəyərlər SQL literal kimi yazılır (dırnaqlar escape olunur). IS_NULL / IS_NOT_NULL üçün value nəzərə alınmır.
     */
    public MyBatisQuery caseWhen(String column, Op operator, String value, String trueValue, String falseValue,
                                 String columnAlias) {
        String condition = (operator == Op.IS_NULL || operator == Op.IS_NOT_NULL)
                ? column + " " + operator.getOperator()
                : column + " " + operator.getOperator() + " " + sqlLiteral(value);
        context.getSelectColumns().add("CASE WHEN " + condition + " THEN " + sqlLiteral(trueValue)
                + " ELSE " + sqlLiteral(falseValue) + " END AS " + quoteAlias(columnAlias));
        return this;
    }

    private static String quoteAlias(String alias) {
        return alias.startsWith("\"") ? alias : "\"" + alias + "\"";
    }

    /** 'O''Brien' - tək dırnaqlar ikiləşdirilir; null -> NULL */
    private static String sqlLiteral(String value) {
        return value == null ? "NULL" : "'" + value.replace("'", "''") + "'";
    }

    public MyBatisQuery distinct() {
        context.setDistinct(true);
        return this;
    }


    // ============ Pessimistic Lock (SELECT ... FOR UPDATE) ============

    /**
     * SELECT ... FOR UPDATE - seçilən sətirlər transaction bitənə qədər kilidlənir; başqa əməliyyatlar
     * onları dəyişmək / kilidləmək üçün gözləyir. Transaction (@Transactional) tələb olunur, əks halda execute() xəta verir.
     * JOIN varsa default olaraq yalnız əsas cədvəl kilidlənir (bax lockOf).
     */
    public MyBatisQuery forUpdate() {
        return lock(LockMode.UPDATE);
    }

    /** SELECT ... FOR NO KEY UPDATE - açar sütunları dəyişməyən UPDATE üçün daha yüngül kilid */
    public MyBatisQuery forNoKeyUpdate() {
        return lock(LockMode.NO_KEY_UPDATE);
    }

    /** SELECT ... FOR SHARE - sətirlər transaction bitənə qədər dəyişməsin (oxuyanları bloklamır) */
    public MyBatisQuery forShare() {
        return lock(LockMode.SHARE);
    }

    /** Kilid növünü açıq verir */
    public MyBatisQuery lock(LockMode mode) {
        context.setLockMode(Objects.requireNonNull(mode, "mode"));
        return this;
    }

    /** Sətir artıq kilidlidirsə gözləmədən xəta ver (Spring: CannotAcquireLockException) */
    public MyBatisQuery noWait() {
        context.setLockWait(LockWait.NOWAIT);
        return this;
    }

    /** Kilidli sətirləri buraxıb qalanlarını qaytar (növbə emalı, iş paylama) */
    public MyBatisQuery skipLocked() {
        context.setLockWait(LockWait.SKIP_LOCKED);
        return this;
    }

    /**
     * Yalnız bu cədvəlləri kilidlə: FOR UPDATE OF t, t1. Cədvəl adı (CashFlow.TABLE_NAME) və ya alias verilə bilər.
     * Verilməsə: JOIN yoxdursa bütün sorğu, JOIN varsa yalnız əsas (from) cədvəl.
     */
    public MyBatisQuery lockOf(String... tablesOrAliases) {
        context.getLockOf().addAll(Arrays.asList(tablesOrAliases));
        return this;
    }

    // ============ JOIN Methods ============

    /**
     * LEFT JOIN alias-sız: sütunlar cədvəl adı ilə yazılır (məs. CashItem.ID = "cash_item.id")
     */
    public JoinBuilder leftJoin(String table) {
        return leftJoin(table, (String) null);
    }

    /**
     * LEFT JOIN alias-sız convenience: leftJoin(CashItem.TABLE_NAME, CashFlow.FK_CASH_ITEM_ID, CashItem.ID)
     */
    public JoinBuilder leftJoin(String table, String leftColumn, String rightColumn) {
        return leftJoin(table, (String) null).on(leftColumn, rightColumn);
    }

    public JoinBuilder leftJoin(String table, String alias) {
        currentJoinBuilder = new JoinBuilder(this, JoinClause.JoinType.LEFT, table, alias);
        return currentJoinBuilder;
    }

    /**
     * LEFT JOIN convenience
     */
    public JoinBuilder leftJoin(String table, String alias, String leftColumn, String rightColumn) {
        return leftJoin(table, alias).on(leftColumn, rightColumn);
    }

    /**
     * INNER JOIN alias-sız: sütunlar cədvəl adı ilə yazılır (məs. CashItem.ID = "cash_item.id")
     */
    public JoinBuilder innerJoin(String table) {
        return innerJoin(table, (String) null);
    }

    /**
     * INNER JOIN alias-sız convenience: innerJoin(CashItem.TABLE_NAME, CashFlow.FK_CASH_ITEM_ID, CashItem.ID)
     */
    public JoinBuilder innerJoin(String table, String leftColumn, String rightColumn) {
        return innerJoin(table, (String) null).on(leftColumn, rightColumn);
    }

    public JoinBuilder innerJoin(String table, String alias) {
        currentJoinBuilder = new JoinBuilder(this, JoinClause.JoinType.INNER, table, alias);
        return currentJoinBuilder;
    }

    /**
     * INNER JOIN convenience
     */
    public JoinBuilder innerJoin(String table, String alias, String leftColumn, String rightColumn) {
        return innerJoin(table, alias).on(leftColumn, rightColumn);
    }

    /**
     * RIGHT JOIN alias-sız: sütunlar cədvəl adı ilə yazılır (məs. CashItem.ID = "cash_item.id")
     */
    public JoinBuilder rightJoin(String table) {
        return rightJoin(table, (String) null);
    }

    /**
     * RIGHT JOIN alias-sız convenience: rightJoin(CashItem.TABLE_NAME, CashFlow.FK_CASH_ITEM_ID, CashItem.ID)
     */
    public JoinBuilder rightJoin(String table, String leftColumn, String rightColumn) {
        return rightJoin(table, (String) null).on(leftColumn, rightColumn);
    }

    public JoinBuilder rightJoin(String table, String alias) {
        currentJoinBuilder = new JoinBuilder(this, JoinClause.JoinType.RIGHT, table, alias);
        return currentJoinBuilder;
    }

    /**
     * RIGHT JOIN convenience
     */
    public JoinBuilder rightJoin(String table, String alias, String leftColumn, String rightColumn) {
        return rightJoin(table, alias).on(leftColumn, rightColumn);
    }

    /**
     * FULL JOIN alias-sız: sütunlar cədvəl adı ilə yazılır (məs. CashItem.ID = "cash_item.id")
     */
    public JoinBuilder fullJoin(String table) {
        return fullJoin(table, (String) null);
    }

    /**
     * FULL JOIN alias-sız convenience: fullJoin(CashItem.TABLE_NAME, CashFlow.FK_CASH_ITEM_ID, CashItem.ID)
     */
    public JoinBuilder fullJoin(String table, String leftColumn, String rightColumn) {
        return fullJoin(table, (String) null).on(leftColumn, rightColumn);
    }

    public JoinBuilder fullJoin(String table, String alias) {
        currentJoinBuilder = new JoinBuilder(this, JoinClause.JoinType.FULL, table, alias);
        return currentJoinBuilder;
    }

    /**
     * FULL JOIN convenience
     */
    public JoinBuilder fullJoin(String table, String alias, String leftColumn, String rightColumn) {
        return fullJoin(table, alias).on(leftColumn, rightColumn);
    }

    // ============ WHERE / FILTER Methods ============

    /**
     * WHERE şərti. value null, "" və ya boş kolleksiyadırsa filtr əlavə olunmur.
     * IN / NOT_IN: Collection və ya massiv (tək dəyər də olar). BETWEEN: 2 elementli Collection / massiv,
     * bax between(...).
     */
    public MyBatisQuery filter(String column, Op operator, Object value) {
        return addFilter(null, column, operator, value);
    }

    /** Dəyərsiz şərt: filter(column, Op.IS_NULL) */
    public MyBatisQuery filter(String column, Op operator) {
        context.getFilters().add(new FilterClause(column, operator, null));
        return this;
    }

    /**
     * OR qrupu: eyni group adlı filtrlər mötərizə içində OR ilə birləşir, qrup qalan şərtlərə AND ilə qoşulur.
     * <pre>
     * .filter("t.status", EQUAL, "A")
     * .orFilter("name", "t.first_name", LIKE, "%ali%")
     * .orFilter("name", "t.last_name", LIKE, "%ali%")
     * -> t.status = ? AND (t.first_name LIKE ? OR t.last_name LIKE ?)
     * </pre>
     * Boş dəyərlər filter(...) kimi atlanır.
     */
    public MyBatisQuery orFilter(String group, String column, Op operator, Object value) {
        return addFilter(requireGroup(group), column, operator, value);
    }

    /** Dəyərsiz OR şərti: orFilter("g", column, Op.IS_NULL) */
    public MyBatisQuery orFilter(String group, String column, Op operator) {
        context.getFilters().add(new FilterClause(requireGroup(group), column, operator, null));
        return this;
    }

    /**
     * column BETWEEN from AND to. Biri null / "" olarsa, yalnız digər sərhəd tətbiq olunur ({@code >=} və ya {@code <=});
     * ikisi də boşdursa filtr əlavə olunmur.
     */
    public MyBatisQuery between(String column, Object from, Object to) {
        return addBetween(null, column, from, to);
    }

    private MyBatisQuery addFilter(String group, String column, Op operator, Object value) {
        if (isEmptyValue(value)) {
            return this;
        }
        if (value != null && value.getClass().isArray() && !(value instanceof byte[])) {
            value = arrayToList(value);
            if (((List<?>) value).isEmpty()) {
                return this;
            }
        }

        if (operator == Op.BETWEEN) {
            if (!(value instanceof List) || ((List<?>) value).size() != 2) {
                throw new IllegalArgumentException(
                        "BETWEEN üçün 2 elementli siyahı və ya massiv lazımdır: [from, to] (" + column + ")");
            }
            List<?> range = (List<?>) value;
            return addBetween(group, column, range.get(0), range.get(1));
        }

        if (operator == Op.IN || operator == Op.NOT_IN) {
            Collection<?> items = value instanceof Collection ? (Collection<?>) value : List.of(value);
            List<String> placeholders = new ArrayList<>();
            for (Object item : items) {
                placeholders.add("#{params." + context.addParameter(item) + "}");
            }
            context.getFilters().add(new FilterClause(group, column, operator,
                    "(" + String.join(", ", placeholders) + ")"));
            return this;
        }

        String paramKey = context.addParameter(value);
        context.getFilters().add(new FilterClause(group, column, operator, "#{params." + paramKey + "}"));
        return this;
    }

    private MyBatisQuery addBetween(String group, String column, Object from, Object to) {
        boolean noFrom = isEmptyValue(from);
        boolean noTo = isEmptyValue(to);
        if (noFrom && noTo) {
            return this;
        }
        if (noFrom) {
            return addFilter(group, column, Op.LESS_THAN_OR_EQUAL, to);
        }
        if (noTo) {
            return addFilter(group, column, Op.GREATER_THAN_OR_EQUAL, from);
        }
        String fromKey = context.addParameter(from);
        String toKey = context.addParameter(to);
        context.getFilters().add(new FilterClause(group, column, Op.BETWEEN,
                "#{params." + fromKey + "} AND #{params." + toKey + "}"));
        return this;
    }

    private static boolean isEmptyValue(Object value) {
        return value == null
                || "".equals(value)
                || (value instanceof Collection && ((Collection<?>) value).isEmpty());
    }

    private static List<Object> arrayToList(Object array) {
        int length = java.lang.reflect.Array.getLength(array);
        List<Object> list = new ArrayList<>(length);
        for (int i = 0; i < length; i++) {
            list.add(java.lang.reflect.Array.get(array, i));
        }
        return list;
    }

    private static String requireGroup(String group) {
        if (group == null || group.isBlank()) {
            throw new IllegalArgumentException("orFilter üçün qrup adı lazımdır");
        }
        return group;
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

    /**
     * Frontend-dən gələn dinamik sıralama: [{"productName": "asc"}, {"operationDate": "desc"}].
     * Sahə adı nəticədəki açar adıdır (camelCase); kütüphane onu SELECT siyahısından tapır
     * (productName -> t1.product_name). SELECT-də olmayan sahə və ya yanlış istiqamət
     * InvalidQueryException verir. null / boş list - heç nə etmir.
     */
    public MyBatisQuery orderBy(List<Map<String, String>> orderByDirection) {
        if (orderByDirection != null) {
            for (Map<String, String> entry : orderByDirection) {
                if (entry != null && !entry.isEmpty()) {
                    context.getRequestedOrders().add(entry);
                }
            }
        }
        return this;
    }

    /**
     * Default sıralama: yalnız heç bir başqa sıralama (orderBy, agg sıralaması) verilmədikdə tətbiq olunur.
     */
    public MyBatisQuery defaultOrderBy(String column, String direction) {
        context.getDefaultOrders().add(new OrderByColumn(column,
                az.mbm.wapper.query.OrderByResolver.normalizeDirection(direction, column)));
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

    /**
     * Səhifələmə. pageNumber 0-dan başlayır (0 = birinci səhifə), Spring PageRequest.of kimi.
     * pageSize null və ya &lt;= 0 olarsa səhifələmə tətbiq olunmur.
     */
    public MyBatisQuery page(Integer pageNumber, Integer pageSize) {
        if (pageSize == null || pageSize <= 0) {
            return this;
        }
        int page = (pageNumber == null || pageNumber < 0) ? 0 : pageNumber;
        context.setPageNumber(page);
        context.setPageSize(pageSize);
        context.setLimitParamKey(context.addParameter(pageSize));
        context.setOffsetParamKey(context.addParameter(page * pageSize));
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

    /**
     * Default SqlSession ilə icra edir (Spring Boot-da avtomatik qurulur, inject etməyə ehtiyac yoxdur).
     */
    public SelectTable execute() {
        return execute(MyBatisQuerySession.get());
    }

    public SelectTable execute(SqlSession session) {
        GenericMyBatisMapper mapper = prepare(session);

        List<Map<String, Object>> resultList = new ArrayList<>();
        Integer totalCount = 0;

        // Execute data query
        if (!context.isOnlyCount()) {
            long start = System.nanoTime();
            resultList = toRows(mapper.selectDynamic(createContext()));
            SqlLogging.logResult("select", (System.nanoTime() - start) / 1_000_000, resultList.size() + " rows");
        }

        // Execute count query if needed
        if (context.isWithCount() && !context.isSkipCount()) {
            long start = System.nanoTime();
            totalCount = mapper.countDynamic(createCountContext());
            SqlLogging.logResult("count", (System.nanoTime() - start) / 1_000_000, "count=" + totalCount);
        }

        SelectTable result = new SelectTable(resultList, totalCount);

        return result;
    }

    // ============ DTO Methods ============

    /**
     * Nəticəni sinfə görə avtomatik DTO siyahısına çevirir: sütun adı -> sahə adı (fk_item_id -> fkItemId),
     * dəyərlər sahənin tipinə çevrilir. record, parametrsiz konstruktoru olan sinif (Lombok @Data) və ya
     * skalyar tip (bir sütunlu sorğu üçün: String, Long, BigDecimal ...) ola bilər. Bax {@link DtoMapper}.
     * <pre>
     * List&lt;CashFlowDto&gt; list = query.executeAs(CashFlowDto.class);
     * List&lt;String&gt; ids = MyBatisQuery.from(CashFlow.TABLE_NAME).select(CashFlow.ID).executeAs(String.class);
     * </pre>
     * COUNT sorğusu icra olunmur (withCount() nəzərə alınmır); say da lazımdırsa
     * {@code execute().mapTo(Dto.class)} -> {@link SelectResult}.
     */
    public <T> List<T> executeAs(Class<T> type) {
        return executeAs(MyBatisQuerySession.get(), type);
    }

    public <T> List<T> executeAs(SqlSession session, Class<T> type) {
        return executeAs(session, DtoMapper.of(type));
    }

    /**
     * Nəticəni funksiya ilə DTO siyahısına çevirir. Funksiya hər sətri {@link Row} kimi alır
     * (açarlar camelCase, tipli getter-lər: getString, getLong, getBigDecimal ...):
     * <pre>
     * List&lt;CashFlowDto&gt; list = MyBatisQuery.from(CashFlow.TABLE_NAME)
     *     .select(CashFlow.ID, CashFlow.TOTAL_PRICE)
     *     .filter(CashFlow.STATUS, Op.EQUAL, "A")
     *     .executeAs(row -&gt; new CashFlowDto(row.getString("id"), row.getBigDecimal("totalPrice")));
     * </pre>
     * COUNT sorğusu icra olunmur; say da lazımdırsa {@code execute().mapTo(fn)} -> {@link SelectResult}.
     */
    public <T> List<T> executeAs(Function<? super Row, ? extends T> mapper) {
        return executeAs(MyBatisQuerySession.get(), mapper);
    }

    public <T> List<T> executeAs(SqlSession session, Function<? super Row, ? extends T> mapper) {
        requireMapper(mapper);
        return SelectTable.mapRows(selectRows(session), mapper);
    }

    /**
     * Tək nəticəni sinfə görə DTO-ya çevirir: sətir yoxdursa Optional.empty().
     * Birdən çox sətir varsa {@link TooManyResultsException} (DB-dən ən çox 2 sətir oxunur).
     * <pre>
     * Optional&lt;CashFlowDto&gt; dto = MyBatisQuery.from(CashFlow.TABLE_NAME)
     *     .filter(CashFlow.ID, Op.EQUAL, id)
     *     .executeOne(CashFlowDto.class);
     * </pre>
     */
    public <T> Optional<T> executeOne(Class<T> type) {
        return executeOne(MyBatisQuerySession.get(), type);
    }

    public <T> Optional<T> executeOne(SqlSession session, Class<T> type) {
        return executeOne(session, DtoMapper.of(type));
    }

    /**
     * Tək nəticəni funksiya ilə çevirir, bax {@link #executeOne(Class)}. Funksiya null qaytararsa Optional.empty().
     * <pre>
     * Optional&lt;String&gt; name = query.filter(CashFlow.ID, Op.EQUAL, id).executeOne(row -&gt; row.getString("name"));
     * </pre>
     */
    public <T> Optional<T> executeOne(Function<? super Row, ? extends T> mapper) {
        return executeOne(MyBatisQuerySession.get(), mapper);
    }

    public <T> Optional<T> executeOne(SqlSession session, Function<? super Row, ? extends T> mapper) {
        requireMapper(mapper);
        GenericMyBatisMapper genericMapper = prepare(session);
        long start = System.nanoTime();
        List<Map<String, Object>> rows = toRows(genericMapper.selectDynamicLimited(createContext(), new RowBounds(0, 2)));
        SqlLogging.logResult("select", (System.nanoTime() - start) / 1_000_000, rows.size() + " rows");
        if (rows.size() > 1) {
            throw new TooManyResultsException("executeOne: sorğu birdən çox sətir qaytardı (" + context.getFromTable()
                    + "). Filtri dəqiqləşdirin və ya executeAs istifadə edin.");
        }
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(SelectTable.mapRows(rows, mapper).get(0));
    }

    // ============ Cursor Methods ============

    /**
     * Böyük nəticəni yaddaşa yükləmədən, sətir-sətir oxumaq üçün cursor açır. Hər sətir iterasiya zamanı
     * {@link Row} kimi verilir. <b>Mütləq bağlayın</b> (try-with-resources), bax {@link QueryCursor}.
     * Spring-də @Transactional (readOnly = true da olar) tələb olunur. COUNT sorğusu icra olunmur.
     */
    public QueryCursor<Row> cursor() {
        return cursor(MyBatisQuerySession.get());
    }

    public QueryCursor<Row> cursor(SqlSession session) {
        return cursor(session, Function.identity());
    }

    /**
     * Cursor, hər sətir oxunduqca funksiya ilə DTO-ya çevrilir (lazy):
     * <pre>
     * try (QueryCursor&lt;CashFlowDto&gt; cursor = query.cursor(row -&gt; new CashFlowDto(row.getString("id")))) {
     *     for (CashFlowDto dto : cursor) { ... }
     * }
     * </pre>
     */
    public <T> QueryCursor<T> cursor(Function<? super Row, ? extends T> mapper) {
        return cursor(MyBatisQuerySession.get(), mapper);
    }

    public <T> QueryCursor<T> cursor(SqlSession session, Function<? super Row, ? extends T> mapper) {
        requireMapper(mapper);
        GenericMyBatisMapper genericMapper = prepare(session);
        TransactionGuard.requireReadTransaction(session, "cursor()");
        return new QueryCursor<>(genericMapper.selectDynamicCursor(createContext()), mapper);
    }

    /** Cursor, hər sətir oxunduqca sinfə görə DTO-ya çevrilir, bax {@link DtoMapper} */
    public <T> QueryCursor<T> cursor(Class<T> type) {
        return cursor(MyBatisQuerySession.get(), type);
    }

    public <T> QueryCursor<T> cursor(SqlSession session, Class<T> type) {
        return cursor(session, DtoMapper.of(type));
    }

    /**
     * Bütün sətirləri cursor ilə bir-bir oxuyub action-a verir; cursor sonda (xəta olsa da) avtomatik bağlanır.
     * Emal olunan sətir sayını qaytarır.
     * <pre>
     * long n = query.forEach(row -&gt; csv.write(row.getString("id"), row.getBigDecimal("totalPrice")));
     * </pre>
     */
    public long forEach(Consumer<? super Row> action) {
        return forEach(MyBatisQuerySession.get(), action);
    }

    public long forEach(SqlSession session, Consumer<? super Row> action) {
        return forEach(session, Function.identity(), action);
    }

    /** forEach, hər sətir funksiya ilə DTO-ya çevrilib verilir: {@code forEach(CashFlowDto::fromRow, dto -> ...)} */
    public <T> long forEach(Function<? super Row, ? extends T> mapper, Consumer<? super T> action) {
        return forEach(MyBatisQuerySession.get(), mapper, action);
    }

    public <T> long forEach(SqlSession session, Function<? super Row, ? extends T> mapper, Consumer<? super T> action) {
        Objects.requireNonNull(action, "action");
        try (QueryCursor<T> cursor = cursor(session, mapper)) {
            for (T item : cursor) {
                action.accept(item);
            }
            return cursor.getFetchedCount();
        }
    }

    /** forEach, hər sətir sinfə görə DTO-ya çevrilib verilir: {@code forEach(CashFlowDto.class, dto -> ...)} */
    public <T> long forEach(Class<T> type, Consumer<? super T> action) {
        return forEach(MyBatisQuerySession.get(), type, action);
    }

    public <T> long forEach(SqlSession session, Class<T> type, Consumer<? super T> action) {
        return forEach(session, DtoMapper.of(type), action);
    }

    // ============ Execute internals ============

    /** Sıralama və kilid qaydalarını yoxlayır (DB-yə getmədən aydın xəta), mapper-i qaytarır */
    private GenericMyBatisMapper prepare(SqlSession session) {
        Objects.requireNonNull(session, "session");
        // Sıralama xətalarını MyBatis-ə getməmiş, aydın şəkildə ver (InvalidQueryException)
        az.mbm.wapper.query.OrderByResolver.resolve(context);
        // Kilid qaydaları və transaction - DB-yə getmədən aydın xəta
        az.mbm.wapper.query.LockClause.validate(context);
        if (context.getLockMode() != null && !context.isOnlyCount()) {
            TransactionGuard.requireTransaction(session, "SELECT ... " + context.getLockMode().getSql());
        }
        return session.getMapper(GenericMyBatisMapper.class);
    }

    /** Yalnız data sorğusu (COUNT yox) */
    private List<Map<String, Object>> selectRows(SqlSession session) {
        GenericMyBatisMapper mapper = prepare(session);
        long start = System.nanoTime();
        List<Map<String, Object>> rows = toRows(mapper.selectDynamic(createContext()));
        SqlLogging.logResult("select", (System.nanoTime() - start) / 1_000_000, rows.size() + " rows");
        return rows;
    }

    private static void requireMapper(Object mapper) {
        if (mapper == null) {
            throw new IllegalArgumentException("mapper null ola bilməz");
        }
    }

    /**
     * Nəticə açarlarını snake_case-dən camelCase-ə çevirir (fk_currency_id -> fkCurrencyId),
     * model sahələri ilə eyni adlar olsun deyə. Alt xətt olmayan açarlar olduğu kimi qalır.
     * Sətirlər {@link Row} tipindədir (LinkedHashMap).
     */
    private static List<Map<String, Object>> toRows(List<Map<String, Object>> rows) {
        List<Map<String, Object>> converted = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            converted.add(Row.fromColumns(row));
        }
        return converted;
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
        countContext.getHavingFilters().addAll(context.getHavingFilters());
        countContext.setDistinct(context.isDistinct());
        // Subquery-də "SELECT *" + GROUP BY Postgres-də xəta verir: əsl select sütunlarını istifadə et
        if (!context.getSelectColumns().isEmpty()) {
            countContext.getSelectColumns().addAll(context.getSelectColumns());
        } else if (!context.getGroupByColumns().isEmpty()) {
            countContext.getSelectColumns().addAll(context.getGroupByColumns());
        }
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
            joinClause.addOnCondition(valueCondition(leftColumn, operator, value));
            return this;
        }

        public JoinBuilder andOn(String leftColumn, String rightColumn) {
            joinClause.addOnCondition(new QueryContext.OnCondition(leftColumn, rightColumn));
            return this;
        }

        public JoinBuilder andOn(String leftColumn, Op operator, Object value) {
            joinClause.addOnCondition(valueCondition(leftColumn, operator, value));
            return this;
        }

        /**
         * ON şərtində dəyər SQL-ə birbaşa yazılmır, parametr kimi ötürülür: t1.status = #{params.p3}
         */
        private QueryContext.OnCondition valueCondition(String column, Op operator, Object value) {
            if (operator == Op.IS_NULL || operator == Op.IS_NOT_NULL) {
                return new QueryContext.OnCondition(column, operator, null);
            }
            String paramKey = parent.context.addParameter(value);
            return new QueryContext.OnCondition(column, operator, "#{params." + paramKey + "}");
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
