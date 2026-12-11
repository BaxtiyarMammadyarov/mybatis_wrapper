package az.mbm.wapper.tests;

import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.core.SqlLogging;
import az.mbm.wapper.model.Op;
import az.mbm.wapper.provider.DynamicSqlProvider;
import az.mbm.wapper.query.QueryContext;
import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class SqlLoggingTest {

    @Test
    public void rendersParamsAsLiterals() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("p0", "A");
        params.put("p1", 20260901000000L);
        params.put("p2", null);
        params.put("p3", LocalDate.of(2026, 9, 1));
        params.put("p4", "O'Brien");
        params.put("p5", true);

        String sql = "SELECT * FROM t WHERE a = #{params.p0} AND b >= #{params.p1} AND c = #{params.p2}"
                + " AND d = #{params.p3} AND e = #{params.p4} AND f = #{params.p5}";

        assertEquals("SELECT * FROM t WHERE a = 'A' AND b >= 20260901000000 AND c = NULL"
                + " AND d = '2026-09-01' AND e = 'O''Brien' AND f = true", SqlLogging.render(sql, params));
    }

    @Test
    public void unknownParamStaysAsPlaceholder() {
        assertEquals("x = #{params.p9}", SqlLogging.render("x = #{params.p9}", Map.of("p0", 1)));
        assertEquals("x = 1", SqlLogging.render("x = 1", null));
    }

    @Test
    public void rendersBuilderQueryWithInAndPaging() {
        MyBatisQuery query = MyBatisQuery.from("cash_flow")
                .select("cash_flow.id")
                .filter("cash_flow.status", Op.EQUAL, "A")
                .filter("cash_flow.action_type", Op.IN, Arrays.asList("mexaric", "medaxil"))
                .page(1, 20);
        QueryContext ctx = query.getContext();
        String sql = DynamicSqlProvider.buildSelectSql(
                Map.of("query", ctx, "params", new HashMap<>(ctx.getParameters())));

        assertEquals("SELECT cash_flow.id FROM cash_flow WHERE cash_flow.status = 'A'"
                        + " AND cash_flow.action_type IN ('mexaric', 'medaxil') LIMIT 20 OFFSET 20",
                SqlLogging.render(sql, ctx.getParameters()));
    }
}
