package az.mbm.wapper.tests;

import az.mbm.wapper.config.MyBatisConfiguration;
import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.core.SelectTable;
import az.mbm.wapper.model.Agg;
import az.mbm.wapper.model.MathOp;
import az.mbm.wapper.model.Op;
import az.mbm.wapper.provider.DynamicSqlProvider;
import az.mbm.wapper.query.QueryContext;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.BeforeClass;
import org.junit.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.Statement;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * MyBatis Query Builder Test Suite
 * Əsas funksionallığı sınayan test sinfi
 */
public class MyBatisQueryBuilderTest {
    private static final Logger logger = LoggerFactory.getLogger(MyBatisQueryBuilderTest.class);
    private static SqlSessionFactory sqlSessionFactory;

    @BeforeClass
    public static void setup() throws Exception {
        sqlSessionFactory = MyBatisConfiguration.buildTestSqlSessionFactory();

        // Create test tables
        try (SqlSession session = sqlSessionFactory.openSession();
             Connection conn = session.getConnection();
             Statement stmt = conn.createStatement()) {

            // Create users table
            stmt.execute("CREATE TABLE IF NOT EXISTS users (" +
                    "id INT PRIMARY KEY," +
                    "username VARCHAR(100)," +
                    "email VARCHAR(100)," +
                    "status VARCHAR(50)," +
                    "country VARCHAR(50)," +
                    "age INT," +
                    "created_at TIMESTAMP," +
                    "role_id INT)");

            // Create orders table
            stmt.execute("CREATE TABLE IF NOT EXISTS orders (" +
                    "id INT PRIMARY KEY," +
                    "user_id INT," +
                    "total_price DECIMAL(10,2)," +
                    "qty INT," +
                    "price DECIMAL(10,2)," +
                    "status VARCHAR(50)," +
                    "pay_date TIMESTAMP)");

            // Create roles table
            stmt.execute("CREATE TABLE IF NOT EXISTS roles (" +
                    "id INT PRIMARY KEY," +
                    "name VARCHAR(100))");

            // Insert test data
            stmt.execute("INSERT INTO users VALUES (1, 'john', 'john@test.com', 'ACTIVE', 'AZE', 25, '2024-01-15', 1)");
            stmt.execute("INSERT INTO users VALUES (2, 'jane', 'jane@test.com', 'ACTIVE', 'AZE', 30, '2024-02-20', 2)");
            stmt.execute("INSERT INTO users VALUES (3, 'bob', 'bob@test.com', 'INACTIVE', 'USA', 35, '2024-03-10', 1)");

            stmt.execute("INSERT INTO orders VALUES (1, 1, 100.50, 2, 50.25, 'COMPLETED', '2024-01-20')");
            stmt.execute("INSERT INTO orders VALUES (2, 1, 200.75, 3, 66.92, 'COMPLETED', '2024-01-25')");
            stmt.execute("INSERT INTO orders VALUES (3, 2, 150.00, 1, 150.00, 'COMPLETED', '2024-02-25')");
            stmt.execute("INSERT INTO orders VALUES (4, 2, 50.00, 2, 25.00, 'PENDING', NULL)");

            stmt.execute("INSERT INTO roles VALUES (1, 'ADMIN')");
            stmt.execute("INSERT INTO roles VALUES (2, 'USER')");

            conn.commit();
        }
    }

    @Test
    public void testGeneratedSelectAndFilters() {
        logger.info("Test: testGeneratedSelectAndFilters");

        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .select("u.id", "u.username", "u.email")
                .filter("u.status", Op.EQUAL, "ACTIVE")
                .filter("u.country", Op.EQUAL, "AZE");

        QueryContext context = query.getContext();

        // Check SELECT columns
        assertEquals(3, context.getSelectColumns().size());
        assertTrue(context.getSelectColumns().contains("u.id"));

        // Check filters
        assertEquals(2, context.getFilters().size());

        // Generate SQL and check parameter binding
        String sql = DynamicSqlProvider.buildSelectSql(
                Map.of("query", context, "params", new HashMap<>(context.getParameters())));

        logger.info("Generated SQL: {}", sql);

        // Check for parameter placeholders
        assertTrue(sql.contains("#{params."));
        assertTrue(sql.contains("WHERE"));

        // Parameters should not contain raw values
        assertTrue(context.getParameters().containsKey("p0"));
        assertTrue(context.getParameters().containsKey("p1"));
    }

