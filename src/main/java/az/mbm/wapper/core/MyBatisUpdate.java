package az.mbm.wapper.core;

import az.mbm.wapper.mapper.GenericMyBatisMapper;
import az.mbm.wapper.model.Op;
import org.apache.ibatis.session.SqlSession;

import java.util.*;

/**
 * UPDATE qurucusu. WHERE şərti məcburidir və sərtdir:
 * <ul>
 *   <li>heç bir where(...) yoxdursa - xəta (bütün cədvəl yenilənməsin deyə);</li>
 *   <li>where(...)-in dəyəri null, boş mətn, boş kolleksiya və ya null element saxlayan kolleksiyadırsa - xəta.
 *       SELECT-dəki filter(...)-dən fərqli olaraq şərt atlanmır: yazılan şərtlərin hamısı tətbiq olunmalıdır,
 *       biri belə olmasa UPDATE icra olunmur;</li>
 *   <li>NULL yoxlamaq lazımdırsa açıq yazılır: whereIsNull(column) / whereIsNotNull(column).</li>
 * </ul>
 * Xətalar InvalidQueryException-dır və DB-yə heç bir sorğu getmədən atılır.
 *
 * <pre>
 * int updated = MyBatisUpdate.table(CashFlow.TABLE_NAME)
 *     .set(CashFlow.Col.STATUS, "D")
 *     .set(CashFlow.Col.MODIFICATION_DATE, now)
 *     .where(CashFlow.ID, Op.EQUAL, dto.getId())          // null olarsa xəta
 *     .whereIsNull(CashFlow.Col.FK_REQUEST_ID)
 *     .execute();
 * </pre>
 */
public final class MyBatisUpdate {

    private final String table;
    private final String quotedTable;
    private final LinkedHashMap<String, Object> sets = new LinkedHashMap<>();
    private final List<Object> setAllRows = new ArrayList<>();
    private final Set<String> excluded = new LinkedHashSet<>();
    private final List<Condition> conditions = new ArrayList<>();
    private boolean skipNulls;

    private MyBatisUpdate(String table) {
        this.quotedTable = WriteSupport.quotedTable(table);
        this.table = table.trim();
    }

    /** UPDATE table */
    public static MyBatisUpdate table(String table) {
        return new MyBatisUpdate(table);
    }

    // ---------- SET ----------

    /** SET column = value. value null olarsa NULL yazılır. */
    public MyBatisUpdate set(String column, Object value) {
        sets.put(WriteSupport.column(table, column), value);
        return this;
    }

    /** value null deyilsə SET column = value; null olarsa sütun dəyişmir (qismən yeniləmə / PATCH üçün) */
    public MyBatisUpdate setIfNotNull(String column, Object value) {
        String col = WriteSupport.column(table, column);
        if (value != null) {
            sets.put(col, value);
        }
        return this;
    }

    /**
     * Model obyektinin (və ya Map-in) bütün sütunlarını SET edir. exclude(...) və skipNulls() buna tətbiq olunur.
     * Ayrıca set(...) ilə verilən sütun bunun üzərinə yazılır.
     */
    public MyBatisUpdate setAll(Object row) {
        if (row == null) {
            throw new InvalidQueryException("UPDATE " + table + ": setAll(null)");
        }
        setAllRows.add(row);
        return this;
    }

    /** setAll(...) bu sütunları dəyişmir (məs. id, created_date) */
    public MyBatisUpdate exclude(String... columns) {
        for (String column : columns) {
            excluded.add(WriteSupport.column(table, column));
        }
        return this;
    }

    /** setAll(...) dəyəri null olan sahələri dəyişmir */
    public MyBatisUpdate skipNulls() {
        this.skipNulls = true;
        return this;
    }

    // ---------- WHERE ----------

    /**
     * WHERE column op value. Dəyər məcburidir: null / boş olarsa execute() xəta verir.
     * IN / NOT_IN: Collection, massiv və ya tək dəyər. BETWEEN: 2 elementli Collection / massiv.
     * IS_NULL / IS_NOT_NULL üçün whereIsNull / whereIsNotNull istifadə edin.
     */
    public MyBatisUpdate where(String column, Op operator, Object value) {
        Objects.requireNonNull(operator, "operator");
        conditions.add(new Condition(column, WriteSupport.column(table, column), operator, value));
        return this;
    }

    /** WHERE column IS NULL */
    public MyBatisUpdate whereIsNull(String column) {
        return where(column, Op.IS_NULL, null);
    }

    /** WHERE column IS NOT NULL */
    public MyBatisUpdate whereIsNotNull(String column) {
        return where(column, Op.IS_NOT_NULL, null);
    }

    // ---------- build / execute ----------

