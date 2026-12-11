package az.mbm.wapper.core;

/**
 * Optimistic kilid uğursuz oldu: UPDATE ... WHERE ... AND version = ? heç bir sətri yeniləmədi.
 * Sətir oxunandan sonra başqa əməliyyat tərəfindən dəyişdirilib (version artıb) və ya silinib.
 * Adətən 409 Conflict-ə çevrilir: istifadəçi məlumatı yenidən oxuyub təkrar cəhd etməlidir.
 */
public class OptimisticLockException extends RuntimeException {

    private final String table;
    private final String versionColumn;
    private final Object expectedVersion;

    public OptimisticLockException(String table, String versionColumn, Object expectedVersion) {
        super(table + ": sətir oxunandan sonra başqa əməliyyat tərəfindən dəyişdirilib və ya silinib ("
                + versionColumn + " gözlənilən: " + expectedVersion + "). Məlumatı yenidən oxuyub təkrar cəhd edin.");
        this.table = table;
        this.versionColumn = versionColumn;
        this.expectedVersion = expectedVersion;
    }

    public String getTable() {
        return table;
    }

    public String getVersionColumn() {
        return versionColumn;
    }

    public Object getExpectedVersion() {
        return expectedVersion;
    }
}
