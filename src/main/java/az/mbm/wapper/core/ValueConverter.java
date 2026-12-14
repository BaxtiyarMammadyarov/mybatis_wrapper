package az.mbm.wapper.core;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * JDBC-nin qaytardığı dəyəri DTO sahəsinin tipinə çevirir (Row.getLong, DtoMapper).
 *
 * <p>Qaydalar:
 * <ul>
 *   <li>Dəyər artıq lazım olan tipdədirsə olduğu kimi qaytarılır.</li>
 *   <li>Ədədlər: istənilən Number/String -> Integer, Long, Short, Byte, Double, Float, BigDecimal, BigInteger.
 *       Tam tipə çevirəndə kəsr hissə və ya daşma varsa xəta verilir (dəqiqlik sakitcə itməsin).</li>
 *   <li>Boolean: Number (0 = false), "true/false", "t/f", "1/0", "y/n", "yes/no".</li>
 *   <li>Tarix/vaxt: java.sql.Timestamp/Date/Time, OffsetDateTime, LocalDateTime ->
 *       LocalDateTime, LocalDate, LocalTime, Instant, OffsetDateTime, ZonedDateTime.</li>
 *   <li>Enum və UUID mətndən; String istənilən dəyərdən (toString).</li>
 * </ul>
 * Çevrilə bilməyən dəyər üçün {@link DtoMappingException}.
 */
final class ValueConverter {

    private static final Map<Class<?>, Class<?>> BOXED = Map.of(
            int.class, Integer.class, long.class, Long.class, double.class, Double.class,
            float.class, Float.class, short.class, Short.class, byte.class, Byte.class,
            boolean.class, Boolean.class, char.class, Character.class);

    private ValueConverter() {
    }

    /**
     * Skalyar ("sadə") tip: bir sütunun dəyəri kimi qaytarıla bilən tip. executeAs(Long.class) kimi
     * çağırışlarda sətir DTO kimi yox, tək sütun dəyəri kimi çevrilir.
     */
    static boolean isSimpleType(Class<?> type) {
        return type.isPrimitive()
                || BOXED.containsValue(type)
                || type == String.class
                || Number.class.isAssignableFrom(type)
                || type.isEnum()
                || type == UUID.class
                || type == byte[].class
                || java.time.temporal.Temporal.class.isAssignableFrom(type)
                || java.util.Date.class.isAssignableFrom(type);
    }

