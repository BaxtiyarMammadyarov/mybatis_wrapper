package az.mbm.wapper.core;

import java.util.List;
import java.util.Map;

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
