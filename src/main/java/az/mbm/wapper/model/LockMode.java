package az.mbm.wapper.model;

/**
 * Pessimistic kilid növü (PostgreSQL sətir kilidləri).
 * <ul>
 *   <li>UPDATE - FOR UPDATE: sətri dəyişmək / silmək üçün; digər FOR UPDATE / FOR SHARE və UPDATE-lər gözləyir.</li>
 *   <li>NO_KEY_UPDATE - FOR NO KEY UPDATE: açar sütunları dəyişmədən yeniləmə üçün; bu sətrə FK ilə istinad edən
 *       insert-ləri bloklamır. Adi UPDATE-lər üçün tövsiyə olunur.</li>
 *   <li>SHARE - FOR SHARE: oxunan sətir əməliyyat bitənə qədər dəyişməsin; digər oxuyanlar bloklanmır.</li>
 *   <li>KEY_SHARE - FOR KEY SHARE: yalnız açarın dəyişməsinin / silinmənin qarşısını alır.</li>
 * </ul>
 */
public enum LockMode {
    UPDATE("FOR UPDATE"),
    NO_KEY_UPDATE("FOR NO KEY UPDATE"),
    SHARE("FOR SHARE"),
    KEY_SHARE("FOR KEY SHARE");

    private final String sql;

    LockMode(String sql) {
        this.sql = sql;
    }

    public String getSql() {
        return sql;
    }
}
