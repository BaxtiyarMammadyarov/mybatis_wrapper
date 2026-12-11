package az.mbm.wapper.tests;

import az.mbm.wapper.core.*;
import az.mbm.wapper.mapper.GenericMyBatisMapper;
import az.mbm.wapper.model.Agg;
import az.mbm.wapper.model.LockMode;
import az.mbm.wapper.model.Op;
import az.mbm.wapper.provider.DynamicSqlProvider;
import az.mbm.wapper.query.QueryContext;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.BeforeClass;
import org.junit.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Connection;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class LockingTest {

    private static String sql(MyBatisQuery query) {
        QueryContext ctx = query.getContext();
        String raw = DynamicSqlProvider.buildSelectSql(Map.of("query", ctx, "params", new HashMap<>(ctx.getParameters())));
        return SqlLogging.render(raw, ctx.getParameters());
    }

    private static void assertThrows(Class<? extends Throwable> type, String part, Runnable action) {
        try {
            action.run();
            fail(type.getSimpleName() + " gözlənilirdi");
        } catch (Throwable e) {
            assertTrue("gözlənilən " + type.getSimpleName() + ", alındı " + e, type.isInstance(e));
            assertTrue(e.getMessage(), e.getMessage().contains(part));
        }
    }

    // ================= Pessimistic: SQL =================

    @Test
    public void forUpdateIsAppendedAfterPaging() {
        assertEquals("SELECT item.id FROM item WHERE item.id = 5 LIMIT 10 OFFSET 0 FOR UPDATE",
                sql(MyBatisQuery.from("item").select("item.id").filter("item.id", Op.EQUAL, 5).page(0, 10).forUpdate()));
    }

    @Test
    public void lockVariants() {
        assertTrue(sql(MyBatisQuery.from("item").forNoKeyUpdate()).endsWith("FROM item FOR NO KEY UPDATE"));
        assertTrue(sql(MyBatisQuery.from("item").forShare().noWait()).endsWith("FOR SHARE NOWAIT"));
        assertTrue(sql(MyBatisQuery.from("item").lock(LockMode.KEY_SHARE).skipLocked()).endsWith("FOR KEY SHARE SKIP LOCKED"));
    }

    @Test
    public void joinLocksOnlyMainTableByDefault() {
        assertTrue(sql(MyBatisQuery.from("item", "t").leftJoin("owner", "o", "t.fk_owner_id", "o.id").done().forUpdate())
                .endsWith("FOR UPDATE OF t"));
        assertTrue(sql(MyBatisQuery.from("item").innerJoin("owner", "item.fk_owner_id", "owner.id").done().forUpdate())
                .endsWith("FOR UPDATE OF item"));
    }

    @Test
    public void lockOfResolvesTableNamesToAliases() {
        String s = sql(MyBatisQuery.from("item", "t").innerJoin("owner", "o", "t.fk_owner_id", "o.id").done()
                .forUpdate().lockOf("item", "owner").noWait());
        assertTrue(s, s.endsWith("FOR UPDATE OF t, o NOWAIT"));
    }

    @Test
    public void invalidLockCombinationsFail() {
        assertThrows(IllegalStateException.class, "GROUP BY", () -> az.mbm.wapper.query.LockClause.validate(
                MyBatisQuery.from("item").groupBy("item.x").agg(Agg.SUM, "item.y", "y").forUpdate().getContext()));
        assertThrows(IllegalStateException.class, "DISTINCT", () -> az.mbm.wapper.query.LockClause.validate(
                MyBatisQuery.from("item").distinct().forShare().getContext()));
        assertThrows(IllegalStateException.class, "yalnız forUpdate", () -> az.mbm.wapper.query.LockClause.validate(
                MyBatisQuery.from("item").skipLocked().getContext()));
        assertThrows(IllegalStateException.class, "yoxdur", () -> az.mbm.wapper.query.LockClause.validate(
                MyBatisQuery.from("item", "t").forUpdate().lockOf("other").getContext()));
    }

    // ================= Optimistic: SQL =================

    @Test
    public void optimisticLockIncrementsVersionAndChecksIt() {
        String s = MyBatisUpdate.table("item").set("name", "x").set("version", 99)
                .where("item.id", Op.EQUAL, 1).optimisticLock("item.version", 3).build().toDebugSql();
        assertEquals("UPDATE \"item\" SET \"name\" = 'x', \"version\" = \"version\" + 1 WHERE \"id\" = 1 AND \"version\" = 3", s);
    }

    @Test
    public void optimisticLockWithOwnToken() {
        String s = MyBatisUpdate.table("item").set("name", "x").where("id", Op.EQUAL, 1)
                .optimisticLock("modification_date", 20261211101010L, 20261212090000L).build().toDebugSql();
        assertEquals("UPDATE \"item\" SET \"name\" = 'x', \"modification_date\" = 20261212090000"
                + " WHERE \"id\" = 1 AND \"modification_date\" = 20261211101010", s);
    }

    @Test
    public void optimisticLockRules() {
        assertThrows(InvalidQueryException.class, "[version]", () -> MyBatisUpdate.table("item").set("name", "x")
                .where("id", Op.EQUAL, 1).optimisticLock("version", null).build());
        assertThrows(InvalidQueryException.class, "WHERE şərti yoxdur", () -> MyBatisUpdate.table("item").set("name", "x")
                .optimisticLock("version", 1).build());
        assertThrows(InvalidQueryException.class, "null ola bilməz", () -> MyBatisUpdate.table("item")
                .optimisticLock("version", 1, null));
        assertThrows(IllegalStateException.class, "artıq verilib", () -> MyBatisUpdate.table("item")
                .optimisticLock("version", 1).optimisticLock("version", 2));
        // yalnız version artımı da etibarlıdır (touch)
        assertEquals("UPDATE \"item\" SET \"version\" = \"version\" + 1 WHERE \"id\" = 1 AND \"version\" = 1",
                MyBatisUpdate.table("item").where("id", Op.EQUAL, 1).optimisticLock("version", 1).build().toDebugSql());
    }

    // ================= İcra: H2 (PostgreSQL rejimi) + Spring transaction =================

    private static JdbcDataSource dataSource;
    private static SqlSessionFactory springFactory;
    private static SqlSessionFactory plainFactory;

    @BeforeClass
    public static void setUp() throws Exception {
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:locking;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE item (id INT PRIMARY KEY, name VARCHAR(50), version INT NOT NULL)");
            st.execute("INSERT INTO item VALUES (1, 'a', 0), (2, 'b', 0)");
        }
        SqlSessionFactoryBean bean = new SqlSessionFactoryBean();
        bean.setDataSource(dataSource);
        springFactory = bean.getObject();
        springFactory.getConfiguration().addMapper(GenericMyBatisMapper.class);
        plainFactory = az.mbm.wapper.config.MyBatisConfiguration.buildSqlSessionFactory(dataSource);
    }

    private static MyBatisQuery lockItem(int id) {
        return MyBatisQuery.from("item").select("item.id", "item.version").filter("item.id", Op.EQUAL, id).forUpdate();
    }

    @Test
    public void springForUpdateRequiresReadWriteTransaction() {
        SqlSessionTemplate template = new SqlSessionTemplate(springFactory);
        TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));

        assertThrows(IllegalStateException.class, "@Transactional", () -> lockItem(1).execute(template));

        List<Map<String, Object>> rows = tx.execute(status -> lockItem(1).withCount().execute(template).getList());
        assertEquals(1, rows.size());

        tx.setReadOnly(true);
        assertThrows(IllegalStateException.class, "read-only", () -> tx.executeWithoutResult(s -> lockItem(1).execute(template)));
    }

    @Test
    public void plainSessionForUpdateRequiresNonAutocommit() {
        try (SqlSession auto = plainFactory.openSession(true)) {
            assertThrows(IllegalStateException.class, "autocommit", () -> lockItem(1).execute(auto));
        }
        try (SqlSession session = plainFactory.openSession()) {
            assertEquals(1, lockItem(1).execute(session).getList().size());
            session.rollback(true);
        }
    }

    @Test
    public void optimisticLockDetectsConcurrentChange() {
        try (SqlSession session = plainFactory.openSession()) {
            // iki istifadəçi eyni sətri version=0 ilə oxuyub
            int first = MyBatisUpdate.table("item").set("name", "first")
                    .where("id", Op.EQUAL, 2).optimisticLock("version", 0).execute(session);
            assertEquals(1, first);

            try {
                MyBatisUpdate.table("item").set("name", "second")
                        .where("id", Op.EQUAL, 2).optimisticLock("version", 0).execute(session);
                fail("OptimisticLockException gözlənilirdi");
            } catch (OptimisticLockException e) {
                assertEquals("item", e.getTable());
                assertEquals(0, e.getExpectedVersion());
            }

            Map<String, Object> row = MyBatisQuery.from("item").select("item.name", "item.version")
                    .filter("item.id", Op.EQUAL, 2).execute(session).getList().get(0);
            assertEquals("first", row.get("name"));
            assertEquals(1, ((Number) row.get("version")).intValue());
            session.rollback(true);
        }
    }
}
