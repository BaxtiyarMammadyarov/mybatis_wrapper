package az.mbm.wapper.core;

import az.mbm.wapper.mapper.GenericMyBatisMapper;
import org.apache.ibatis.session.SqlSession;

import java.util.*;

/**
 * INSERT qurucusu: tək sətir, çox sətir (multi-row VALUES) və böyük siyahılar üçün batch.
 *
 * <pre>
 * // Model obyekti - bütün sütunlar
 * MyBatisInsert.into(CashFlow.TABLE_NAME).row(cashFlow).execute();
 *
 * // Siyahı - 500-lük hissələrlə: INSERT ... VALUES (...), (...), ...
 * MyBatisInsert.into(CashFlow.TABLE_NAME).rows(list).batchSize(500).execute();
 *
 * // Əl ilə
 * MyBatisInsert.into(CashFlow.TABLE_NAME)
 *     .value(CashFlow.Col.ID, id)
 *     .value(CashFlow.Col.STATUS, "A")
 *     .execute();
 * </pre>
 *
 * Sətir modeli: model obyektinin bütün sahələri (null olanlar da NULL kimi) və ya Map (yalnız verilən açarlar).
 * Bir sətirdə olmayan sütun üçün DEFAULT yazılır. skipNulls() ilə null dəyərlər də DEFAULT olur
 * (DB-dəki default dəyər, məs. created_date DEFAULT now(), tətbiq olunsun deyə).
 *
 * Bir neçə statement-ə bölünən insert atomik deyil: hamısı ya heç biri üçün @Transactional istifadə edin.
 */
public final class MyBatisInsert {

    /** Default olaraq bir statement-dəki sətir sayı */
    public static final int DEFAULT_BATCH_SIZE = 500;

    private final String table;
    private final String quotedTable;
    private final List<Object> rows = new ArrayList<>();
    private final Set<String> excluded = new LinkedHashSet<>();
    private LinkedHashMap<String, Object> manualRow;
    private boolean skipNulls;
    private int batchSize = DEFAULT_BATCH_SIZE;

    private MyBatisInsert(String table) {
        this.quotedTable = WriteSupport.quotedTable(table);
        this.table = table.trim();
    }

    /** INSERT INTO table */
    public static MyBatisInsert into(String table) {
        return new MyBatisInsert(table);
    }

    /**
     * Əl ilə qurulan sətrə sütun əlavə edir. Bütün value(...) çağırışları EYNİ sətrə aiddir;
     * bir neçə sətir üçün row(Map) / rows(...) istifadə edin. Dəyər null ola bilər (NULL yazılır).
     */
    public MyBatisInsert value(String column, Object value) {
        if (manualRow == null) {
            manualRow = new LinkedHashMap<>();
            rows.add(manualRow);
        }
        manualRow.put(WriteSupport.column(table, column), value);
        return this;
    }

    /** Sətir əlavə edir: model obyekti (bütün sahələr) və ya Map (sütun -> dəyər) */
    public MyBatisInsert row(Object row) {
        if (row == null) {
            throw new InvalidQueryException(table + ": sətir null ola bilməz");
        }
        rows.add(row);
        return this;
    }

    /** Bir neçə sətir əlavə edir. Boş siyahı - heç nə insert olunmur, execute() 0 qaytarır. */
    public MyBatisInsert rows(Collection<?> rows) {
        if (rows != null) {
            for (Object row : rows) {
                row(row);
            }
        }
        return this;
    }

    /** Bu sütunlar insert olunmur (məs. DB-nin özü yaradan id / serial) */
    public MyBatisInsert exclude(String... columns) {
        for (String column : columns) {
            excluded.add(WriteSupport.column(table, column));
        }
        return this;
    }

    /** Dəyəri null olan sütunlar üçün NULL əvəzinə DEFAULT yazılır (DB default dəyəri tətbiq olunur) */
    public MyBatisInsert skipNulls() {
        this.skipNulls = true;
        return this;
    }

