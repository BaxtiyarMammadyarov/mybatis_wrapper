package az.mbm.wapper.tests;

import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.core.SqlLogging;
import az.mbm.wapper.model.MathOp;
import az.mbm.wapper.model.Op;
import az.mbm.wapper.provider.DynamicSqlProvider;
import az.mbm.wapper.query.QueryContext;
import org.junit.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/** concat / alias dırnaqları / literal escape / orFilter qrupları / BETWEEN */
public class QueryHelpersFixTest {

    /** Parametrlər yerinə qoyulmuş SQL */
    private static String sql(MyBatisQuery query) {
        QueryContext ctx = query.getContext();
        String raw = DynamicSqlProvider.buildSelectSql(
                Map.of("query", ctx, "params", new HashMap<>(ctx.getParameters())));
        return SqlLogging.render(raw, ctx.getParameters());
    }

    private static String where(MyBatisQuery query) {
        String s = sql(query);
        int i = s.indexOf(" WHERE ");
        return i < 0 ? "" : s.substring(i + " WHERE ".length());
    }

    // ---------- SELECT köməkçiləri ----------

    @Test
    public void concatBuildsValidSqlWithSeparator() {
        String s = sql(MyBatisQuery.from("users", "u").concat("fullName", " ", "u.first_name", "u.last_name"));
        assertEquals("SELECT CONCAT(u.first_name, ' ', u.last_name) AS \"fullName\" FROM users u", s);
    }

    @Test
    public void concatWithoutSeparatorAndSingleColumn() {
        assertEquals("SELECT CONCAT(u.a, u.b) AS \"ab\" FROM users u",
                sql(MyBatisQuery.from("users", "u").concat("ab", null, "u.a", "u.b")));
        assertEquals("SELECT CONCAT(u.a) AS \"a\" FROM users u",
                sql(MyBatisQuery.from("users", "u").concat("a", ", ", "u.a")));
    }

    @Test
    public void concatEscapesSeparator() {
        assertTrue(sql(MyBatisQuery.from("users", "u").concat("x", "'", "u.a", "u.b"))
                .contains("CONCAT(u.a, '''', u.b)"));
    }

    @Test
    public void helperAliasesAreQuoted() {
        String s = sql(MyBatisQuery.from("orders", "o")
                .selectRound("o.price", 2, "roundedPrice")
                .coalesce("displayName", "-", "o.name", "o.code")
                .computedColumn("lineTotal", "o", MathOp.MULTIPLY, "price", "o", "qty")
                .caseWhen("o.status", Op.EQUAL, "A", "Aktiv", "Passiv", "statusText"));
        assertTrue(s, s.contains("ROUND(o.price, 2) AS \"roundedPrice\""));
        assertTrue(s, s.contains("COALESCE(o.name, o.code, '-') AS \"displayName\""));
        assertTrue(s, s.contains("(o.price * o.qty) AS \"lineTotal\""));
        assertTrue(s, s.contains("CASE WHEN o.status = 'A' THEN 'Aktiv' ELSE 'Passiv' END AS \"statusText\""));
    }

    @Test
    public void alreadyQuotedAliasIsNotQuotedTwice() {
        assertTrue(sql(MyBatisQuery.from("o").selectAs("o.x", "\"x\"")).contains("AS \"x\""));
        assertFalse(sql(MyBatisQuery.from("o").selectAs("o.x", "\"x\"")).contains("\"\"x"));
    }

    @Test
    public void literalsAreEscaped() {
        String s = sql(MyBatisQuery.from("o")
                .caseWhen("o.name", Op.EQUAL, "O'Brien", "it's", "no", "c")
                .coalesce("n", "N/A'; DROP TABLE x; --", "o.name"));
        assertTrue(s, s.contains("o.name = 'O''Brien' THEN 'it''s'"));
        assertTrue(s, s.contains("'N/A''; DROP TABLE x; --'"));
    }

    @Test
    public void caseWhenNullCheckAndCoalesceWithoutDefault() {
        String s = sql(MyBatisQuery.from("o")
                .caseWhen("o.deleted_at", Op.IS_NULL, null, "Y", "N", "alive")
                .coalesce("amount", null, "o.amount", "o.amount_local"));
        assertTrue(s, s.contains("CASE WHEN o.deleted_at IS NULL THEN 'Y' ELSE 'N' END AS \"alive\""));
        assertTrue(s, s.contains("COALESCE(o.amount, o.amount_local) AS \"amount\""));
    }

    // ---------- orFilter ----------

