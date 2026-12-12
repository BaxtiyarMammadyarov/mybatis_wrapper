package az.mbm.wapper.core;

import az.mbm.wapper.mapper.GenericMyBatisMapper;
import az.mbm.wapper.model.Op;
import org.apache.ibatis.session.SqlSession;

import java.util.*;

/**
 * DELETE qurucusu. <b>DİQQƏT:</b> bu fiziki (hard) silmədir - sətirlər DB-dən birdəfəlik silinir,
 * geri qaytarıla bilməz. Əgər sətri "arxivləşdirmək" kifayətdirsə, bunun əvəzinə
 * {@code status} / {@code is_active} kimi bir sütunu {@link MyBatisUpdate} ilə dəyişməyi düşünün.
 *
 * <p>WHERE şərti, MyBatisUpdate-dəki kimi məcburi və sərtdir:
 * <ul>
 *   <li>heç bir where(...) yoxdursa - xəta (bütün cədvəl silinməsin deyə);</li>
 *   <li>where(...)-in dəyəri null, boş mətn, boş kolleksiya və ya null element saxlayan kolleksiyadırsa - xəta.
 *       Yazılan şərtlərin hamısı tətbiq olunmalıdır, biri belə olmasa DELETE icra olunmur;</li>
 *   <li>NULL yoxlamaq lazımdırsa açıq yazılır: whereIsNull(column) / whereIsNotNull(column).</li>
 * </ul>
 * Xətalar InvalidQueryException-dır və DB-yə heç bir sorğu getmədən atılır.
 *
 * <p>Hər uğurlu icra, log səviyyəsindən (show-sql) asılı olmayaraq, {@code WARN} səviyyəsində
 * silinən sətir sayı ilə loglanır - fiziki silmə sükutla keçməməlidir.
 *
 * <pre>
 * int deleted = MyBatisDelete.from(CashFlow.TABLE_NAME)
 *     .where(CashFlow.ID, Op.EQUAL, dto.getId())   // null olarsa xəta, cədvəl silinmir
 *     .execute();
 * </pre>
 *
 * Optimistic kilid: optimisticLock(versionColumn, expectedVersion) - sətir oxunandan sonra
 * başqası dəyişdirmişsə/silmişsə OptimisticLockException atılır, DELETE icra olunmur.
 */
public final class MyBatisDelete {

    private final String table;
    private final String quotedTable;
    private final List<Condition> conditions = new ArrayList<>();

    // Optimistic kilid
    private String versionColumn;
    private String versionOriginal;
    private Object expectedVersion;

    private MyBatisDelete(String table) {
        this.quotedTable = WriteSupport.quotedTable(table);
        this.table = table.trim();
    }

    /** DELETE FROM table */
    public static MyBatisDelete from(String table) {
        return new MyBatisDelete(table);
    }

    // ---------- WHERE ----------

    /**
     * WHERE column op value. Dəyər məcburidir: null / boş olarsa execute() xəta verir.
     * IN / NOT_IN: Collection, massiv və ya tək dəyər. BETWEEN: 2 elementli Collection / massiv.
     * IS_NULL / IS_NOT_NULL üçün whereIsNull / whereIsNotNull istifadə edin.
     */
    public MyBatisDelete where(String column, Op operator, Object value) {
        Objects.requireNonNull(operator, "operator");
        conditions.add(new Condition(column, WriteSupport.column(table, column), operator, value));
        return this;
    }

    /** WHERE column IS NULL */
    public MyBatisDelete whereIsNull(String column) {
        return where(column, Op.IS_NULL, null);
    }

    /** WHERE column IS NOT NULL */
    public MyBatisDelete whereIsNotNull(String column) {
        return where(column, Op.IS_NOT_NULL, null);
    }

    // ---------- Optimistic lock ----------

    /**
     * Optimistic kilid: DELETE ... WHERE &lt;sizin şərtləriniz&gt; AND versionColumn = expectedVersion.
     * Heç bir sətir silinməsə (başqası artıq dəyişib və ya silib) execute() OptimisticLockException atır.
     * expectedVersion null olarsa - digər WHERE dəyərləri kimi - InvalidQueryException.
     * Ən azı bir başqa where(...) (adətən id) məcburidir.
     */
    public MyBatisDelete optimisticLock(String versionColumn, Object expectedVersion) {
        if (this.versionColumn != null) {
            throw new IllegalStateException("DELETE " + table + ": optimisticLock artıq verilib (" + versionOriginal + ")");
        }
        this.versionColumn = WriteSupport.column(table, versionColumn);
        this.versionOriginal = versionColumn;
        this.expectedVersion = expectedVersion;
        return this;
    }

    // ---------- build / execute ----------

    /** Statement-i qurur və yoxlayır (icra etmir). Qaydalar pozulubsa InvalidQueryException. */
    public WriteStatement build() {
        if (conditions.isEmpty()) {
            throw new InvalidQueryException("DELETE " + table
                    + ": WHERE şərti yoxdur. Bütün cədvəli silmək qadağandır; where(...) əlavə edin.");
        }
        List<Condition> allConditions = new ArrayList<>(conditions);
        if (versionColumn != null) {
            allConditions.add(new Condition(versionOriginal, versionColumn, Op.EQUAL, expectedVersion));
        }
        List<String> missing = new ArrayList<>();
        for (Condition condition : allConditions) {
            if (!condition.hasValue()) {
                missing.add(condition.original);
            }
        }
        if (!missing.isEmpty()) {
            throw new InvalidQueryException("DELETE " + table + ": WHERE şərtinin dəyəri boşdur: " + missing
                    + ". Heç bir sətir silinmədi. NULL yoxlamaq üçün whereIsNull(...) istifadə edin.");
        }

        LinkedHashMap<String, Object> params = new LinkedHashMap<>();
        StringBuilder sql = new StringBuilder("DELETE FROM ").append(quotedTable).append(" WHERE ");
        for (int c = 0; c < allConditions.size(); c++) {
            sql.append(c > 0 ? " AND " : "").append(allConditions.get(c).render(params));
        }
        return new WriteStatement("delete", sql.toString(), params);
    }

    /** Default SqlSession ilə (Spring-də avtomatik). Silinən sətir sayını qaytarır. */
    public int execute() {
        return execute(MyBatisQuerySession.get());
    }

    /**
     * Verilən session ilə. Spring-siz session-da commit sizin işinizdir: session.commit().
     * optimisticLock verilibsə və heç bir sətir silinməyibsə OptimisticLockException.
     *
     * <p><b>DİQQƏT:</b> bu metod sətirləri DB-dən fiziki olaraq silir, geri qaytarıla bilməz.
     */
    public int execute(SqlSession session) {
        WriteStatement statement = build();
        long start = System.nanoTime();
        int affected = session.getMapper(GenericMyBatisMapper.class).deleteDynamic(statement.toContext());
        long millis = (System.nanoTime() - start) / 1_000_000;
        SqlLogging.logDelete(table, statement.getSql(), statement.getParams(), affected, millis);
        if (versionColumn != null && affected == 0) {
            throw new OptimisticLockException(table, versionColumn, expectedVersion);
        }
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
                throw new InvalidQueryException("DELETE " + table + ": BETWEEN üçün 2 elementli siyahı lazımdır ("
                        + original + ")");
            }
            if (isSingleValueOperator() && WriteSupport.isMultiValue(value)) {
                throw new InvalidQueryException("DELETE " + table + ": '" + operator + "' tək dəyər gözləyir, siyahı üçün IN istifadə edin ("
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
