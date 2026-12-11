package az.mbm.wapper.query;

import az.mbm.wapper.model.LockWait;
import az.mbm.wapper.query.QueryContext.JoinClause;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * SELECT-in kilid hissəsi: FOR UPDATE [OF t] [NOWAIT | SKIP LOCKED].
 *
 * OF: verilməyibsə və sorğuda JOIN varsa, yalnız əsas cədvəl kilidlənir (OF əsas cədvəl / alias).
 * Bu həm join olunan sorğu-cədvəllərin lazımsız kilidlənməsinin, həm də PostgreSQL-in
 * "FOR UPDATE cannot be applied to the nullable side of an outer join" xətasının qarşısını alır.
 * Cədvəl adı verilib, amma cədvəlin alias-ı varsa, alias yazılır.
 */
public final class LockClause {

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_$]*");

    private LockClause() {
    }

    /** Kilid qaydalarını yoxlayır; pozulubsa IllegalStateException (proqramçı xətası) */
    public static void validate(QueryContext query) {
        if (query.getLockMode() == null) {
            if (query.getLockWait() != LockWait.WAIT || !query.getLockOf().isEmpty()) {
                throw new IllegalStateException("noWait() / skipLocked() / lockOf() yalnız forUpdate(), forNoKeyUpdate(), "
                        + "forShare() və ya lock(...) ilə birlikdə istifadə olunur");
            }
            return;
        }
        List<String> problems = new ArrayList<>();
        if (!query.getGroupByColumns().isEmpty()) problems.add("GROUP BY");
        if (!query.getAggregates().isEmpty()) problems.add("agg(...)");
        if (!query.getHavingFilters().isEmpty()) problems.add("HAVING");
        if (query.isDistinct()) problems.add("DISTINCT");
        if (!problems.isEmpty()) {
            throw new IllegalStateException(query.getLockMode().getSql() + " " + problems
                    + " ilə birlikdə işləmir: kilid konkret sətirlərə qoyulur, qruplaşdırılmış nəticəyə yox");
        }
        resolveTargets(query);
    }

    /** " FOR UPDATE OF t NOWAIT" və ya "" */
    public static String render(QueryContext query) {
        if (query.getLockMode() == null) {
            return "";
        }
        StringBuilder sql = new StringBuilder(" ").append(query.getLockMode().getSql());
        List<String> targets = resolveTargets(query);
        if (!targets.isEmpty()) {
            sql.append(" OF ").append(String.join(", ", targets));
        }
        if (query.getLockWait() != LockWait.WAIT) {
            sql.append(" ").append(query.getLockWait().getSql());
        }
        return sql.toString();
    }

    private static List<String> resolveTargets(QueryContext query) {
        Set<String> result = new LinkedHashSet<>();
        if (query.getLockOf().isEmpty()) {
            if (!query.getJoins().isEmpty()) {
                result.add(nameInQuery(query.getFromTable(), query.getFromAlias()));
            }
            return new ArrayList<>(result);
        }
        for (String target : query.getLockOf()) {
            result.add(resolve(query, target));
        }
        return new ArrayList<>(result);
    }

    /** Cədvəl adı və ya alias -> sorğuda istifadə olunan ad (alias varsa alias) */
    private static String resolve(QueryContext query, String target) {
        String name = target == null ? "" : target.trim();
        if (name.equals(query.getFromAlias()) || (name.equals(query.getFromTable()))) {
            return nameInQuery(query.getFromTable(), query.getFromAlias());
        }
        for (JoinClause join : query.getJoins()) {
            if (name.equals(join.getAlias())) {
                return join.getAlias();
            }
        }
        for (JoinClause join : query.getJoins()) {
            if (name.equals(join.getTable())) {
                return nameInQuery(join.getTable(), join.getAlias());
            }
        }
        throw new IllegalStateException("lockOf: '" + target + "' sorğunun FROM / JOIN hissəsində yoxdur");
    }

    private static String nameInQuery(String table, String alias) {
        String name = alias != null ? alias : table.substring(table.lastIndexOf('.') + 1);
        if (!IDENTIFIER.matcher(name).matches()) {
            throw new IllegalStateException("Kilid üçün yanlış cədvəl adı: '" + name + "'");
        }
        return name;
    }
}