    /**
     * Bir statement-dəki maksimum sətir sayı (default 500). Parametr limitini (32000) keçməmək üçün
     * sütun sayına görə avtomatik azaldıla bilər.
     */
    public MyBatisInsert batchSize(int batchSize) {
        if (batchSize < 1) {
            throw new IllegalArgumentException("batchSize 1-dən kiçik ola bilməz: " + batchSize);
        }
        this.batchSize = batchSize;
        return this;
    }

    /** Statement-ləri qurur (icra etmir). Sətir yoxdursa boş siyahı. */
    public List<WriteStatement> build() {
        List<LinkedHashMap<String, Object>> data = new ArrayList<>(rows.size());
        LinkedHashSet<String> allColumns = new LinkedHashSet<>();
        for (Object row : rows) {
            LinkedHashMap<String, Object> values = WriteSupport.toRow(table, row);
            values.keySet().removeAll(excluded);
            if (skipNulls) {
                values.values().removeIf(Objects::isNull);
            }
            allColumns.addAll(values.keySet());
            data.add(values);
        }
        if (data.isEmpty()) {
            return List.of();
        }
        if (allColumns.isEmpty()) {
            throw new InvalidQueryException("INSERT " + table + ": insert olunacaq sütun yoxdur");
        }

        int rowsPerStatement = Math.max(1,
                Math.min(batchSize, WriteSupport.MAX_PARAMS_PER_STATEMENT / allColumns.size()));
        List<WriteStatement> statements = new ArrayList<>();
        for (int from = 0; from < data.size(); from += rowsPerStatement) {
            statements.add(buildStatement(data.subList(from, Math.min(data.size(), from + rowsPerStatement)),
                    allColumns));
        }
        return statements;
    }

    private WriteStatement buildStatement(List<LinkedHashMap<String, Object>> chunk, Set<String> allColumns) {
        // Bu hissədə heç bir sətirdə olmayan sütunlar yazılmır
        List<String> columns = new ArrayList<>();
        for (String column : allColumns) {
            for (Map<String, Object> row : chunk) {
                if (row.containsKey(column)) {
                    columns.add(column);
                    break;
                }
            }
        }
        if (columns.isEmpty()) {
            throw new InvalidQueryException("INSERT " + table + ": sətirlərdə insert olunacaq sütun yoxdur");
        }

        LinkedHashMap<String, Object> params = new LinkedHashMap<>();
        StringBuilder sql = new StringBuilder("INSERT INTO ").append(quotedTable).append(" (");
        for (int i = 0; i < columns.size(); i++) {
            sql.append(i > 0 ? ", " : "").append(WriteSupport.quote(columns.get(i)));
        }
        sql.append(") VALUES ");
        for (int r = 0; r < chunk.size(); r++) {
            Map<String, Object> row = chunk.get(r);
            sql.append(r > 0 ? ", (" : "(");
            for (int i = 0; i < columns.size(); i++) {
                if (i > 0) {
                    sql.append(", ");
                }
                String column = columns.get(i);
                if (row.containsKey(column)) {
                    String key = "p" + params.size();
                    params.put(key, row.get(column));
                    sql.append("#{params.").append(key).append("}");
                } else {
                    sql.append("DEFAULT");
                }
            }
            sql.append(")");
        }
        return new WriteStatement("insert", sql.toString(), params);
    }

    /** Default SqlSession ilə (Spring-də avtomatik). Insert olunan sətir sayını qaytarır. */
    public int execute() {
        return execute(MyBatisQuerySession.get());
    }

    /**
     * Verilən session ilə. Spring-siz session-da commit sizin işinizdir: session.commit().
     */
    public int execute(SqlSession session) {
        List<WriteStatement> statements = build();
        if (statements.isEmpty()) {
            return 0;
        }
        GenericMyBatisMapper mapper = session.getMapper(GenericMyBatisMapper.class);
        int total = 0;
        for (WriteStatement statement : statements) {
            long start = System.nanoTime();
            int affected = mapper.insertDynamic(statement.toContext());
            SqlLogging.logResult("insert", (System.nanoTime() - start) / 1_000_000, affected + " rows");
            total += affected;
        }
        return total;
    }
}