    /** Primitiv tip üçün default dəyər (0, false); obyekt tipi üçün null */
    static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == char.class) {
            return '\0';
        }
        return convert(0, type);
    }

    @SuppressWarnings("unchecked")
    static <T> T convert(Object value, Class<T> type) {
        if (value == null) {
            return null;
        }
        Class<?> target = type.isPrimitive() ? BOXED.get(type) : type;
        if (target.isInstance(value)) {
            return (T) value;
        }
        Object result;
        try {
            result = convertOrNull(value, target);
        } catch (IllegalArgumentException e) {   // UUID.fromString və s.
            throw new DtoMappingException("'" + preview(value) + "' " + target.getName()
                    + " tipinə çevrilə bilmir: " + e.getMessage(), e);
        }
        if (result == null) {
            throw new DtoMappingException(value.getClass().getName() + " tipli dəyər " + target.getName()
                    + " tipinə çevrilə bilmir: " + preview(value));
        }
        return (T) result;
    }

    private static Object convertOrNull(Object value, Class<?> target) {
        if (target == String.class) {
            return value instanceof byte[] ? null : value.toString();
        }
        if (target == Object.class) {
            return value;
        }
        if (Number.class.isAssignableFrom(target)) {
            return toNumber(value, target);
        }
        if (target == Boolean.class) {
            return toBoolean(value);
        }
        if (target == Character.class) {
            String s = value.toString();
            return s.length() == 1 ? s.charAt(0) : null;
        }
        if (target.isEnum()) {
            return toEnum(value.toString().trim(), target);
        }
        if (target == UUID.class) {
            return UUID.fromString(value.toString().trim());
        }
        return toTemporal(value, target);
    }

    // ---------- ədədlər ----------

    private static Object toNumber(Object value, Class<?> target) {
        BigDecimal decimal;
        if (value instanceof BigDecimal) {
            decimal = (BigDecimal) value;
        } else if (value instanceof BigInteger) {
            decimal = new BigDecimal((BigInteger) value);
        } else if (value instanceof Double || value instanceof Float) {
            double d = ((Number) value).doubleValue();
            if (target == Double.class) {
                return d;
            }
            if (target == Float.class) {
                return (float) d;
            }
            decimal = BigDecimal.valueOf(d);
        } else if (value instanceof Number) {
            decimal = BigDecimal.valueOf(((Number) value).longValue());
        } else if (value instanceof CharSequence) {
            try {
                decimal = new BigDecimal(value.toString().trim());
            } catch (NumberFormatException e) {
                throw new DtoMappingException("'" + preview(value) + "' ədədə çevrilə bilmir (" + target.getSimpleName() + ")", e);
            }
        } else if (value instanceof Boolean) {
            decimal = (Boolean) value ? BigDecimal.ONE : BigDecimal.ZERO;
        } else {
            return null;
        }

        try {
            if (target == BigDecimal.class) {
                return decimal;
            }
            if (target == BigInteger.class) {
                return decimal.toBigIntegerExact();
            }
            if (target == Long.class) {
                return decimal.longValueExact();
            }
            if (target == Integer.class) {
                return decimal.intValueExact();
            }
            if (target == Short.class) {
                return decimal.shortValueExact();
            }
            if (target == Byte.class) {
                return decimal.byteValueExact();
            }
            if (target == Double.class) {
                return decimal.doubleValue();
            }
            if (target == Float.class) {
                return decimal.floatValue();
            }
        } catch (ArithmeticException e) {
            throw new DtoMappingException(decimal.toPlainString() + " dəyəri " + target.getSimpleName()
                    + " tipinə dəqiqlik itirmədən sığmır; sahəni BigDecimal / Double edin", e);
        }
        return null;
    }

    private static Object toBoolean(Object value) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0;
        }
        switch (value.toString().trim().toLowerCase(Locale.ROOT)) {
            case "true": case "t": case "1": case "y": case "yes":
                return true;
            case "false": case "f": case "0": case "n": case "no":
                return false;
            default:
                return null;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object toEnum(String name, Class<?> target) {
        Class<? extends Enum> enumType = (Class<? extends Enum>) target;
        for (Enum constant : enumType.getEnumConstants()) {
            if (constant.name().equals(name)) {
                return constant;
            }
        }
        for (Enum constant : enumType.getEnumConstants()) {
            if (constant.name().equalsIgnoreCase(name)) {
                return constant;
            }
        }
        throw new DtoMappingException("'" + name + "' " + target.getName() + " enum-unun sabiti deyil");
    }

    // ---------- tarix / vaxt ----------

    private static Object toTemporal(Object value, Class<?> target) {
        LocalDateTime local = toLocalDateTime(value);
        if (target == LocalDateTime.class) {
            return local;
        }
        if (target == LocalDate.class) {
            if (value instanceof java.sql.Date) {
                return ((java.sql.Date) value).toLocalDate();
            }
            return local != null ? local.toLocalDate() : null;
        }
        if (target == LocalTime.class) {
            if (value instanceof java.sql.Time) {
                return ((java.sql.Time) value).toLocalTime();
            }
            return local != null ? local.toLocalTime() : null;
        }
        Instant instant = toInstant(value, local);
        if (instant == null) {
            return null;
        }
        if (target == Instant.class) {
            return instant;
        }
        if (target == OffsetDateTime.class) {
            return instant.atZone(ZoneId.systemDefault()).toOffsetDateTime();
        }
        if (target == ZonedDateTime.class) {
            return instant.atZone(ZoneId.systemDefault());
        }
        if (target == java.sql.Timestamp.class) {
            return java.sql.Timestamp.from(instant);
        }
        if (target == java.util.Date.class) {
            return java.util.Date.from(instant);
        }
        return null;
    }

    private static LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof java.sql.Timestamp) {
            return ((java.sql.Timestamp) value).toLocalDateTime();
        }
        if (value instanceof java.sql.Date) {
            return ((java.sql.Date) value).toLocalDate().atStartOfDay();
        }
        if (value instanceof LocalDateTime) {
            return (LocalDateTime) value;
        }
        if (value instanceof LocalDate) {
            return ((LocalDate) value).atStartOfDay();
        }
        if (value instanceof OffsetDateTime) {
            return ((OffsetDateTime) value).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        }
        if (value instanceof ZonedDateTime) {
            return ((ZonedDateTime) value).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        }
        if (value instanceof Instant) {
            return LocalDateTime.ofInstant((Instant) value, ZoneId.systemDefault());
        }
        return null;
    }

    private static Instant toInstant(Object value, LocalDateTime local) {
        if (value instanceof java.sql.Timestamp) {
            return ((java.sql.Timestamp) value).toInstant();
        }
        if (value instanceof OffsetDateTime) {
            return ((OffsetDateTime) value).toInstant();
        }
        if (value instanceof ZonedDateTime) {
            return ((ZonedDateTime) value).toInstant();
        }
        if (value instanceof Instant) {
            return (Instant) value;
        }
        if (value instanceof java.util.Date && !(value instanceof java.sql.Date) && !(value instanceof java.sql.Time)) {
            return ((java.util.Date) value).toInstant();
        }
        return local != null ? local.atZone(ZoneId.systemDefault()).toInstant() : null;
    }

    private static String preview(Object value) {
        String s = String.valueOf(value);
        return s.length() > 50 ? s.substring(0, 50) + "..." : s;
    }
}
