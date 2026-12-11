package az.mbm.wapper.generator;

import org.junit.Test;

import java.sql.Types;
import java.util.Map;

import static org.junit.Assert.*;

public class ModelGeneratorTypeMappingTest {

    @Test
    public void defaultsWithoutConfig() {
        ModelGenerator g = new ModelGenerator();
        assertEquals("java.math.BigDecimal", g.resolveColumnType("cash_flow", "total_price", Types.NUMERIC, "numeric"));
        assertEquals("Long", g.resolveColumnType("cash_flow", "created_time", Types.BIGINT, "int8"));
        assertEquals("String", g.resolveColumnType("cash_flow", "id", Types.VARCHAR, "varchar"));
    }

    @Test
    public void typeMappingOverridesDefault() {
        ModelGenerator g = new ModelGenerator().typeMapping("numeric", "Long");
        assertEquals("Long", g.resolveColumnType("cash_flow", "total_price", Types.NUMERIC, "numeric"));
        // başqa tiplərə toxunmur
        assertEquals("String", g.resolveColumnType("cash_flow", "id", Types.VARCHAR, "varchar"));
    }

    @Test
    public void typeMappingIsCaseInsensitiveAndResolvesShortNames() {
        ModelGenerator g = new ModelGenerator()
                .typeMapping("NUMERIC", "bigdecimal")
                .typeMapping("timestamp", "OffsetDateTime");
        assertEquals("java.math.BigDecimal", g.resolveColumnType("t", "c", Types.NUMERIC, "numeric"));
        assertEquals("java.time.OffsetDateTime", g.resolveColumnType("t", "c", Types.TIMESTAMP, "timestamp"));
    }

    @Test
    public void unknownJavaTypeIsKeptAsIs() {
        ModelGenerator g = new ModelGenerator().typeMapping("jsonb", "com.example.Json");
        assertEquals("com.example.Json", g.resolveColumnType("t", "c", Types.OTHER, "jsonb"));
    }

    @Test
    public void columnMappingWinsOverTypeMapping() {
        ModelGenerator g = new ModelGenerator()
                .typeMapping("numeric", "Long")
                .columnTypeMapping("cash_flow.total_price", "BigDecimal");
        assertEquals("java.math.BigDecimal", g.resolveColumnType("cash_flow", "total_price", Types.NUMERIC, "numeric"));
        assertEquals("Long", g.resolveColumnType("cash_flow", "rate", Types.NUMERIC, "numeric"));
        assertEquals("Long", g.resolveColumnType("cash_item", "total_price", Types.NUMERIC, "numeric"));
    }

    @Test
    public void parseMappings() {
        Map<String, String> m = ModelGenerator.parseMappings(" numeric:Long , int8:Long,cash_flow.total_price:BigDecimal ");
        assertEquals(Map.of("numeric", "Long", "int8", "Long", "cash_flow.total_price", "BigDecimal"), m);
        assertTrue(ModelGenerator.parseMappings("").isEmpty());
        assertTrue(ModelGenerator.parseMappings(null).isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void parseMappingsRejectsBadEntry() {
        ModelGenerator.parseMappings("numeric");
    }
}