    @Test
    public void testMultiJoinWithAndOn() {
        logger.info("Test: testMultiJoinWithAndOn");

        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .select("u.id", "u.username")
                .leftJoin("orders", "o")
                    .on("u.id", "o.user_id")
                    .andOn("o.status", Op.EQUAL, "COMPLETED")
                    .andOnIsNotNull("o.pay_date")
                    .done()
                .innerJoin("roles", "r")
                    .on("u.role_id", "r.id")
                    .done();

        QueryContext context = query.getContext();

        // Check JOINs
        assertEquals(2, context.getJoins().size());

        // Check first join has multiple ON conditions
        QueryContext.JoinClause firstJoin = context.getJoins().get(0);
        assertEquals("LEFT JOIN", firstJoin.getType().getSql());
        assertEquals("orders", firstJoin.getTable());
        assertEquals("o", firstJoin.getAlias());
        assertEquals(3, firstJoin.getOnConditions().size()); // 3 ON conditions

        // Generate SQL
        String sql = DynamicSqlProvider.buildSelectSql(
                Map.of("query", context, "params", new HashMap<>(context.getParameters())));

        logger.info("Generated SQL: {}", sql);

        assertTrue(sql.contains("LEFT JOIN orders o"));
        assertTrue(sql.contains("INNER JOIN roles r"));
        assertTrue(sql.contains("ON u.id = o.user_id"));
    }

    @Test
    public void testAggAndHavingMapping() {
        logger.info("Test: testAggAndHavingMapping");

        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .select("u.id", "u.username")
                .leftJoin("orders", "o")
                    .on("u.id", "o.user_id")
                    .done()
                .groupBy("u.id", "u.username")
                .agg(Agg.SUM, "o.total_price", "totalRevenue", 2, "DESC")
                .havingFilter("totalRevenue", Op.GREATER_THAN, 100);

        QueryContext context = query.getContext();

        // Check aggregates
        assertEquals(1, context.getAggregates().size());
        QueryContext.AggregateColumn agg = context.getAggregates().get(0);
        assertEquals(Agg.SUM, agg.getFunction());
        assertEquals("totalRevenue", agg.getAlias());
        assertEquals(Integer.valueOf(2), agg.getRoundScale());

        // Check HAVING filter
        assertEquals(1, context.getHavingFilters().size());

        // Generate SQL
        String sql = DynamicSqlProvider.buildSelectSql(
                Map.of("query", context, "params", new HashMap<>(context.getParameters())));

        logger.info("Generated SQL: {}", sql);

        assertTrue(sql.contains("GROUP BY"));
        assertTrue(sql.contains("HAVING"));
    }

    @Test
    public void testCountSubQueryAccuracy() {
        logger.info("Test: testCountSubQueryAccuracy");

        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .select("u.id", "u.username")
                .leftJoin("orders", "o")
                    .on("u.id", "o.user_id")
                    .done()
                .groupBy("u.id", "u.username")
                .agg(Agg.SUM, "o.total_price", "totalRevenue", 2, "DESC")
                .withCount();

        QueryContext context = query.getContext();

        // When there's a GROUP BY or JOIN, count should use subquery
        String countSql = DynamicSqlProvider.buildCountSql(
                Map.of("query", context, "params", new HashMap<>(context.getParameters())));

        logger.info("Generated COUNT SQL: {}", countSql);

        // For GROUP BY, should have subquery
        assertTrue(countSql.contains("SELECT COUNT(*) FROM"));
        assertTrue(countSql.contains("_count"));
    }

    @Test
    public void testOnlyCountAndSkipCount() {
        logger.info("Test: testOnlyCountAndSkipCount");

        // Test onlyCount() flag
        MyBatisQuery queryOnlyCount = MyBatisQuery.from("users", "u")
                .select("u.id", "u.username")
                .onlyCount();

        QueryContext contextOnlyCount = queryOnlyCount.getContext();
        assertTrue(contextOnlyCount.isOnlyCount());

        // Test skipCount() flag
        MyBatisQuery querySkipCount = MyBatisQuery.from("users", "u")
                .select("u.id", "u.username")
                .page(0, 10)
                .skipCount();

        QueryContext contextSkipCount = querySkipCount.getContext();
        assertTrue(contextSkipCount.isSkipCount());
    }

    @Test
    public void testPaginationWithLimit() {
        logger.info("Test: testPaginationWithLimit");

        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .select("u.id", "u.username")
                .page(0, 10);

        QueryContext context = query.getContext();

        // Check pagination parameters
        assertEquals(Integer.valueOf(0), context.getPageNumber());
        assertEquals(Integer.valueOf(10), context.getPageSize());

        // Generate SQL
        String sql = DynamicSqlProvider.buildSelectSql(
                Map.of("query", context, "params", new HashMap<>(context.getParameters())));

        logger.info("Generated SQL: {}", sql);

        // Should contain LIMIT and OFFSET
        assertTrue(sql.contains("LIMIT"));
        assertTrue(sql.contains("OFFSET"));
    }

