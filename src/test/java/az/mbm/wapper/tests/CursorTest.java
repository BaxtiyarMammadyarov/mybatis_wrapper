package az.mbm.wapper.tests;

import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.core.QueryCursor;
import az.mbm.wapper.core.Row;
import az.mbm.wapper.mapper.GenericMyBatisMapper;
import az.mbm.wapper.model.Op;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.BeforeClass;
import org.junit.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.Assert.*;

public class CursorTest {

    /** fetchSize-dan (1000) çox sətir: cursor bir neçə hissə ilə oxumalıdır */
    private static final int ROWS = 2500;

    record Flow(long id, BigDecimal amount, String status) {
    }

    private static JdbcDataSource dataSource;
    private static SqlSessionFactory plainFactory;
    private static SqlSessionFactory springFactory;

    @BeforeClass
    public static void setUp() throws Exception {
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:cursortest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE flow (id BIGINT PRIMARY KEY, amount NUMERIC(10,2), status VARCHAR(1))");
            st.execute("INSERT INTO flow SELECT \"X\", \"X\" * 1.5, CASE WHEN MOD(\"X\", 2) = 0 THEN 'A' ELSE 'D' END"
                    + " FROM SYSTEM_RANGE(1, " + ROWS + ")");
        }
        plainFactory = az.mbm.wapper.config.MyBatisConfiguration.buildSqlSessionFactory(dataSource);

        SqlSessionFactoryBean bean = new SqlSessionFactoryBean();
        bean.setDataSource(dataSource);
        springFactory = bean.getObject();
        springFactory.getConfiguration().addMapper(GenericMyBatisMapper.class);
    }

    private static MyBatisQuery flows() {
        return MyBatisQuery.from("flow", "f")
                .select("f.id", "f.amount", "f.status")
                .orderBy("f.id", "ASC");
    }

    @Test
    public void cursorWithClassIteratesAllRowsAndClosesInTryWithResources() {
        try (SqlSession session = plainFactory.openSession()) {
            QueryCursor<Flow> outside;
            long sum = 0;
            long expectedId = 1;
            try (QueryCursor<Flow> cursor = flows().cursor(session, Flow.class)) {
                outside = cursor;
                assertTrue(cursor.isOpen());
                for (Flow flow : cursor) {
                    assertEquals(expectedId++, flow.id());
                    sum += flow.id();
                }
                assertEquals(ROWS, cursor.getFetchedCount());
                assertTrue(cursor.isConsumed());
            }
            assertFalse(outside.isOpen());
            assertEquals((long) ROWS * (ROWS + 1) / 2, sum);
        }
    }

    @Test
    public void cursorMapsRowsLazily() {
        AtomicInteger mapped = new AtomicInteger();
        try (SqlSession session = plainFactory.openSession();
             QueryCursor<Flow> cursor = flows().cursor(session, row -> {
                 mapped.incrementAndGet();
                 return new Flow(row.getLong("id"), row.getBigDecimal("amount"), row.getString("status"));
             })) {
            Iterator<Flow> it = cursor.iterator();
            assertEquals(0, mapped.get());           // açılanda heç nə çevrilmir

            Flow first = it.next();
            assertEquals(1, mapped.get());           // yalnız oxunan sətir
            assertEquals(new BigDecimal("1.50"), first.amount());
            assertEquals("D", first.status());

            it.next();
            assertEquals(2, mapped.get());
        }                                            // tam oxunmadan bağlamaq təhlükəsizdir
    }

    @Test
    public void rowCursorAndFiltersAndPaging() {
        try (SqlSession session = plainFactory.openSession();
             QueryCursor<Row> cursor = flows().filter("f.status", Op.EQUAL, "A").page(1, 10).cursor(session)) {
            List<Long> ids = new ArrayList<>();
            for (Row row : cursor) {
                ids.add(row.getLong("id"));
            }
            assertEquals(10, ids.size());
            assertEquals(Long.valueOf(22), ids.get(0));   // 2-ci səhifə: 11-ci cüt ədəd
        }
    }

    @Test
    public void streamClosesCursor() {
        try (SqlSession session = plainFactory.openSession()) {
            QueryCursor<Flow> cursor = flows().cursor(session, Flow.class);
            long active;
            try (Stream<Flow> stream = cursor.stream()) {
                active = stream.filter(f -> f.status().equals("A")).count();
            }
            assertEquals(ROWS / 2, active);
            assertFalse(cursor.isOpen());
        }
    }

    @Test
    public void cursorCanBeIteratedOnlyOnce() {
        try (SqlSession session = plainFactory.openSession();
             QueryCursor<Row> cursor = flows().cursor(session)) {
            cursor.iterator();
            try {
                cursor.iterator();
                fail("IllegalStateException gözlənilirdi");
            } catch (IllegalStateException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("bir dəfə"));
            }
        }
    }

    @Test
    public void forEachProcessesAllRowsAndReturnsCount() {
        try (SqlSession session = plainFactory.openSession()) {
            List<Flow> active = new ArrayList<>();
            long n = flows().filter("f.status", Op.EQUAL, "A").forEach(session, Flow.class, active::add);
            assertEquals(ROWS / 2, n);
            assertEquals(ROWS / 2, active.size());

            AtomicInteger rows = new AtomicInteger();
            assertEquals(ROWS, flows().forEach(session, row -> rows.incrementAndGet()));
            assertEquals(ROWS, rows.get());

            List<String> statuses = new ArrayList<>();
            flows().page(0, 3).forEach(session, row -> row.getString("status"), statuses::add);
            assertEquals(List.of("D", "A", "D"), statuses);
        }
    }

    @Test
    public void forEachClosesCursorWhenActionFails() {
        try (SqlSession session = plainFactory.openSession()) {
            try {
                flows().forEach(session, Flow.class, f -> {
                    if (f.id() == 5) {
                        throw new IllegalArgumentException("stop");
                    }
                });
                fail("xəta gözlənilirdi");
            } catch (IllegalArgumentException e) {
                assertEquals("stop", e.getMessage());
            }
            // session istifadə oluna bilir: əvvəlki cursor bağlanıb
            assertEquals(ROWS, flows().forEach(session, row -> { }));
        }
    }

    @Test
    public void springCursorRequiresTransactionButAllowsReadOnly() {
        SqlSessionTemplate template = new SqlSessionTemplate(springFactory);
        TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));

        try {
            flows().cursor(template, Flow.class);
            fail("IllegalStateException gözlənilirdi");
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("@Transactional"));
        }

        tx.setReadOnly(true);
        Long count = tx.execute(status -> flows().forEach(template, Flow.class, f -> { }));
        assertEquals(Long.valueOf(ROWS), count);

        Long sum = tx.execute(status -> {
            try (QueryCursor<Flow> cursor = flows().cursor(template, Flow.class)) {
                long s = 0;
                for (Flow f : cursor) {
                    s += f.id();
                }
                return s;
            }
        });
        assertEquals(Long.valueOf((long) ROWS * (ROWS + 1) / 2), sum);
    }
}
