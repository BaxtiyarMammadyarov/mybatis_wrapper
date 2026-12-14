package az.mbm.wapper.tests;

import az.mbm.wapper.core.DtoMapper;
import az.mbm.wapper.core.DtoMappingException;
import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.core.Row;
import az.mbm.wapper.core.SelectResult;
import az.mbm.wapper.core.SelectTable;
import az.mbm.wapper.model.Agg;
import az.mbm.wapper.model.Op;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.Assert.*;

public class DtoMappingTest {

    // ================= DTO-lar =================

    enum Status { A, D }

    record CashFlowRecord(String id, BigDecimal totalPrice, int qty, Long operationDate,
                          LocalDateTime createdAt, Status status) {
    }

    static class BaseDto {
        private String id;

        String getId() {
            return id;
        }
    }

    /** Lombok @Data / @NoArgsConstructor kimi: parametrsiz konstruktor + sahələr, tiplər DB-dən fərqli */
    static class CashFlowBean extends BaseDto {
        private Double totalPrice;      // DB: numeric
        private Integer qty;
        private long fkItemId;          // DB: fk_item_id, primitiv
        private LocalDate createdAt;    // DB: timestamp
        private boolean active;
        private String notInResult = "default";
        private static String IGNORED_STATIC = "x";

        private CashFlowBean() {
        }
    }

    static class NoDefaultConstructor {
        private final String id;

        NoDefaultConstructor(String id) {
            this.id = id;
        }
    }

    record Summary(String status, long rowCount, BigDecimal total) {
    }

    // ================= DB =================

    private static SqlSessionFactory factory;
    private static SqlSession session;