    @Test
    public void testDistinctOption() {
        logger.info("Test: testDistinctOption");

        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .select("u.status")
                .distinct();

        QueryContext context = query.getContext();
        assertTrue(context.isDistinct());

        String sql = DynamicSqlProvider.buildSelectSql(
                Map.of("query", context, "params", new HashMap<>(context.getParameters())));

        logger.info("Generated SQL: {}", sql);

        assertTrue(sql.contains("SELECT DISTINCT"));
    }

    @Test
    public void testOrderBy() {
        logger.info("Test: testOrderBy");

        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .select("u.id", "u.username")
                .orderBy("u.created_at", "DESC")
                .orderBy("u.username", "ASC");

        QueryContext context = query.getContext();

        // Check ORDER BY
        assertEquals(2, context.getOrderByColumns().size());

        String sql = DynamicSqlProvider.buildSelectSql(
                Map.of("query", context, "params", new HashMap<>(context.getParameters())));

        logger.info("Generated SQL: {}", sql);

        assertTrue(sql.contains("ORDER BY"));
    }

    @Test
    public void testComputedColumns() {
        logger.info("Test: testComputedColumns");

        MyBatisQuery query = MyBatisQuery.from("orders", "o")
                .select("o.id")
                .computedColumn("total", "o", MathOp.MULTIPLY, "price", "o", "qty");

        QueryContext context = query.getContext();

        String sql = DynamicSqlProvider.buildSelectSql(
                Map.of("query", context, "params", new HashMap<>(context.getParameters())));

        logger.info("Generated SQL: {}", sql);

        assertTrue(sql.contains("(o.price * o.qty)"));
    }

    @Test
    public void testSelectAs() {
        logger.info("Test: testSelectAs");

        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .select("u.id")
                .selectAs("u.username", "name");

        QueryContext context = query.getContext();

        String sql = DynamicSqlProvider.buildSelectSql(
                Map.of("query", context, "params", new HashMap<>(context.getParameters())));

        logger.info("Generated SQL: {}", sql);

        assertTrue(sql.contains("AS \"name\""));
    }

    @Test
    public void testConcat() {
        logger.info("Test: testConcat");

        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .select("u.id")
                .concat("fullName", " ", "u.username");

        QueryContext context = query.getContext();

        String sql = DynamicSqlProvider.buildSelectSql(
                Map.of("query", context, "params", new HashMap<>(context.getParameters())));

        logger.info("Generated SQL: {}", sql);

        assertTrue(sql.contains("CONCAT"));
    }

    @Test
    public void testNullValueFiltering() {
        logger.info("Test: testNullValueFiltering");

        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .select("u.id")
                .filter("u.status", Op.EQUAL, null)  // Should be skipped
                .filter("u.username", Op.EQUAL, "john");  // Should be included

        QueryContext context = query.getContext();

        // Null filter should be skipped
        assertEquals(1, context.getFilters().size());
        assertEquals("u.username", context.getFilters().get(0).getColumn());
    }

    @Test
    public void testGlobalFilter() {
        logger.info("Test: testGlobalFilter");

        Map<String, Object> filters = new HashMap<>();
        filters.put("u.status", "ACTIVE");
        filters.put("u.country", "AZE");

        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .select("u.id", "u.username")
                .globalFilter(filters);

        QueryContext context = query.getContext();

        // Global filter should add multiple conditions
        assertEquals(2, context.getFilters().size());
    }

    // ============ Table-qualified columns / alias rewrite ============

    private static String selectSql(MyBatisQuery query) {
        QueryContext context = query.getContext();
        return DynamicSqlProvider.buildSelectSql(
                Map.of("query", context, "params", new HashMap<>(context.getParameters())));
    }

    @Test
    public void testQualifiedColumnsWithoutAlias() {
        String sql = selectSql(MyBatisQuery.from("cash_flow")
                .select("cash_flow.id", "cash_item.fk_cash_item_group")
                .leftJoin("cash_item", "cash_flow.fk_cash_item_id", "cash_item.id").done()
                .filter("cash_flow.status", Op.EQUAL, "A")
                .orderBy("cash_flow.operation_date", "DESC"));

        assertEquals("SELECT cash_flow.id, cash_item.fk_cash_item_group FROM cash_flow"
                + " LEFT JOIN cash_item ON cash_flow.fk_cash_item_id = cash_item.id"
                + " WHERE cash_flow.status = #{params.p0} ORDER BY cash_flow.operation_date DESC", sql);
    }

