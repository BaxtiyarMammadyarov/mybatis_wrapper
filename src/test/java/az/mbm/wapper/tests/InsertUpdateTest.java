package az.mbm.wapper.tests;

import az.mbm.wapper.core.InvalidQueryException;
import az.mbm.wapper.core.MyBatisInsert;
import az.mbm.wapper.core.MyBatisUpdate;
import az.mbm.wapper.core.WriteStatement;
import az.mbm.wapper.model.Op;
import org.junit.Test;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.Assert.*;

public class InsertUpdateTest {

    /** Generasiya olunmuş modelə bənzər sinif */
    public static class Item {
        public static final String TABLE_NAME = "item";
        public static final String ID = "item.id";
        public static final String STATUS = "item.status";

        public static final class Col {
            public static final String ID = "id";
            public static final String FK_GROUP_ID = "fk_group_id";
            public static final String PRICE = "price";
            public static final String STATUS = "status";
            public static final String ADDRESS_2 = "address_2";
        }

        private String id;
        private String fkGroupId;
        private BigDecimal price;
        private String status;
        private String address2;      // Col-da address_2 -> camelToSnake ilə tapılmazdı
        private transient String temp;

        Item(String id, String fkGroupId, BigDecimal price, String status) {
            this.id = id;
            this.fkGroupId = fkGroupId;
            this.price = price;
            this.status = status;
        }
    }

    private static Item item(int i) {
        return new Item("id" + i, "g" + i, new BigDecimal(i + ".50"), "A");
    }

    private static void assertInvalid(String expectedPart, Runnable action) {
        try {
            action.run();
            fail("InvalidQueryException gözlənilirdi");
        } catch (InvalidQueryException e) {
            assertTrue(e.getMessage(), e.getMessage().contains(expectedPart));
        }
    }

    // ================= INSERT =================

    @Test
    public void insertsAllModelFieldsIncludingNulls() {
        List<WriteStatement> s = MyBatisInsert.into(Item.TABLE_NAME).row(item(1)).build();
        assertEquals(1, s.size());
        assertEquals("INSERT INTO \"item\" (\"id\", \"fk_group_id\", \"price\", \"status\", \"address_2\") "
                + "VALUES ('id1', 'g1', 1.50, 'A', NULL)", s.get(0).toDebugSql());
    }

    @Test
    public void skipNullsUsesDbDefaultAndDropsColumnsMissingEverywhere() {
        Item a = item(1);
        Item b = item(2);
        b.status = null;
        String sql = MyBatisInsert.into(Item.TABLE_NAME).rows(List.of(a, b)).skipNulls().build().get(0).toDebugSql();
        assertEquals("INSERT INTO \"item\" (\"id\", \"fk_group_id\", \"price\", \"status\") "
                + "VALUES ('id1', 'g1', 1.50, 'A'), ('id2', 'g2', 2.50, DEFAULT)", sql);
    }

