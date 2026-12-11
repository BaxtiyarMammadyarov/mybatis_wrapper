package az.mbm.wapper.model;

/**
 * Kilidlənmiş sətirlə qarşılaşanda nə edilsin.
 * <ul>
 *   <li>WAIT - kilid azad olunana qədər gözlə (default; DB-nin lock_timeout-u tətbiq olunur)</li>
 *   <li>NOWAIT - dərhal xəta ver (PostgreSQL 55P03; Spring-də CannotAcquireLockException)</li>
 *   <li>SKIP_LOCKED - kilidlənmiş sətirləri buraxıb qalanları qaytar (növbə / iş paylama üçün)</li>
 * </ul>
 */
public enum LockWait {
    WAIT(""),
    NOWAIT("NOWAIT"),
    SKIP_LOCKED("SKIP LOCKED");

    private final String sql;

    LockWait(String sql) {
        this.sql = sql;
    }

    public String getSql() {
        return sql;
    }
}
