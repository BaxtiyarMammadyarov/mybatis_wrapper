package az.mbm.wapper.mapper;

import az.mbm.wapper.provider.DynamicSqlProvider;
import org.apache.ibatis.annotations.SelectProvider;

import java.util.List;
import java.util.Map;

/**
 * MyBatis Generic Mapper Interface
 * Dynamic SQL əəqram etmək üçün @SelectProvider istifadə edir
 * Uses @SelectProvider to execute dynamic SQL
 */
public interface GenericMyBatisMapper {

    /**
     * Dinamik SELECT sorğusu icra edir
     * Executes dynamic SELECT query
     */
    @SelectProvider(type = DynamicSqlProvider.class, method = "buildSelectSql")
    List<Map<String, Object>> selectDynamic(Map<String, Object> context);

    /**
     * Dinamik COUNT sorğusu icra edir
     * Executes dynamic COUNT query
     */
    @SelectProvider(type = DynamicSqlProvider.class, method = "buildCountSql")
    Integer countDynamic(Map<String, Object> context);
}
