package az.mbm.wapper.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.temporal.TemporalAccessor;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Generasiya olunan SQL-in loglanması.
 *
 * - Həmişə DEBUG səviyyəsində yazılır: logging.level.az.mbm.wapper.sql=DEBUG
 * - showSql=true olarsa INFO səviyyəsində yazılır (log səviyyəsini dəyişmədən görmək üçün).
 *   Spring Boot-da: mybatis-fluent.show-sql=true
 *
 * SQL parametrlər yerinə qoyulmuş halda yazılır ki, birbaşa DB alətinə kopyalanıb işlədilə bilsin.
 */
public final class SqlLogging {

    private static final Logger logger = LoggerFactory.getLogger("az.mbm.wapper.sql");
    private static final Pattern PARAM = Pattern.compile("#\\{params\\.(\\w+)}");

    private static volatile boolean showSql = false;

    private SqlLogging() {
    }

    public static void setShowSql(boolean value) {
        showSql = value;
    }

    public static boolean isShowSql() {
        return showSql;
    }

    static boolean isEnabled() {
        return showSql ? logger.isInfoEnabled() : logger.isDebugEnabled();
    }

    public static void logSql(String kind, String sql, Map<String, Object> params) {
        if (!isEnabled()) {
            return;
        }
        log("[{}] {}", kind, render(sql, params));
    }

    static void logResult(String kind, long millis, Object result) {
        if (!isEnabled()) {
            return;
        }
        log("[{}] {} ms, {}", kind, millis, result);
    }

    /**
     * DELETE icrasını göstərmək/show-sql ayarından asılı olmayaraq həmişə WARN səviyyəsində yazır:
     * fiziki silmə geri qaytarıla bilmədiyi üçün sakitcə DEBUG-da gizlənməməlidir.
     */
    static void logDelete(String table, String sql, Map<String, Object> params, int affected, long millis) {
        logger.warn("[delete] {} sətir FİZİKİ OLARAQ SİLİNDİ (cədvəl={}, {} ms, geri qaytarıla bilməz): {}",
                affected, table, millis, render(sql, params));
    }

    private static void log(String format, Object... args) {
        if (showSql) {
            logger.info(format, args);
        } else {
            logger.debug(format, args);
        }
    }

    /**
     * #{params.p0} yer tutucularını dəyərlərlə əvəz edir: 'A', 20260901000000, NULL ...
     */
    public static String render(String sql, Map<String, Object> params) {
        if (sql == null || params == null || params.isEmpty()) {
            return sql;
        }
        Matcher m = PARAM.matcher(sql);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String key = m.group(1);
            String literal = params.containsKey(key) ? toLiteral(params.get(key)) : m.group();
            m.appendReplacement(sb, Matcher.quoteReplacement(literal));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String toLiteral(Object value) {
        if (value == null) {
            return "NULL";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        if (value instanceof TemporalAccessor || value instanceof java.util.Date) {
            return "'" + value + "'";
        }
        return "'" + value.toString().replace("'", "''") + "'";
    }
}
