package az.mbm.wapper.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Sorğunun nəticəsini saxlayan konteyner
 * Container holding query results
 */
public class SelectTable {
    private List<Map<String, Object>> list;
    private Integer totalCount;

    public SelectTable(List<Map<String, Object>> list, Integer totalCount) {
        this.list = list;
        this.totalCount = totalCount;
    }

    public List<Map<String, Object>> getList() {
        return list;
    }

    public void setList(List<Map<String, Object>> list) {
        this.list = list;
    }

    /**
     * Sətirləri funksiya ilə DTO-ya çevirir, say ilə birlikdə:
     * <pre>
     * SelectResult&lt;CashFlowDto&gt; page = query.page(0, 20).withCount().execute()
     *     .mapTo(row -&gt; new CashFlowDto(row.getString("id"), row.getBigDecimal("totalPrice")));
     * </pre>
     * totalCount: withCount() olubsa COUNT nəticəsi, yoxsa siyahının ölçüsü.
     * Bütün sütunları NULL olan sətir funksiyaya boş {@link Row} kimi verilir.
     */
    public <T> SelectResult<T> mapTo(Function<? super Row, ? extends T> mapper) {
        List<T> mapped = mapRows(list, mapper);
        int count = (totalCount == null || totalCount == 0) ? mapped.size() : totalCount;
        return new SelectResult<>(mapped, count);
    }

    /**
     * Sətirləri sinfə görə avtomatik DTO-ya çevirir, say ilə birlikdə, bax {@link DtoMapper}:
     * {@code execute().mapTo(CashFlowDto.class)}
     */
    public <T> SelectResult<T> mapTo(Class<T> type) {
        return mapTo(DtoMapper.of(type));
    }

    static <T> List<T> mapRows(List<Map<String, Object>> rows, Function<? super Row, ? extends T> mapper) {
        if (mapper == null) {
            throw new IllegalArgumentException("mapper null ola bilməz");
        }
        if (rows == null) {
            return new ArrayList<>();
        }
        List<T> result = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Row r = row == null ? new Row() : (row instanceof Row ? (Row) row : new Row(row));
            result.add(mapper.apply(r));
        }
        return result;
    }

    public Integer getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(Integer totalCount) {
        this.totalCount = totalCount;
    }

    @Override
    public String toString() {
        return "SelectTable{" +
                "listSize=" + (list != null ? list.size() : 0) +
                ", totalCount=" + totalCount +
                '}';
    }
}
