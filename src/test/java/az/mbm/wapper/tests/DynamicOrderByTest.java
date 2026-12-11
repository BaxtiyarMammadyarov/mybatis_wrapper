package az.mbm.wapper.tests;

import az.mbm.wapper.core.InvalidQueryException;
import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.model.Agg;
import az.mbm.wapper.provider.DynamicSqlProvider;
import az.mbm.wapper.query.QueryContext;
import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class DynamicOrderByTest {

    private static String orderByOf(MyBatisQuery query) {
        QueryContext ctx = query.getContext();
        String sql = DynamicSqlProvider.buildSelectSql(
                Map.of("query", ctx, "params", new HashMap<>(ctx.getParameters())));
        int i = sql.indexOf(" ORDER BY ");
        return i < 0 ? "" : sql.substring(i + " ORDER BY ".length());
    }

    private static MyBatisQuery warehouseQuery() {
        return MyBatisQuery.from("warehouse_flow", "t")
                .select("t.id", "t.operation_date", "t1.product_name", "w.responsible_person",
                        "t1.fk_cash_item_group as fk_group_id")
                .selectAs("(t.average_cost + t.purchase_expense)", "averageCost")
                .leftJoin("product", "t1", "t.fk_product_id", "t1.id").done()
                .leftJoin("warehouse", "w", "t.fk_warehouse_id", "w.id").done();
    }

    @Test
    public void resolvesFieldsFromSelectListWithTheirAlias() {
        String order = orderByOf(warehouseQuery()
                .orderBy(List.of(Map.of("productName", "asc"), Map.of("responsiblePerson", "DESC"))));
        assertEquals("t1.product_name ASC, w.responsible_person DESC", order);
    }

    @Test
    public void resolvesSelectAsAndPlainAliases() {
        String order = orderByOf(warehouseQuery()
                .orderBy(List.of(Map.of("averageCost", "desc"), Map.of("fkGroupId", "asc"))));
        assertEquals("\"averageCost\" DESC, fk_group_id ASC", order);
    }

    @Test
    public void acceptsSnakeCaseFieldAndNullDirection() {
        Map<String, String> m = new HashMap<>();
        m.put("operation_date", null);
        assertEquals("t.operation_date ASC", orderByOf(warehouseQuery().orderBy(List.of(m))));
    }

    @Test
    public void resolvesAggregateAlias() {
        String order = orderByOf(MyBatisQuery.from("cash_flow")
                .select("cash_flow.fk_currency_id")
                .groupBy("cash_flow.fk_currency_id")
                .agg(Agg.SUM, "cash_flow.total_price", "totalPrice")
                .orderBy(List.of(Map.of("totalPrice", "desc"))));
        assertEquals("\"totalPrice\" DESC", order);
    }

    @Test
    public void tableQualifiedColumnsGetRewrittenToAlias() {
        String order = orderByOf(MyBatisQuery.from("cash_flow", "t")
                .select("cash_flow.operation_date")
                .orderBy(List.of(Map.of("operationDate", "desc"))));
        assertEquals("t.operation_date DESC", order);
    }

    @Test
    public void defaultOnlyWhenNothingRequested() {
        MyBatisQuery withDefault = warehouseQuery()
                .orderBy((List<Map<String, String>>) null)
                .defaultOrderBy("t.operation_date", "desc")
                .defaultOrderBy("t.id", "DESC");
        assertEquals("t.operation_date DESC, t.id DESC", orderByOf(withDefault));

        MyBatisQuery requested = warehouseQuery()
                .orderBy(List.of(Map.of("productName", "asc")))
                .defaultOrderBy("t.operation_date", "desc");
        assertEquals("t1.product_name ASC", orderByOf(requested));
    }

    @Test
    public void selectStarFallsBackToMainTable() {
        String order = orderByOf(MyBatisQuery.from("warehouse_flow", "t")
                .orderBy(List.of(Map.of("operationDate", "desc"))));
        assertEquals("t.operation_date DESC", order);
    }

    @Test
    public void unknownFieldIsRejected() {
        try {
            orderByOf(warehouseQuery().orderBy(List.of(Map.of("id; drop table x", "asc"))));
            fail("exception gözlənilirdi");
        } catch (InvalidQueryException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("Naməlum sıralama sahəsi"));
            assertTrue(e.getMessage(), e.getMessage().contains("productName"));
        }
    }

    @Test(expected = InvalidQueryException.class)
    public void badDirectionIsRejected() {
        orderByOf(warehouseQuery().orderBy(List.of(Map.of("productName", "asc; drop table x"))));
    }

    @Test(expected = InvalidQueryException.class)
    public void notSelectedFieldIsRejected() {
        orderByOf(warehouseQuery().orderBy(List.of(Map.of("createdDate", "asc"))));
    }
}
