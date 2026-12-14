package az.mbm.wapper.mapper;

import az.mbm.wapper.provider.DynamicSqlProvider;
import org.apache.ibatis.annotations.DeleteProvider;
import org.apache.ibatis.annotations.InsertProvider;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.SelectProvider;
import org.apache.ibatis.annotations.UpdateProvider;
import org.apache.ibatis.cursor.Cursor;
import org.apache.ibatis.session.RowBounds;

import java.util.List;
import java.util.Map;

/**
 * MyBatis Generic Mapper Interface
 * Dynamic SQL əəqram etmək üçün @SelectProvider istifadə edir
 * Uses @SelectProvider to execute dynamic SQL
 */
public interface GenericMyBatisMapper {

    /** Cursor sorğusunda DB-dən bir dəfəyə gətirilən sətir sayı (JDBC fetchSize) */
    int CURSOR_FETCH_SIZE = 1000;

    /**
     * Dinamik SELECT sorğusu icra edir
     * Executes dynamic SELECT query
     */
    @SelectProvider(type = DynamicSqlProvider.class, method = "buildSelectSql")
    List<Map<String, Object>> selectDynamic(Map<String, Object> context);

    /**
     * Dinamik SELECT, yalnız rowBounds qədər sətir oxunur (MyBatisQuery.executeOne: ən çox 2 sətir)
     */
    @SelectProvider(type = DynamicSqlProvider.class, method = "buildSelectSql")
    List<Map<String, Object>> selectDynamicLimited(Map<String, Object> context, RowBounds rowBounds);

    /**
     * Dinamik SELECT-i Cursor kimi qaytarır (MyBatisQuery.cursor / forEach). Sətirlər iterasiya zamanı
     * fetchSize-lıq hissələrlə oxunur. PostgreSQL-də bu, yalnız transaction daxilində (autocommit=false) işləyir;
     * əks halda sürücü bütün nəticəni yaddaşa yükləyir.
     */
    @SelectProvider(type = DynamicSqlProvider.class, method = "buildSelectSql")
    @Options(fetchSize = CURSOR_FETCH_SIZE)
    Cursor<Map<String, Object>> selectDynamicCursor(Map<String, Object> context);

    /**
     * Dinamik COUNT sorğusu icra edir
     * Executes dynamic COUNT query
     */
    @SelectProvider(type = DynamicSqlProvider.class, method = "buildCountSql")
    Integer countDynamic(Map<String, Object> context);

    /**
     * MyBatisInsert-in qurduğu INSERT statement-i (kontekst: sql, params, kind)
     */
    @InsertProvider(type = DynamicSqlProvider.class, method = "buildWriteSql")
    int insertDynamic(Map<String, Object> context);

    /**
     * MyBatisUpdate-in qurduğu UPDATE statement-i (kontekst: sql, params, kind)
     */
    @UpdateProvider(type = DynamicSqlProvider.class, method = "buildWriteSql")
    int updateDynamic(Map<String, Object> context);

    /**
     * MyBatisDelete-in qurduğu DELETE statement-i (kontekst: sql, params, kind).
     * Fiziki (hard) silmədir - geri qaytarıla bilməz.
     */
    @DeleteProvider(type = DynamicSqlProvider.class, method = "buildWriteSql")
    int deleteDynamic(Map<String, Object> context);
}