    @Test
    public void multiRowInsertIsSplitIntoBatches() {
        List<Item> items = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            items.add(item(i));
        }
        List<WriteStatement> s = MyBatisInsert.into(Item.TABLE_NAME).rows(items).exclude(Item.Col.ADDRESS_2)
                .batchSize(3).build();
        assertEquals(3, s.size());
        assertEquals(12, s.get(0).getParams().size());   // 3 sətir x 4 sütun
        assertEquals(4, s.get(2).getParams().size());    // sonuncu: 1 sətir
        assertTrue(s.get(2).toDebugSql().endsWith("VALUES ('id6', 'g6', 6.50, 'A')"));
    }

    @Test
    public void batchIsLimitedByParameterCount() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < 20_000; i++) {
            rows.add(Map.of("id", i, "status", "A"));
        }
        List<WriteStatement> s = MyBatisInsert.into("item").rows(rows).batchSize(100_000).build();
        assertEquals(2, s.size());                       // 32000 / 2 = 16000 sətir
        assertEquals(32_000, s.get(0).getParams().size());
    }

    @Test
    public void mapRowsAcceptQualifiedCamelAndUpperKeysAndUseDefaultForMissing() {
        Map<String, Object> r1 = new LinkedHashMap<>();
        r1.put(Item.ID, "a");                // item.id
        r1.put("fkGroupId", "g");            // select nəticəsindən gələn camelCase
        Map<String, Object> r2 = new LinkedHashMap<>();
        r2.put("ID", "b");
        r2.put(Item.Col.STATUS, null);
        String sql = MyBatisInsert.into("item").row(r1).row(r2).build().get(0).toDebugSql();
        assertEquals("INSERT INTO \"item\" (\"id\", \"fk_group_id\", \"status\") "
                + "VALUES ('a', 'g', DEFAULT), ('b', DEFAULT, NULL)", sql);
    }

    @Test
    public void manualValuesBuildOneRow() {
        String sql = MyBatisInsert.into("backlog.user")
                .value("id", 1).value("user.full_name", "O'Brien").value("order", 3)
                .build().get(0).toDebugSql();
        assertEquals("INSERT INTO \"backlog\".\"user\" (\"id\", \"full_name\", \"order\") VALUES (1, 'O''Brien', 3)", sql);
    }

    @Test
    public void insertRejectsUnsafeOrForeignColumns() {
        assertInvalid("Yanlış sütun adı", () -> MyBatisInsert.into("item").row(Map.of("id) VALUES (1); --", 1)).build());
        assertInvalid("aid deyil", () -> MyBatisInsert.into("item").value("other.id", 1));
        assertInvalid("Yanlış cədvəl adı", () -> MyBatisInsert.into("item; drop table x"));
        assertInvalid("Map və ya model", () -> MyBatisInsert.into("item").row("text").build());
        assertInvalid("iki dəfə", () -> MyBatisInsert.into("item").row(Map.of("id", 1, "item.id", 2)).build());
    }

    @Test
    public void emptyInsertBuildsNothing() {
        assertTrue(MyBatisInsert.into("item").rows(List.of()).build().isEmpty());
        assertTrue(MyBatisInsert.into("item").rows(null).build().isEmpty());
        assertInvalid("sütun yoxdur", () -> MyBatisInsert.into("item").row(Map.of()).build());
    }

    // ================= UPDATE =================

    @Test
    public void updateWithAllConditions() {
        WriteStatement s = MyBatisUpdate.table(Item.TABLE_NAME)
                .set(Item.Col.STATUS, "D")
                .set(Item.Col.PRICE, null)
                .where(Item.ID, Op.EQUAL, "id1")
                .where(Item.Col.FK_GROUP_ID, Op.IN, List.of("g1", "g2"))
                .where("price", Op.BETWEEN, new int[]{1, 5})
                .whereIsNull(Item.Col.ADDRESS_2)
                .whereIsNotNull(Item.STATUS)
                .build();
        assertEquals("UPDATE \"item\" SET \"status\" = 'D', \"price\" = NULL WHERE \"id\" = 'id1'"
                + " AND \"fk_group_id\" IN ('g1', 'g2') AND \"price\" BETWEEN 1 AND 5"
                + " AND \"address_2\" IS NULL AND \"status\" IS NOT NULL", s.toDebugSql());
    }

    @Test
    public void updateWithoutWhereFails() {
        assertInvalid("WHERE şərti yoxdur", () -> MyBatisUpdate.table("item").set("status", "D").build());
    }

    @Test
    public void updateFailsWhenAnyConditionValueIsMissingAndListsAll() {
        assertInvalid("[item.id, fk_group_id, price, status]", () -> MyBatisUpdate.table("item")
                .set("status", "D")
                .where(Item.ID, Op.EQUAL, null)
                .where("fk_group_id", Op.IN, List.of())
                .where("price", Op.BETWEEN, Arrays.asList(1, null))
                .where("status", Op.EQUAL, "  ")
                .where("address_2", Op.EQUAL, "ok")
                .build());
        assertInvalid("[fk_group_id]", () -> MyBatisUpdate.table("item").set("status", "D")
                .where("id", Op.EQUAL, 1)
                .where("fk_group_id", Op.IN, Arrays.asList("g1", null))
                .build());
    }

    @Test
    public void updateWithoutSetFails() {
        assertInvalid("yenilənəcək sütun yoxdur", () -> MyBatisUpdate.table("item")
                .setIfNotNull("status", null).where("id", Op.EQUAL, 1).build());
    }

    @Test
    public void updateRejectsWrongValueShapes() {
        assertInvalid("tək dəyər", () -> MyBatisUpdate.table("item").where("id", Op.EQUAL, List.of(1, 2)));
        assertInvalid("2 elementli", () -> MyBatisUpdate.table("item").where("id", Op.BETWEEN, List.of(1, 2, 3)));
        assertInvalid("aid deyil", () -> MyBatisUpdate.table("item").where("other.id", Op.EQUAL, 1));
    }

    @Test
    public void setAllWithExcludeSkipNullsAndExplicitOverride() {
        Item i = item(1);
        i.fkGroupId = null;
        WriteStatement s = MyBatisUpdate.table(Item.TABLE_NAME)
                .setAll(i)
                .exclude(Item.Col.ID)
                .skipNulls()
                .set(Item.Col.STATUS, "D")
                .setIfNotNull(Item.Col.FK_GROUP_ID, null)
                .where(Item.ID, Op.EQUAL, i.id)
                .build();
        assertEquals("UPDATE \"item\" SET \"price\" = 1.50, \"status\" = 'D' WHERE \"id\" = 'id1'", s.toDebugSql());
    }

    @Test
    public void setAllWithoutSkipNullsWritesNulls() {
        Item i = item(1);
        String sql = MyBatisUpdate.table("item").setAll(i).exclude("id").where("id", Op.EQUAL, "id1").build().toDebugSql();
        assertTrue(sql, sql.contains("\"address_2\" = NULL"));
    }
}
