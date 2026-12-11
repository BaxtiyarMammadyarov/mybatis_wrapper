package az.mbm.wapper.core;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * INSERT / UPDATE üçün ortaq köməkçilər: ad yoxlaması, dırnaqlama, sətrin sütun -> dəyər xəritəsinə çevrilməsi.
 *
 * Sütun və cədvəl adları SQL-ə dırnaq içində yazılır ("user", "order" kimi rezerv sözlər də işləsin deyə),
 * ona görə yalnız sadə identifikatorlar qəbul olunur ([A-Za-z_][A-Za-z0-9_$]*). Bu, Map açarları
 * frontend-dən gəlsə belə SQL injection-un qarşısını alır.
 */
final class WriteSupport {

    /** Bir statement-də parametr sayı limiti (PostgreSQL JDBC: 32767) */
    static final int MAX_PARAMS_PER_STATEMENT = 32_000;

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_$]*");
    private static final Map<Class<?>, List<FieldColumn>> FIELD_CACHE = new ConcurrentHashMap<>();

    private WriteSupport() {
    }

    // ---------- adlar ----------

    /** "cash_flow" -> "cash_flow"; "backlog.user" -> "backlog"."user" */
    static String quotedTable(String table) {
        if (table == null || table.isBlank()) {
            throw new InvalidQueryException("Cədvəl adı boşdur");
        }
        String[] parts = table.trim().split("\\.", -1);
        if (parts.length > 2) {
            throw new InvalidQueryException("Yanlış cədvəl adı: '" + table + "'");
        }
        List<String> quoted = new ArrayList<>();
        for (String part : parts) {
            quoted.add(quote(requireIdentifier(part, "cədvəl adı", table)));
        }
        return String.join(".", quoted);
    }

    /**
     * Sütun adını cədvələ görə normallaşdırır: "cash_flow.fk_item_id", "fk_item_id", "fkItemId", "FK_ITEM_ID"
     * -> "fk_item_id". Önək başqa cədvəlin adıdırsa xəta verir.
     */
    static String column(String table, String column) {
        if (column == null || column.isBlank()) {
            throw new InvalidQueryException(table + ": sütun adı boşdur");
        }
        String name = column.trim();
        int dot = name.lastIndexOf('.');
        if (dot >= 0) {
            String prefix = name.substring(0, dot);
            String t = table.trim();
            String simpleTable = t.substring(t.lastIndexOf('.') + 1);
            if (!prefix.equalsIgnoreCase(simpleTable) && !prefix.equalsIgnoreCase(t)) {
                throw new InvalidQueryException("'" + column + "' sütunu '" + table + "' cədvəlinə aid deyil");
            }
            name = name.substring(dot + 1);
        }
        return requireIdentifier(toColumnName(name), "sütun adı", column);
    }

    static String quote(String identifier) {
        return "\"" + identifier + "\"";
    }

    /** ID / FK_ID -> id / fk_id; fkItemId -> fk_item_id; fk_item_id olduğu kimi */
    private static String toColumnName(String key) {
        if (key.equals(key.toUpperCase(Locale.ROOT))) {
            return key.toLowerCase(Locale.ROOT);
        }
        if (!key.equals(key.toLowerCase(Locale.ROOT))) {
            return camelToSnake(key);
        }
        return key;
    }

    private static String camelToSnake(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    private static String requireIdentifier(String name, String what, String original) {
        if (name == null || !IDENTIFIER.matcher(name).matches()) {
            throw new InvalidQueryException("Yanlış " + what + ": '" + original + "'");
        }
        return name;
    }

    // ---------- dəyərlər ----------

    /** null, boş / yalnız boşluqdan ibarət mətn, boş kolleksiya və ya massiv */
    static boolean isEmptyValue(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof CharSequence) {
            return value.toString().isBlank();
        }
        if (value instanceof Collection) {
            return ((Collection<?>) value).isEmpty();
        }
        return value.getClass().isArray() && !(value instanceof byte[]) && Array.getLength(value) == 0;
    }

    /** Collection / massiv / tək dəyər -> List */
    static List<Object> asList(Object value) {
        if (value instanceof Collection) {
            return new ArrayList<>((Collection<?>) value);
        }
        if (value != null && value.getClass().isArray() && !(value instanceof byte[])) {
            int length = Array.getLength(value);
            List<Object> list = new ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                list.add(Array.get(value, i));
            }
            return list;
        }
        return new ArrayList<>(Collections.singletonList(value));
    }

    static boolean isMultiValue(Object value) {
        return value instanceof Collection
                || (value != null && value.getClass().isArray() && !(value instanceof byte[]));
    }

    // ---------- sətirlər ----------

    /**
     * Sətri sütun -> dəyər xəritəsinə çevirir.
     * Map: açarlar sütun adlarıdır (cədvəl önəkli, snake_case və ya camelCase).
     * Model obyekti: bütün (static / transient olmayan) sahələr, dəyəri null olanlar da.
     */
    static LinkedHashMap<String, Object> toRow(String table, Object row) {
        if (row == null) {
            throw new InvalidQueryException(table + ": sətir null ola bilməz");
        }
        LinkedHashMap<String, Object> result = new LinkedHashMap<>();
        if (row instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) row).entrySet()) {
                if (!(entry.getKey() instanceof String)) {
                    throw new InvalidQueryException(table + ": Map açarı sütun adı (String) olmalıdır: " + entry.getKey());
                }
                String col = column(table, (String) entry.getKey());
                if (result.containsKey(col)) {
                    throw new InvalidQueryException(table + ": '" + col + "' sütunu sətirdə iki dəfə verilib");
                }
                result.put(col, entry.getValue());
            }
            return result;
        }
        Class<?> type = row.getClass();
        if (type.isPrimitive() || type.isArray() || type.isEnum() || type.getName().startsWith("java.")) {
            throw new InvalidQueryException(table + ": sətir Map və ya model obyekti olmalıdır, verilən: " + type.getName());
        }
        for (FieldColumn fc : fieldsOf(type)) {
            result.put(fc.column, fc.get(row));
        }
        if (result.isEmpty()) {
            throw new InvalidQueryException(table + ": " + type.getName() + " sinfində sahə yoxdur");
        }
        return result;
    }

    private static List<FieldColumn> fieldsOf(Class<?> type) {
        return FIELD_CACHE.computeIfAbsent(type, WriteSupport::scanFields);
    }

    /**
     * Sahə -> sütun. Generasiya olunmuş modeldə Col sinfi varsa, ad oradan götürülür (fkItemId -> fk_item_id,
     * col1 -> col_1); yoxdursa camelCase -> snake_case.
     */
    private static List<FieldColumn> scanFields(Class<?> type) {
        List<Class<?>> hierarchy = new ArrayList<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            hierarchy.add(0, c);
        }

        Map<String, String> columnsByKey = new HashMap<>();
        for (Class<?> c : hierarchy) {
            for (Class<?> inner : c.getDeclaredClasses()) {
                if (!inner.getSimpleName().equals("Col")) {
                    continue;
                }
                for (Field f : inner.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) && f.getType() == String.class) {
                        try {
                            f.setAccessible(true);
                            String col = (String) f.get(null);
                            if (col != null) {
                                columnsByKey.put(normalizeKey(col), col);
                            }
                        } catch (ReflectiveOperationException | RuntimeException ignored) {
                            // oxuna bilməyən sabit - camelCase -> snake_case istifadə olunacaq
                        }
                    }
                }
            }
        }

        Map<String, FieldColumn> byColumn = new LinkedHashMap<>();
        for (Class<?> c : hierarchy) {
            for (Field f : c.getDeclaredFields()) {
                int mod = f.getModifiers();
                if (Modifier.isStatic(mod) || Modifier.isTransient(mod) || f.isSynthetic()) {
                    continue;
                }
                String col = columnsByKey.getOrDefault(normalizeKey(f.getName()), camelToSnake(f.getName()));
                requireIdentifier(col, "sütun adı", type.getSimpleName() + "." + f.getName());
                f.setAccessible(true);
                byColumn.put(col, new FieldColumn(f, col));   // alt sinfin sahəsi üstün tutulur
            }
        }
        return List.copyOf(byColumn.values());
    }

    private static String normalizeKey(String name) {
        return name.replace("_", "").toLowerCase(Locale.ROOT);
    }

    private static final class FieldColumn {
        final Field field;
        final String column;

        FieldColumn(Field field, String column) {
            this.field = field;
            this.column = column;
        }

        Object get(Object target) {
            try {
                return field.get(target);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Sahə oxuna bilmədi: " + field, e);
            }
        }
    }
}