    @Test
    public void testQualifiedColumnsRewrittenToAlias() {
        String sql = selectSql(MyBatisQuery.from("cash_flow", "t")
                .select("cash_flow.id", "cash_item.fk_cash_item_group AS grp")
                .leftJoin("cash_item", "t1", "cash_flow.fk_cash_item_id", "cash_item.id").done()
                .filter("cash_flow.status", Op.EQUAL, "A")
                .groupBy("cash_flow.id", "cash_item.fk_cash_item_group")
                .agg(Agg.SUM, "cash_flow.total_price", "totalPrice")
                .orderBy("cash_flow.operation_date", "DESC"));

        assertEquals("SELECT t.id, t1.fk_cash_item_group AS grp, SUM(t.total_price) AS \"totalPrice\""
                + " FROM cash_flow t LEFT JOIN cash_item t1 ON t.fk_cash_item_id = t1.id"
                + " WHERE t.status = #{params.p0} GROUP BY t.id, t1.fk_cash_item_group"
                + " ORDER BY t.operation_date DESC", sql);
    }

    @Test
    public void testAliasRewriteDoesNotTouchSimilarNames() {
        // "flow" alias-ı "cash_flow." və ya "x.flow." hissələrinə toxunmamalıdır
        String sql = selectSql(MyBatisQuery.from("flow", "f")
                .select("flow.id", "cash_flow.id", "public.flow.id", "t.id"));

        assertEquals("SELECT f.id, cash_flow.id, public.flow.id, t.id FROM flow f", sql);
    }

    @Test
    public void testColHelperForSelfJoin() {
        assertEquals("t2.id", MyBatisQuery.col("t2", "cash_flow.id"));
        assertEquals("id", MyBatisQuery.col(null, "cash_flow.id"));
        assertEquals("t2.id", MyBatisQuery.col("t2", "id"));
    }

    @Test
    public void testPageAfterFilterBindsOwnParams() {
        MyBatisQuery query = MyBatisQuery.from("users", "u")
                .page(2, 10)
                .filter("u.status", Op.EQUAL, "A");
        String sql = selectSql(query);
        assertTrue(sql, sql.endsWith("WHERE u.status = #{params.p2} LIMIT #{params.p0} OFFSET #{params.p1}"));
        assertEquals(20, query.getContext().getParameters().get("p1"));
    }

    @Test
    public void testSelfJoinFirstUseWithoutAlias() {
        // from alias-sız: "cash_flow.x" -> əsas cədvəl, ikinci istifadə "t2." ilə
        String sql = selectSql(MyBatisQuery.from("cash_flow")
                .select("cash_flow.id", "t2.id AS parent_id")
                .leftJoin("cash_flow", "t2", "cash_flow.fk_parent_id", "t2.id").done()
                .filter("cash_flow.status", Op.EQUAL, "A"));

        assertEquals("SELECT cash_flow.id, t2.id AS parent_id FROM cash_flow"
                + " LEFT JOIN cash_flow t2 ON cash_flow.fk_parent_id = t2.id"
                + " WHERE cash_flow.status = #{params.p0}", sql);
    }

    @Test
    public void testSelfJoinBothAliased() {
        // from alias "t": "cash_flow.x" -> t, ikinci istifadə "t2." ilə
        String sql = selectSql(MyBatisQuery.from("cash_flow", "t")
                .select("cash_flow.id", MyBatisQuery.col("t2", "cash_flow.id") + " AS parent_id")
                .leftJoin("cash_flow", "t2", "cash_flow.fk_parent_id", "t2.id").done());

        assertEquals("SELECT t.id, t2.id AS parent_id FROM cash_flow t"
                + " LEFT JOIN cash_flow t2 ON t.fk_parent_id = t2.id", sql);
    }

    @Test
    public void testJoinOnValueIsParameterized() {
        MyBatisQuery query = MyBatisQuery.from("warehouse_flow", "t")
                .leftJoin("product", "t1").on("t.fk_product_id", "t1.id").andOn("t1.status", Op.EQUAL, "A").done()
                .filter("t.status", Op.EQUAL, "A");
        String sql = selectSql(query);
        assertEquals("SELECT * FROM warehouse_flow t LEFT JOIN product t1 ON t.fk_product_id = t1.id"
                + " AND t1.status = #{params.p0} WHERE t.status = #{params.p1}", sql);
        assertEquals("A", query.getContext().getParameters().get("p0"));
    }
}
