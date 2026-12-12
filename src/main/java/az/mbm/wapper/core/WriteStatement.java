package az.mbm.wapper.core;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Hazır INSERT / UPDATE / DELETE statement-i: SQL (#{params.pN} yer tutucuları ilə) və parametrlər.
 * MyBatisInsert.build() / MyBatisUpdate.build() / MyBatisDelete.build() qaytarır; SQL-i icra etmədən
 * yoxlamaq üçün faydalıdır.
 */
public final class WriteStatement {

    private final String kind;
    private final String sql;
    private final Map<String, Object> params;

    WriteStatement(String kind, String sql, LinkedHashMap<String, Object> params) {
        this.kind = kind;
        this.sql = sql;
        this.params = Collections.unmodifiableMap(params);
    }

    /** insert / update / delete */
    public String getKind() {
        return kind;
    }

    /** SQL, parametrlər #{params.pN} şəklində */
    public String getSql() {
        return sql;
    }

    public Map<String, Object> getParams() {
        return params;
    }

    /** Parametrlər yerinə qoyulmuş SQL (log / debug üçün) */
    public String toDebugSql() {
        return SqlLogging.render(sql, params);
    }

    /** Mapper-ə ötürülən kontekst */
    Map<String, Object> toContext() {
        Map<String, Object> context = new HashMap<>();
        context.put("kind", kind);
        context.put("sql", sql);
        context.put("params", new HashMap<>(params));
        return context;
    }

    @Override
    public String toString() {
        return toDebugSql();
    }
}
