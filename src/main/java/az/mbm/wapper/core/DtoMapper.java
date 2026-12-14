package az.mbm.wapper.core;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Nəticə sətrini ({@code Map<String, Object>}, açarlar camelCase) sinfə görə avtomatik DTO-ya çevirir.
 * {@code MyBatisQuery.executeAs(Dto.class)}, {@code SelectTable.mapTo(Dto.class)}, {@code cursor(Dto.class)}
 * bunu istifadə edir; birbaşa da çağırmaq olar: {@code DtoMapper.map(row, Dto.class)}.
 *
 * <p>Sütun -> sahə uyğunlaşdırması ada görədir, alt xətt və hərf böyüklüyü nəzərə alınmır:
 * {@code fk_item_id}, {@code fkItemId}, {@code FKITEMID} eyni sahəyə ({@code fkItemId}) düşür.
 *
 * <ul>
 *   <li><b>record:</b> kanonik konstruktor ilə; nəticədə olmayan komponent null (primitivdə 0 / false) olur.</li>
 *   <li><b>adi sinif:</b> parametrsiz konstruktor (private də olar) + sahələr (üst siniflərinki də) birbaşa yazılır.
 *       static / final sahələr atlanır. Lombok {@code @Data}, {@code @NoArgsConstructor} DTO-ları işləyir.</li>
 *   <li><b>skalyar tip</b> ({@code String}, {@code Long}, {@code BigDecimal}, {@code LocalDate}, enum ...):
 *       sətirdə bir sütun olmalıdır, onun dəyəri qaytarılır: {@code executeAs(String.class)}.</li>
 *   <li><b>Map / Row / Object:</b> sətrin özü qaytarılır.</li>
 * </ul>
 * DTO-da olmayan sütunlar atlanır; DTO-nun nəticədə olmayan sahələri default dəyərdə qalır.
 * Dəyərlər sahənin tipinə çevrilir (bax {@link Row#get(String, Class)}); çevrilə bilməsə və ya DTO
 * qurula bilməsə {@link DtoMappingException}.
 *
 * <p>Sinfin strukturu bir dəfə oxunub yadda saxlanılır (thread-safe).
 */
public final class DtoMapper {

    private static final Map<Class<?>, Function<Map<String, ?>, ?>> CACHE = new ConcurrentHashMap<>();

    private DtoMapper() {
    }

    /** Sətri verilən tipə çevirir. null sətir: skalyar tip üçün null, DTO üçün bütün sahələri default olan obyekt */
    @SuppressWarnings("unchecked")
    public static <T> T map(Map<String, ?> row, Class<T> type) {
        if (type == null) {
            throw new IllegalArgumentException("DTO tipi null ola bilməz");
        }
        return (T) CACHE.computeIfAbsent(type, DtoMapper::create).apply(row);
    }

    /** {@code Function<Row, T>} kimi: {@code cursor(DtoMapper.of(Dto.class).andThen(...))} */
    public static <T> Function<Row, T> of(Class<T> type) {
        if (type == null) {
            throw new IllegalArgumentException("DTO tipi null ola bilməz");
        }
        return row -> map(row, type);
    }

    // ---------- qurulma ----------

    private static Function<Map<String, ?>, ?> create(Class<?> type) {
        if (type.isAssignableFrom(Row.class)) {          // Map, Row, Object, LinkedHashMap ...
            return row -> row == null ? null : (row instanceof Row ? row : new Row(row));
        }
        if (ValueConverter.isSimpleType(type)) {
            return row -> scalar(row, type);
        }
        if (type.isInterface() || Modifier.isAbstract(type.getModifiers()) || type.isArray()) {
            throw new DtoMappingException(type.getName() + ": interfeys / abstrakt sinif / massiv DTO ola bilməz; "
                    + "konkret sinif, record və ya executeAs(row -> ...) funksiyası istifadə edin");
        }
        if (type.isRecord()) {
            return recordMapper(type);
        }
        return beanMapper(type);
    }

    private static Object scalar(Map<String, ?> row, Class<?> type) {
        if (row == null || row.isEmpty()) {
            return ValueConverter.defaultValue(type);
        }
        if (row.size() > 1) {
            throw new DtoMappingException(type.getName() + " skalyar tipdir, sətirdə isə " + row.size()
                    + " sütun var " + row.keySet() + ". Bir sütun seçin və ya DTO sinfi istifadə edin");
        }
        Map.Entry<String, ?> only = row.entrySet().iterator().next();
        Object value = convert(only.getValue(), type, type.getSimpleName(), only.getKey());
        return value != null ? value : ValueConverter.defaultValue(type);
    }

    private static Function<Map<String, ?>, ?> recordMapper(Class<?> type) {
        RecordComponent[] components = type.getRecordComponents();
        Class<?>[] types = new Class<?>[components.length];
        Map<String, Integer> indexByKey = new HashMap<>();
        for (int i = 0; i < components.length; i++) {
            types[i] = components[i].getType();
            indexByKey.put(normalizeKey(components[i].getName()), i);
        }
        Constructor<?> constructor;
        try {
            constructor = type.getDeclaredConstructor(types);
            constructor.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new DtoMappingException(type.getName() + ": record-un kanonik konstruktoru tapılmadı", e);
        }

        return row -> {
            Object[] args = new Object[components.length];
            if (row != null) {
                for (Map.Entry<String, ?> e : row.entrySet()) {
                    Integer i = indexByKey.get(normalizeKey(e.getKey()));
                    if (i != null) {
                        args[i] = convert(e.getValue(), types[i], type.getSimpleName() + "." + components[i].getName(), e.getKey());
                    }
                }
            }
            for (int i = 0; i < args.length; i++) {
                if (args[i] == null) {
                    args[i] = ValueConverter.defaultValue(types[i]);
                }
            }
            return instantiate(constructor, args);
        };
    }

    private static Function<Map<String, ?>, ?> beanMapper(Class<?> type) {
        if (type.getEnclosingClass() != null && !Modifier.isStatic(type.getModifiers()) && !type.isLocalClass()) {
            throw new DtoMappingException(type.getName() + ": daxili (non-static) sinif DTO ola bilməz; sinfi static edin");
        }
        Constructor<?> constructor;
        try {
            constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
        } catch (NoSuchMethodException e) {
            throw new DtoMappingException(type.getName() + ": parametrsiz konstruktor yoxdur. Əlavə edin "
                    + "(Lombok: @NoArgsConstructor), record istifadə edin və ya executeAs(row -> new Dto(...)) yazın", e);
        } catch (RuntimeException e) {
            throw new DtoMappingException(type.getName() + ": konstruktora giriş mümkün deyil", e);
        }

        List<Class<?>> hierarchy = new ArrayList<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            hierarchy.add(0, c);
        }
        Map<String, Field> fieldsByKey = new LinkedHashMap<>();
        for (Class<?> c : hierarchy) {
            for (Field f : c.getDeclaredFields()) {
                int mod = f.getModifiers();
                if (Modifier.isStatic(mod) || Modifier.isFinal(mod) || f.isSynthetic()) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                } catch (RuntimeException e) {
                    throw new DtoMappingException(type.getName() + "." + f.getName() + " sahəsinə giriş mümkün deyil", e);
                }
                fieldsByKey.put(normalizeKey(f.getName()), f);   // alt sinfin sahəsi üstün tutulur
            }
        }
        if (fieldsByKey.isEmpty()) {
            throw new DtoMappingException(type.getName() + ": yazıla bilən sahə yoxdur (static / final olmayan)");
        }

        return row -> {
            Object dto = instantiate(constructor);
            if (row != null) {
                for (Map.Entry<String, ?> e : row.entrySet()) {
                    Field f = fieldsByKey.get(normalizeKey(e.getKey()));
                    if (f == null || e.getValue() == null) {
                        continue;
                    }
                    Object value = convert(e.getValue(), f.getType(), type.getSimpleName() + "." + f.getName(), e.getKey());
                    try {
                        f.set(dto, value);
                    } catch (IllegalAccessException ex) {
                        throw new DtoMappingException(type.getName() + "." + f.getName() + " sahəsi yazıla bilmədi", ex);
                    }
                }
            }
            return dto;
        };
    }

    // ---------- köməkçilər ----------

    private static Object convert(Object value, Class<?> type, String target, String column) {
        try {
            return ValueConverter.convert(value, type);
        } catch (DtoMappingException e) {
            throw new DtoMappingException("'" + column + "' sütunu -> " + target + ": " + e.getMessage(), e);
        }
    }

    private static Object instantiate(Constructor<?> constructor, Object... args) {
        try {
            return constructor.newInstance(args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;   // record-un öz yoxlaması (compact constructor) atdığı xəta
            }
            throw new DtoMappingException(constructor.getDeclaringClass().getName() + " yaradıla bilmədi", cause);
        } catch (ReflectiveOperationException e) {
            throw new DtoMappingException(constructor.getDeclaringClass().getName() + " yaradıla bilmədi", e);
        }
    }

    /** fk_item_id, fkItemId, FK_ITEM_ID -> fkitemid */
    private static String normalizeKey(String name) {
        return name.replace("_", "").toLowerCase(Locale.ROOT);
    }
}
