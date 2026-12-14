package az.mbm.wapper.core;

import az.mbm.wapper.query.OrderByResolver;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Nəticənin bir sətri: açarları camelCase olan {@code Map<String, Object>} (fk_currency_id -> fkCurrencyId),
 * üstəlik tipli oxuma metodları. {@code SelectTable.getList()} elementləri və DTO mapper funksiyasının
 * arqumenti bu tipdədir:
 *
 * <pre>
 * List&lt;CashFlowDto&gt; list = MyBatisQuery.from(CashFlow.TABLE_NAME)
 *     .select(CashFlow.ID, CashFlow.TOTAL_PRICE, CashFlow.OPERATION_DATE)
 *     .executeAs(row -&gt; new CashFlowDto(
 *         row.getString("id"),
 *         row.getBigDecimal("totalPrice"),
 *         row.getLong("operationDate")));
 * </pre>
 *
 * Tipli metodlar dəyəri lazım olan tipə çevirir (məs. DB {@code numeric} -> {@code Long}); çevirmək mümkün
 * deyilsə {@link DtoMappingException}. Açar camelCase və ya snake_case yazıla bilər: {@code getLong("fk_item_id")}
 * = {@code getLong("fkItemId")}. Sütun yoxdursa və ya NULL-dırsa {@code null} qaytarılır.
 */
public class Row extends LinkedHashMap<String, Object> {

    private static final long serialVersionUID = 1L;

    public Row() {
        super();
    }

    public Row(Map<String, ?> values) {
        super(values);
    }

    /**
     * MyBatis-in qaytardığı sətri (snake_case sütun adları) Row-a çevirir: açarlar camelCase olur.
     * null sətir (bütün sütunları NULL olan sətir, MyBatis belə qaytarır) -> null.
     */
    static Row fromColumns(Map<String, Object> columns) {
        if (columns == null) {
            return null;
        }
        Row row = new Row();
        for (Map.Entry<String, Object> e : columns.entrySet()) {
            row.put(OrderByResolver.snakeToCamel(e.getKey()), e.getValue());
        }
        return row;
    }

    /** Açarı tapır: əvvəl olduğu kimi, sonra snake_case -> camelCase */
    private Object lookup(String key) {
        Object value = super.get(key);
        if (value == null && key != null && key.indexOf('_') >= 0) {
            value = super.get(OrderByResolver.snakeToCamel(key));
        }
        return value;
    }

    /** Dəyəri verilən tipə çevirib qaytarır (bax {@link DtoMapper} çevirmə qaydaları) */
    public <T> T get(String key, Class<T> type) {
        Object value = lookup(key);
        try {
            return ValueConverter.convert(value, type);
        } catch (DtoMappingException e) {
            throw new DtoMappingException("'" + key + "' sütunu: " + e.getMessage(), e);
        }
    }

    public String getString(String key) {
        return get(key, String.class);
    }

    public Integer getInteger(String key) {
        return get(key, Integer.class);
    }

    public Long getLong(String key) {
        return get(key, Long.class);
    }

    public Double getDouble(String key) {
        return get(key, Double.class);
    }

    public BigDecimal getBigDecimal(String key) {
        return get(key, BigDecimal.class);
    }

    public Boolean getBoolean(String key) {
        return get(key, Boolean.class);
    }

    public LocalDate getLocalDate(String key) {
        return get(key, LocalDate.class);
    }

    public LocalDateTime getLocalDateTime(String key) {
        return get(key, LocalDateTime.class);
    }

    /** Bütün sətri DTO-ya çevirir: {@code row.as(CashFlowDto.class)}, bax {@link DtoMapper} */
    public <T> T as(Class<T> type) {
        return DtoMapper.map(this, type);
    }

    /** Sətri funksiya ilə çevirir: {@code row.map(CashFlowDto::from)} */
    public <T> T map(Function<? super Row, ? extends T> mapper) {
        return mapper.apply(this);
    }
}
