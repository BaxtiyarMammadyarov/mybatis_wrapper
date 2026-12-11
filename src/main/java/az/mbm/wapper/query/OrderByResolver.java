package az.mbm.wapper.query;

import az.mbm.wapper.core.InvalidQueryException;
import az.mbm.wapper.query.QueryContext.AggregateColumn;
import az.mbm.wapper.query.QueryContext.OrderByColumn;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ORDER BY hissəsini qurur:
 * 1. orderBy(column, direction) ilə əl ilə verilənlər
 * 2. agg(..., orderDirection) ilə verilənlər
 * 3. orderBy(List) ilə frontend-dən gələnlər: [{"productName": "asc"}]
 *    Sahə adı SELECT siyahısından tapılır (nəticədəki açar ilə eyni ad): productName -> t1.product_name.
 *    SELECT-də olmayan sahə ilə sıralamaq olmaz -> InvalidQueryException (SQL injection mümkün deyil).
 * 4. Yuxarıdakıların heç biri yoxdursa: defaultOrderBy(...) ilə verilənlər.
 */
public final class OrderByResolver {

    private static final Pattern AS_ALIAS = Pattern.compile(
            "^(.*\\S)\\s+(?i:as)\\s+(\"?)([A-Za-z_][A-Za-z0-9_]*)\\2$", Pattern.DOTALL);
    private static final Pattern COLUMN_REF = Pattern.compile("[A-Za-z_]\\w*(\\.[A-Za-z_]\\w*)*");
    private static final Pattern SAFE_FIELD = Pattern.compile("[A-Za-z_]\\w*");

    private OrderByResolver() {
    }

    public static List<String> resolve(QueryContext query) {
        List<String> parts = new ArrayList<>();
        for (OrderByColumn col : query.getOrderByColumns()) {
            parts.add(col.getColumn() + " " + col.getDirection());
        }
        for (AggregateColumn agg : query.getAggregates()) {
            if (agg.getOrderDirection() != null && !agg.getOrderDirection().isBlank()) {
                parts.add(quote(agg.getAlias()) + " " + normalizeDirection(agg.getOrderDirection(), agg.getAlias()));
            }
        }

        List<Map<String, String>> requested = query.getRequestedOrders();
        if (requested != null && !requested.isEmpty()) {
            Map<String, String> sortable = sortableFields(query);
            for (Map<String, String> entry : requested) {
                if (entry == null) {
                    continue;
                }
                for (Map.Entry<String, String> e : entry.entrySet()) {
                    String target = resolveField(query, sortable, e.getKey());
                    parts.add(target + " " + normalizeDirection(e.getValue(), e.getKey()));
                }
            }
        }

        if (parts.isEmpty()) {
            for (OrderByColumn col : query.getDefaultOrders()) {
                parts.add(col.getColumn() + " " + col.getDirection());
            }
        }
        return parts;
    }

    /**
     * Sıralana bilən sahələr: nəticə açarı (camelCase) -> ORDER BY-da yazılacaq ifadə.
     */
    static Map<String, String> sortableFields(QueryContext query) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (String col : query.getSelectColumns()) {
            String c = col.trim();
            Matcher m = AS_ALIAS.matcher(c);
            if (m.matches()) {
                String label = m.group(3);
                String target = m.group(2).isEmpty() ? label : quote(label);
                fields.putIfAbsent(snakeToCamel(label), target);
            } else if (COLUMN_REF.matcher(c).matches()) {
                String label = c.substring(c.lastIndexOf('.') + 1);
                fields.putIfAbsent(snakeToCamel(label), c);
            }
        }
        for (AggregateColumn agg : query.getAggregates()) {
            fields.putIfAbsent(snakeToCamel(agg.getAlias()), quote(agg.getAlias()));
        }
        return fields;
    }

    private static String resolveField(QueryContext query, Map<String, String> sortable, String field) {
        if (field == null || field.isBlank()) {
            throw new InvalidQueryException("Sıralama sahəsi boşdur");
        }
        String key = field.trim();
        String target = sortable.get(key);
        if (target == null && key.indexOf('_') >= 0) {
            target = sortable.get(snakeToCamel(key));
        }
        if (target != null) {
            return target;
        }
        // SELECT * - sütunlar məlum deyil: əsas cədvəlin sütunu kimi qəbul et (yalnız təhlükəsiz ad)
        if (query.getSelectColumns().isEmpty() && query.getAggregates().isEmpty() && SAFE_FIELD.matcher(key).matches()) {
            String owner = query.getFromAlias() != null ? query.getFromAlias() : query.getFromTable();
            return owner + "." + camelToSnake(key);
        }
        throw new InvalidQueryException("Naməlum sıralama sahəsi: '" + field
                + "'. Mümkün sahələr: " + sortable.keySet());
    }

    public static String normalizeDirection(String direction, String field) {
        if (direction == null || direction.isBlank()) {
            return "ASC";
        }
        String d = direction.trim().toUpperCase(Locale.ROOT);
        if (!d.equals("ASC") && !d.equals("DESC")) {
            throw new InvalidQueryException("Yanlış sıralama istiqaməti: '" + direction + "' (" + field
                    + "). Mümkün: asc, desc");
        }
        return d;
    }

    private static String quote(String alias) {
        return alias.startsWith("\"") ? alias : "\"" + alias + "\"";
    }

    public static String snakeToCamel(String key) {
        if (key == null || key.indexOf('_') < 0) {
            return key;
        }
        StringBuilder sb = new StringBuilder(key.length());
        boolean upperNext = false;
        for (char c : key.toCharArray()) {
            if (c == '_') {
                upperNext = sb.length() > 0;
            } else if (upperNext) {
                sb.append(Character.toUpperCase(c));
                upperNext = false;
            } else {
                sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }

    static String camelToSnake(String field) {
        return field.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }
}