    @BeforeClass
    public static void setUp() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:dtomapping;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE cash_flow (id VARCHAR(20) PRIMARY KEY, total_price NUMERIC(10,2), qty INT,"
                    + " operation_date BIGINT, created_at TIMESTAMP, status VARCHAR(1), active BOOLEAN, fk_item_id INT,"
                    + " note VARCHAR(20))");
            st.execute("INSERT INTO cash_flow VALUES"
                    + " ('cf1', 10.50, 2, 20260911154600, TIMESTAMP '2026-09-11 15:46:00', 'A', TRUE, 7, 'abc'),"
                    + " ('cf2', 4.25, 1, 20260912100000, TIMESTAMP '2026-09-12 10:00:00', 'A', FALSE, 8, '12'),"
                    + " ('cf3', 1.00, NULL, NULL, NULL, 'D', NULL, NULL, NULL)");
        }
        factory = az.mbm.wapper.config.MyBatisConfiguration.buildSqlSessionFactory(dataSource);
        session = factory.openSession();
    }

    @AfterClass
    public static void tearDown() {
        session.close();
    }

    private static MyBatisQuery allFlows() {
        return MyBatisQuery.from("cash_flow")
                .select("cash_flow.id", "cash_flow.total_price", "cash_flow.qty", "cash_flow.operation_date",
                        "cash_flow.created_at", "cash_flow.status", "cash_flow.active", "cash_flow.fk_item_id")
                .orderBy("cash_flow.id", "ASC");
    }

    // ================= Funksiya ilə =================

    @Test
    public void executeAsFunctionMapsEveryRowWithTypedGetters() {
        List<CashFlowRecord> list = allFlows().executeAs(session, row -> new CashFlowRecord(
                row.getString("id"),
                row.getBigDecimal("totalPrice"),
                row.getInteger("qty") == null ? 0 : row.getInteger("qty"),
                row.getLong("operation_date"),          // snake_case açar da tapılır
                row.getLocalDateTime("createdAt"),
                Status.valueOf(row.getString("status"))));

        assertEquals(3, list.size());
        CashFlowRecord first = list.get(0);
        assertEquals("cf1", first.id());
        assertEquals(new BigDecimal("10.50"), first.totalPrice());
        assertEquals(2, first.qty());
        assertEquals(Long.valueOf(20260911154600L), first.operationDate());
        assertEquals(LocalDateTime.of(2026, 9, 11, 15, 46), first.createdAt());
        assertEquals(Status.A, first.status());
        assertNull(list.get(2).operationDate());
    }

    @Test
    public void executeAsAcceptsMethodReference() {
        List<String> ids = allFlows().executeAs(session, DtoMappingTest::describe);
        assertEquals(List.of("cf1:A", "cf2:A", "cf3:D"), ids);
    }

    private static String describe(Row row) {
        return row.getString("id") + ":" + row.getString("status");
    }

    // ================= Sinif ilə =================

    @Test
    public void executeAsRecordConvertsTypes() {
        List<CashFlowRecord> list = allFlows().executeAs(session, CashFlowRecord.class);

        assertEquals(3, list.size());
        assertEquals(new CashFlowRecord("cf1", new BigDecimal("10.50"), 2, 20260911154600L,
                LocalDateTime.of(2026, 9, 11, 15, 46), Status.A), list.get(0));
        // NULL sütunlar: obyekt -> null, primitiv -> 0
        CashFlowRecord third = list.get(2);
        assertEquals(0, third.qty());
        assertNull(third.operationDate());
        assertNull(third.createdAt());
        assertEquals(Status.D, third.status());
    }

    @Test
    public void executeAsBeanFillsFieldsIncludingSuperclassAndConvertsTypes() {
        List<CashFlowBean> list = allFlows().executeAs(session, CashFlowBean.class);

        CashFlowBean first = list.get(0);
        assertEquals("cf1", first.getId());
        assertEquals(10.5, first.totalPrice, 0.0001);
        assertEquals(Integer.valueOf(2), first.qty);
        assertEquals(7L, first.fkItemId);
        assertEquals(LocalDate.of(2026, 9, 11), first.createdAt);
        assertTrue(first.active);
        assertEquals("default", first.notInResult);

        CashFlowBean third = list.get(2);
        assertNull(third.qty);
        assertEquals(0L, third.fkItemId);
        assertFalse(third.active);
    }

    @Test
    public void executeAsScalarTypeForSingleColumn() {
        List<String> ids = MyBatisQuery.from("cash_flow").select("cash_flow.id")
                .orderBy("cash_flow.id", "ASC").executeAs(session, String.class);
        assertEquals(List.of("cf1", "cf2", "cf3"), ids);

        Optional<Long> count = MyBatisQuery.from("cash_flow")
                .agg(Agg.COUNT, "cash_flow.id", "cnt").executeOne(session, Long.class);
        assertEquals(Optional.of(3L), count);

        // Bütün sütunları NULL olan sətir (MAX boş nəticədə) -> Optional.empty()
        Optional<BigDecimal> max = MyBatisQuery.from("cash_flow")
                .agg(Agg.MAX, "cash_flow.total_price", "maxPrice")
                .filter("cash_flow.status", Op.EQUAL, "X")
                .executeOne(session, BigDecimal.class);
        assertFalse(max.isPresent());
    }

    @Test
    public void scalarTypeWithManyColumnsFails() {
        DtoMappingException e = assertThrows(DtoMappingException.class,
                () -> allFlows().executeAs(session, String.class));
        assertTrue(e.getMessage(), e.getMessage().contains("skalyar"));
    }

    @Test
    public void aggregateQueryMapsToRecord() {
        List<Summary> list = MyBatisQuery.from("cash_flow")
                .select("cash_flow.status")
                .agg(Agg.COUNT, "cash_flow.id", "rowCount")
                .agg(Agg.SUM, "cash_flow.total_price", "total")
                .groupBy("cash_flow.status")
                .orderBy("cash_flow.status", "ASC")
                .executeAs(session, Summary.class);

        assertEquals(2, list.size());
        assertEquals("A", list.get(0).status());
        assertEquals(2L, list.get(0).rowCount());
        assertEquals(0, new BigDecimal("14.75").compareTo(list.get(0).total()));
    }

    @Test
    public void mapToMapReturnsRow() {
        List<Map> rows = allFlows().executeAs(session, Map.class);
        assertTrue(rows.get(0) instanceof Row);
        assertEquals("cf1", rows.get(0).get("id"));
    }

    // ================= Tək nəticə =================

    @Test
    public void executeOneReturnsOptional() {
        Optional<CashFlowRecord> found = allFlows().filter("cash_flow.id", Op.EQUAL, "cf2")
                .executeOne(session, CashFlowRecord.class);
        assertTrue(found.isPresent());
        assertEquals("cf2", found.get().id());

        Optional<String> byFunction = allFlows().filter("cash_flow.id", Op.EQUAL, "cf2")
                .executeOne(session, row -> row.getString("status"));
        assertEquals(Optional.of("A"), byFunction);

        assertFalse(allFlows().filter("cash_flow.id", Op.EQUAL, "none")
                .executeOne(session, CashFlowRecord.class).isPresent());
    }

    @Test
    public void executeOneWithManyRowsFails() {
        TooManyResultsException e = assertThrows(TooManyResultsException.class,
                () -> allFlows().filter("cash_flow.status", Op.EQUAL, "A").executeOne(session, CashFlowRecord.class));
        assertTrue(e.getMessage(), e.getMessage().contains("birdən çox"));
    }

    // ================= SelectTable =================

    @Test
    public void selectTableMapsListAndKeepsCount() {
        SelectTable result = allFlows().page(0, 2).withCount().execute(session);

        SelectResult<CashFlowRecord> byClass = result.mapTo(CashFlowRecord.class);
        SelectResult<String> byFunction = result.mapTo(row -> row.getString("id"));

        assertEquals(2, byClass.getList().size());
        assertEquals(3, byClass.getTotalCount());
        assertEquals(List.of("cf1", "cf2"), byFunction.getList());
        assertEquals(3, byFunction.getTotalCount());
        // getList() elementləri Row-dur, köhnə Map istifadəsi dəyişmir
        assertTrue(result.getList().get(0) instanceof Row);

        // withCount() olmadan totalCount = siyahının ölçüsü
        assertEquals(3, allFlows().execute(session).mapTo(CashFlowRecord.class).getTotalCount());
    }

    // ================= Xətalar =================

    @Test
    public void classWithoutNoArgConstructorFails() {
        DtoMappingException e = assertThrows(DtoMappingException.class,
                () -> allFlows().executeAs(session, NoDefaultConstructor.class));
        assertTrue(e.getMessage(), e.getMessage().contains("parametrsiz konstruktor"));
    }

    @Test
    public void conversionErrorsNameTheColumn() {
        Row row = new Row(Map.of("note", "abc", "price", new BigDecimal("1.5")));

        DtoMappingException notNumber = assertThrows(DtoMappingException.class, () -> row.getLong("note"));
        assertTrue(notNumber.getMessage(), notNumber.getMessage().contains("'note'"));

        DtoMappingException lossy = assertThrows(DtoMappingException.class, () -> row.getInteger("price"));
        assertTrue(lossy.getMessage(), lossy.getMessage().contains("dəqiqlik"));

        assertNull(row.getLong("missing"));
    }

    record Item(Integer qty, String note) {
    }

    @Test
    public void dtoMapperWorksOnPlainMapsAndSnakeCaseKeys() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("QTY", "5");            // mətn -> Integer, böyük hərf
        raw.put("note", 12);            // ədəd -> String
        raw.put("unknown_column", 1);   // DTO-da yoxdur -> atlanır
        assertEquals(new Item(5, "12"), DtoMapper.map(raw, Item.class));
        assertEquals(new Item(null, null), DtoMapper.map(new HashMap<>(), Item.class));
        assertEquals(new Item(null, null), DtoMapper.map(null, Item.class));
    }

    private static <E extends Throwable> E assertThrows(Class<E> type, Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) {
                return type.cast(t);
            }
            throw new AssertionError("Gözlənilən: " + type.getSimpleName() + ", alındı: " + t, t);
        }
        throw new AssertionError(type.getSimpleName() + " gözlənilirdi");
    }
}
