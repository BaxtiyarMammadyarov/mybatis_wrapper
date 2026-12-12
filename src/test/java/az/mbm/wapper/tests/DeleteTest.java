package az.mbm.wapper.tests;

import az.mbm.wapper.core.InvalidQueryException;
import az.mbm.wapper.core.MyBatisDelete;
import az.mbm.wapper.core.OptimisticLockException;
import az.mbm.wapper.core.WriteStatement;
import az.mbm.wapper.model.Op;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.BeforeClass;
import org.junit.Test;

import java.sql.Connection;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class DeleteTest {

    private static void assertInvalid(String expectedPart, Runnable action) {
        try {
            action.run();
            fail("InvalidQueryException gözlənilirdi");
        } catch (InvalidQueryException e) {
            assertTrue(e.getMessage(), e.getMessage().contains(expectedPart));
        }
    }

    // ================= SQL qurulması =================

    @Test
    public void deleteWithAllConditions() {
        WriteStatement s = MyBatisDelete.from("item")
                .where("item.id", Op.EQUAL, "id1")
                .where("fk_group_id", Op.IN, List.of("g1", "g2"))
                .where("price", Op.BETWEEN, new int[]{1, 5})
                .whereIsNull("address_2")
                .whereIsNotNull("item.status")
                .build();
        assertEquals("DELETE FROM \"item\" WHERE \"id\" = 'id1' AND \"fk_group_id\" IN ('g1', 'g2')"
                + " AND \"price\" BETWEEN 1 AND 5 AND \"address_2\" IS NULL AND \"status\" IS NOT NULL",
                s.toDebugSql());
        assertEquals("delete", s.getKind());
    }

    @Test
    public void deleteWithoutWhereFails() {
        assertInvalid("WHERE şərti yoxdur", () -> MyBatisDelete.from("item").build());
    }

    @Test
    public void deleteFailsWhenAnyConditionValueIsMissingAndListsAll() {
        assertInvalid("[item.id, fk_group_id, price]", () -> MyBatisDelete.from("item")
                .where("item.id", Op.EQUAL, null)
                .where("fk_group_id", Op.IN, List.of())
                .where("price", Op.BETWEEN, Arrays.asList(1, null))
                .build());
    }

    @Test
    public void deleteRejectsWrongValueShapes() {
        assertInvalid("tək dəyər", () -> MyBatisDelete.from("item").where("id", Op.EQUAL, List.of(1, 2)));
        assertInvalid("2 elementli", () -> MyBatisDelete.from("item").where("id", Op.BETWEEN, List.of(1, 2, 3)));
        assertInvalid("aid deyil", () -> MyBatisDelete.from("item").where("other.id", Op.EQUAL, 1));
    }

    // ================= Optimistic lock: SQL =================

    @Test
    public void optimisticLockAppendsVersionCondition() {
        String s = MyBatisDelete.from("item").where("id", Op.EQUAL, 1)
                .optimisticLock("version", 3).build().toDebugSql();
        assertEquals("DELETE FROM \"item\" WHERE \"id\" = 1 AND \"version\" = 3", s);
    }

    @Test
    public void optimisticLockRules() {
        assertInvalid("[version]", () -> MyBatisDelete.from("item")
                .where("id", Op.EQUAL, 1).optimisticLock("version", null).build());
        assertInvalid("WHERE şərti yoxdur", () -> MyBatisDelete.from("item").optimisticLock("version", 1).build());
        try {
            MyBatisDelete.from("item").optimisticLock("version", 1).optimisticLock("version", 2);
            fail("IllegalStateException gözlənilirdi");
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("artıq verilib"));
        }
    }

    // ================= İcra: H2 (PostgreSQL rejimi) =================

    private static JdbcDataSource dataSource;
    private static SqlSessionFactory plainFactory;

    @BeforeClass
    public static void setUp() throws Exception {
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:deletetest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE item (id INT PRIMARY KEY, name VARCHAR(50), version INT NOT NULL)");
            st.execute("INSERT INTO item VALUES (1, 'a', 0), (2, 'b', 0), (3, 'c', 0)");
        }
        plainFactory = az.mbm.wapper.config.MyBatisConfiguration.buildSqlSessionFactory(dataSource);
    }

    @Test
    public void deletesMatchingRowsAndReturnsAffectedCount() {
        try (SqlSession session = plainFactory.openSession()) {
            int affected = MyBatisDelete.from("item").where("id", Op.EQUAL, 1).execute(session);
            assertEquals(1, affected);

            long remaining = countRows(session);
            assertEquals(2, remaining);
            session.rollback(true);
        }
    }

    @Test
    public void optimisticLockDetectsConcurrentChangeOnDelete() {
        try (SqlSession session = plainFactory.openSession()) {
            // başqası sətri artıq silib / dəyişib, version artıq uyğun gəlmir
            try {
                MyBatisDelete.from("item").where("id", Op.EQUAL, 2).optimisticLock("version", 99).execute(session);
                fail("OptimisticLockException gözlənilirdi");
            } catch (OptimisticLockException e) {
                assertEquals("item", e.getTable());
                assertEquals(99, e.getExpectedVersion());
            }

            // sətir hələ də durur, silinmədi
            assertEquals(3, countRows(session));
            session.rollback(true);
        }
    }

    private static long countRows(SqlSession session) {
        return az.mbm.wapper.core.MyBatisQuery.from("item").select("item.id").execute(session).getList().size();
    }
}