    /** Statement-i qurur və yoxlayır (icra etmir). Qaydalar pozulubsa InvalidQueryException. */
    public WriteStatement build() {
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();
        for (Object row : setAllRows) {
            LinkedHashMap<String, Object> rowValues = WriteSupport.toRow(table, row);
            rowValues.keySet().removeAll(excluded);
            if (skipNulls) {
                rowValues.values().removeIf(Objects::isNull);
            }
            values.putAll(rowValues);
        }
        values.putAll(sets);
        if (values.isEmpty()) {
            throw new InvalidQueryException("UPDATE " + table + ": yenilənəcək sütun yoxdur (set / setAll)");
        }
        if (conditions.isEmpty()) {
            throw new InvalidQueryException("UPDATE " + table
                    + ": WHERE şərti yoxdur. Bütün cədvəli yeniləmək qadağandır; where(...) əlavə edin.");
        }
        List<String> missing = new ArrayList<>();
        for (Condition condition : conditions) {
            if (!condition.hasValue()) {
                missing.add(condition.original);
            }
        }
        if (!missing.isEmpty()) {
            throw new InvalidQueryException("UPDATE " + table + ": WHERE şərtinin dəyəri boşdur: " + missing
                    + ". Heç bir sətir yenilənmədi. NULL yoxlamaq üçün whereIsNull(...) istifadə edin.");
        }

        LinkedHashMap<String, Object> params = new LinkedHashMap<>();
        StringBuilder sql = new StringBuilder("UPDATE ").append(quotedTable).append(" SET ");
        int i = 0;
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            sql.append(i++ > 0 ? ", " : "")
               .append(WriteSupport.quote(entry.getKey())).append(" = ").append(param(params, entry.getValue()));
        }
        sql.append(" WHERE ");
        for (int c = 0; c < conditions.size(); c++) {
            sql.append(c > 0 ? " AND " : "").append(conditions.get(c).render(params));
        }
        return new WriteStatement("update", sql.toString(), params);
    }

    /** Default SqlSession ilə (Spring-də avtomatik). Yenilənən sətir sayını qaytarır. */
    public int execute() {
        return execute(MyBatisQuerySession.get());
    }

    /** Verilən session ilə. Spring-siz session-da commit sizin işinizdir: session.commit(). */
    public int execute(SqlSession session) {
        WriteStatement statement = build();
        long start = System.nanoTime();
        int affected = session.getMapper(GenericMyBatisMapper.class).updateDynamic(statement.toContext());
        SqlLogging.logResult("update", (System.nanoTime() - start) / 1_000_000, affected + " rows");
        return affected;
    }

    private static String param(Map<String, Object> params, Object value) {
        String key = "p" + params.size();
        params.put(key, value);
        return "#{params." + key + "}";
    }

    private final class Condition {
        final String original;
        final String column;
        final Op operator;
        final Object value;

        Condition(String original, String column, Op operator, Object value) {
            this.original = original;
            this.column = column;
            this.operator = operator;
            this.value = value;
            if (operator == Op.BETWEEN && !WriteSupport.isEmptyValue(value)
                    && (!WriteSupport.isMultiValue(value) || WriteSupport.asList(value).size() != 2)) {
                throw new InvalidQueryException("UPDATE " + table + ": BETWEEN üçün 2 elementli siyahı lazımdır ("
                        + original + ")");
            }
            if (isSingleValueOperator() && WriteSupport.isMultiValue(value)) {
                throw new InvalidQueryException("UPDATE " + table + ": '" + operator + "' tək dəyər gözləyir, siyahı üçün IN istifadə edin ("
                        + original + ")");
            }
        }

        private boolean isSingleValueOperator() {
            return operator != Op.IN && operator != Op.NOT_IN && operator != Op.BETWEEN
                    && operator != Op.IS_NULL && operator != Op.IS_NOT_NULL;
        }

        boolean hasValue() {
            if (operator == Op.IS_NULL || operator == Op.IS_NOT_NULL) {
                return true;
            }
            if (WriteSupport.isEmptyValue(value)) {
                return false;
            }
            if (WriteSupport.isMultiValue(value)) {
                for (Object item : WriteSupport.asList(value)) {
                    if (WriteSupport.isEmptyValue(item)) {
                        return false;
                    }
                }
            }
            return true;
        }

        String render(Map<String, Object> params) {
            String col = WriteSupport.quote(column);
            switch (operator) {
                case IS_NULL:
                case IS_NOT_NULL:
                    return col + " " + operator.getOperator();
                case IN:
                case NOT_IN: {
                    StringJoiner in = new StringJoiner(", ", "(", ")");
                    for (Object item : WriteSupport.asList(value)) {
                        in.add(param(params, item));
                    }
                    return col + " " + operator.getOperator() + " " + in;
                }
                case BETWEEN: {
                    List<Object> range = WriteSupport.asList(value);
                    return col + " BETWEEN " + param(params, range.get(0)) + " AND " + param(params, range.get(1));
                }
                default:
                    return col + " " + operator.getOperator() + " " + param(params, value);
            }
        }
    }
}
