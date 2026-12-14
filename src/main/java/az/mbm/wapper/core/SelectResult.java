package az.mbm.wapper.core;

import java.util.List;

/**
 * Tipli nəticə siyahısı + ümumi sətir sayı ({@code SelectTable.mapTo(Dto.class)} / {@code mapTo(fn)}).
 *
 * <pre>
 * SelectResult&lt;CashFlowDto&gt; page = query.page(0, 20).withCount().execute().mapTo(CashFlowDto.class);
 * page.getList();        // List&lt;CashFlowDto&gt;
 * page.getTotalCount();  // withCount() ilə: bütün sətirlərin sayı; onsuz: getList().size()
 * </pre>
 *
 * @param <T> DTO tipi
 */
public class SelectResult<T> {

    private final List<T> list;
    private final int totalCount;

    public SelectResult(List<T> list, int totalCount) {
        this.list = list;
        this.totalCount = totalCount;
    }

    public List<T> getList() {
        return list;
    }

    /** Səhifələmə üçün ümumi sətir sayı; COUNT icra olunmayıbsa siyahının ölçüsü */
    public int getTotalCount() {
        return totalCount;
    }

    @Override
    public String toString() {
        return "SelectResult{listSize=" + (list != null ? list.size() : 0) + ", totalCount=" + totalCount + '}';
    }
}