    @Test
    public void orGroupIsParenthesizedAndJoinedWithAnd() {
        String w = where(MyBatisQuery.from("users", "t")
                .filter("t.status", Op.EQUAL, "A")
                .orFilter("name", "t.first_name", Op.LIKE, "%ali%")
                .orFilter("name", "t.last_name", Op.LIKE, "%ali%")
                .filter("t.age", Op.GREATER_THAN, 18));
        assertEquals("t.status = 'A' AND (t.first_name LIKE '%ali%' OR t.last_name LIKE '%ali%') AND t.age > 18", w);
    }

    @Test
    public void orGroupsStayTogetherEvenWhenInterleaved() {
        String w = where(MyBatisQuery.from("t")
                .orFilter("a", "t.x", Op.EQUAL, 1)
                .orFilter("b", "t.y", Op.EQUAL, 2)
                .orFilter("a", "t.z", Op.EQUAL, 3)
                .orFilter("b", "t.w", Op.IS_NULL));
        assertEquals("(t.x = 1 OR t.z = 3) AND (t.y = 2 OR t.w IS NULL)", w);
    }

    @Test
    public void singleMemberOrGroupHasNoParentheses() {
        assertEquals("t.x = 1 AND t.y = 2", where(MyBatisQuery.from("t")
                .filter("t.x", Op.EQUAL, 1)
                .orFilter("g", "t.y", Op.EQUAL, 2)
                .orFilter("g", "t.z", Op.EQUAL, null)));          // boş dəyər atlanır
    }

    @Test
    public void orFilterSupportsInCollections() {
        assertEquals("(t.a IN (1, 2) OR t.b IS NULL)", where(MyBatisQuery.from("t")
                .orFilter("g", "t.a", Op.IN, List.of(1, 2))
                .orFilter("g", "t.b", Op.IS_NULL)));
    }

    @Test(expected = IllegalArgumentException.class)
    public void orFilterRequiresGroup() {
        MyBatisQuery.from("t").orFilter(" ", "t.a", Op.EQUAL, 1);
    }

    // ---------- BETWEEN ----------

    @Test
    public void betweenWithListArrayAndMethod() {
        assertEquals("t.d BETWEEN 1 AND 5", where(MyBatisQuery.from("t").filter("t.d", Op.BETWEEN, List.of(1, 5))));
        assertEquals("t.d BETWEEN 1 AND 5", where(MyBatisQuery.from("t").filter("t.d", Op.BETWEEN, new long[]{1, 5})));
        assertEquals("t.d BETWEEN '2026-01-01' AND '2026-01-31'", where(MyBatisQuery.from("t")
                .between("t.d", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))));
    }

    @Test
    public void betweenWithOneOpenEndFallsBackToComparison() {
        assertEquals("t.d >= 1", where(MyBatisQuery.from("t").between("t.d", 1, null)));
        assertEquals("t.d <= 5", where(MyBatisQuery.from("t").between("t.d", "", 5)));
        assertEquals("", where(MyBatisQuery.from("t").between("t.d", null, null)));
        assertEquals("t.d <= 5", where(MyBatisQuery.from("t").filter("t.d", Op.BETWEEN, java.util.Arrays.asList(null, 5))));
    }

    @Test
    public void betweenKeepsParameterOrderWithLaterFiltersAndPaging() {
        MyBatisQuery q = MyBatisQuery.from("t").page(1, 10)
                .between("t.d", 1, 5)
                .filter("t.s", Op.EQUAL, "A");
        assertEquals("SELECT * FROM t WHERE t.d BETWEEN 1 AND 5 AND t.s = 'A' LIMIT 10 OFFSET 10", sql(q));
    }

    @Test(expected = IllegalArgumentException.class)
    public void betweenRejectsWrongSize() {
        MyBatisQuery.from("t").filter("t.d", Op.BETWEEN, List.of(1, 2, 3));
    }

    @Test
    public void betweenInOrGroup() {
        assertEquals("(t.d BETWEEN 1 AND 5 OR t.d IS NULL)", where(MyBatisQuery.from("t")
                .orFilter("g", "t.d", Op.BETWEEN, List.of(1, 5))
                .orFilter("g", "t.d", Op.IS_NULL)));
    }

    // ---------- IN with arrays / single values ----------

    @Test
    public void inAcceptsArrayAndSingleValue() {
        assertEquals("t.a IN ('x', 'y')", where(MyBatisQuery.from("t").filter("t.a", Op.IN, new String[]{"x", "y"})));
        assertEquals("t.a IN ('x')", where(MyBatisQuery.from("t").filter("t.a", Op.IN, "x")));
        assertEquals("", where(MyBatisQuery.from("t").filter("t.a", Op.IN, new String[0])));
    }
}
