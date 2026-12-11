package az.mbm.wapper.tests;

import az.mbm.wapper.core.MyBatisInsert;
import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.core.MyBatisUpdate;
import az.mbm.wapper.core.SqlLogging;
import az.mbm.wapper.model.Agg;
import az.mbm.wapper.model.Op;
import az.mbm.wapper.provider.DynamicSqlProvider;
import az.mbm.wapper.query.QueryContext;
import org.junit.Test;

import java.util.*;
import java.util.concurrent.*;

import static org.junit.Assert.*;

/**
 * Paralel sorğular bir-birinin siyahı / map / parametrlərinə qarışmır:
 * hər thread öz dəyərləri ilə sorğu qurur və SQL-də yalnız öz dəyərlərini görməlidir.
 */
public class ConcurrencyTest {

    public static class Row {
        public static final class Col {
            public static final String ID = "id";
            public static final String FK_OWNER_ID = "fk_owner_id";
        }

        private final String id;
        private final String fkOwnerId;

        Row(String id, String fkOwnerId) {
            this.id = id;
            this.fkOwnerId = fkOwnerId;
        }
    }

    private static String selectSql(MyBatisQuery query) {
        QueryContext ctx = query.getContext();
        String raw = DynamicSqlProvider.buildSelectSql(Map.of("query", ctx, "params", new HashMap<>(ctx.getParameters())));
        return SqlLogging.render(raw, ctx.getParameters());
    }

    private static String expectedSelect(int t, int i) {
        String v = "t" + t + "_" + i;
        return "SELECT t.id, t.name, SUM(t.amount) AS \"total\" FROM item t"
                + " LEFT JOIN owner o ON t.fk_owner_id = o.id AND o.status = '" + v + "'"
                + " WHERE t.code = '" + v + "' AND t.type IN ('" + v + "a', '" + v + "b')"
                + " AND (t.name LIKE '%" + v + "%' OR t.note LIKE '%" + v + "%')"
                + " AND t.d BETWEEN " + i + " AND " + (i + t)
                + " GROUP BY t.id, t.name ORDER BY t.name DESC LIMIT " + (t + 1) + " OFFSET " + (i * (t + 1));
    }

    @Test
    public void parallelBuildersDoNotShareState() throws Exception {
        int threads = 32;
        int perThread = 2_000;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<List<String>>> futures = new ArrayList<>();

        for (int t = 0; t < threads; t++) {
            final int tid = t;
            futures.add(pool.submit(() -> {
                start.await();
                List<String> errors = new ArrayList<>();
                for (int i = 0; i < perThread; i++) {
                    String v = "t" + tid + "_" + i;

                    // SELECT
                    String sql = selectSql(MyBatisQuery.from("item", "t")
                            .select("item.id", "item.name")
                            .agg(Agg.SUM, "item.amount", "total")
                            .leftJoin("owner", "o").on("t.fk_owner_id", "o.id").andOn("o.status", Op.EQUAL, v).done()
                            .filter("t.code", Op.EQUAL, v)
                            .filter("t.type", Op.IN, List.of(v + "a", v + "b"))
                            .orFilter("s", "t.name", Op.LIKE, "%" + v + "%")
                            .orFilter("s", "t.note", Op.LIKE, "%" + v + "%")
                            .between("t.d", i, i + tid)
                            .groupBy("t.id", "t.name")
                            .orderBy(List.of(Map.of("name", "desc")))
                            .page(i, tid + 1));
                    if (!sql.equals(expectedSelect(tid, i))) {
                        errors.add("select " + v + ": " + sql);
                    }

                    // INSERT (model sahələrinin keşi paralel doldurulur)
                    String ins = MyBatisInsert.into("row")
                            .rows(List.of(new Row(v, "o" + v), new Row(v + "x", null)))
                            .build().get(0).toDebugSql();
                    String expIns = "INSERT INTO \"row\" (\"id\", \"fk_owner_id\") VALUES ('" + v + "', 'o" + v
                            + "'), ('" + v + "x', NULL)";
                    if (!ins.equals(expIns)) {
                        errors.add("insert " + v + ": " + ins);
                    }

                    // UPDATE
                    String upd = MyBatisUpdate.table("row").set("fk_owner_id", v)
                            .where("id", Op.EQUAL, v).build().toDebugSql();
                    if (!upd.equals("UPDATE \"row\" SET \"fk_owner_id\" = '" + v + "' WHERE \"id\" = '" + v + "'")) {
                        errors.add("update " + v + ": " + upd);
                    }
                }
                return errors;
            }));
        }
        start.countDown();

        List<String> allErrors = new ArrayList<>();
        for (Future<List<String>> f : futures) {
            allErrors.addAll(f.get(2, TimeUnit.MINUTES));
        }
        pool.shutdown();
        assertTrue(allErrors.size() + " qarışıq sorğu, məs: " + allErrors.stream().limit(3).toList(), allErrors.isEmpty());
    }
}
