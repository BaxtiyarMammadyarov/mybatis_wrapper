package az.mbm.wapper.generator;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.*;
import java.util.*;

/**
 * Database-dən POJO model-ləri auto-generate edən generator
 */
public class ModelGenerator {
    
    private String jdbcUrl;
    private String username;
    private String password;
    private String targetPackage;
    private String targetPath;
    private List<String> schemas = new ArrayList<>();
    private String driverClass = "org.postgresql.Driver";

    // İstifadəçi tip xəritələri: DB tip adı (numeric, int8, timestamp...) -> Java tipi
    private final Map<String, String> typeMappings = new LinkedHashMap<>();
    // Sütun üzrə xəritə: "cash_flow.total_price" -> Java tipi (typeMappings-dən üstündür)
    private final Map<String, String> columnTypeMappings = new LinkedHashMap<>();

    // Qısa adlar: "BigDecimal" yazmaq kifayətdir
    private static final Map<String, String> JAVA_TYPE_ALIASES = Map.ofEntries(
            Map.entry("bigdecimal", "java.math.BigDecimal"),
            Map.entry("biginteger", "java.math.BigInteger"),
            Map.entry("localdate", "java.time.LocalDate"),
            Map.entry("localdatetime", "java.time.LocalDateTime"),
            Map.entry("localtime", "java.time.LocalTime"),
            Map.entry("offsetdatetime", "java.time.OffsetDateTime"),
            Map.entry("instant", "java.time.Instant"),
            Map.entry("uuid", "java.util.UUID"),
            Map.entry("date", "java.util.Date"),
            Map.entry("timestamp", "java.sql.Timestamp"),
            Map.entry("long", "Long"),
            Map.entry("integer", "Integer"),
            Map.entry("int", "Integer"),
            Map.entry("short", "Short"),
            Map.entry("double", "Double"),
            Map.entry("float", "Float"),
            Map.entry("boolean", "Boolean"),
            Map.entry("string", "String"),
            Map.entry("object", "Object"),
            Map.entry("byte[]", "byte[]")
    );

    public ModelGenerator jdbcUrl(String url) {
        this.jdbcUrl = url;
        return this;
    }

    public ModelGenerator credentials(String username, String password) {
        this.username = username;
        this.password = password;
        return this;
    }

    public ModelGenerator targetPackage(String pkg) {
        this.targetPackage = pkg;
        return this;
    }

    public ModelGenerator targetPath(String path) {
        this.targetPath = path;
        return this;
    }

    public ModelGenerator schemas(String... schemas) {
        this.schemas = Arrays.asList(schemas);
        return this;
    }

    /**
     * DB tipini Java tipinə xəritələ: typeMapping("numeric", "Long").
     * dbType - DB-nin tip adı (Postgres: numeric, int8, int4, varchar, text, timestamp, date, bool, float8, uuid ...)
     * javaType - tam ad (java.math.BigDecimal) və ya qısa ad (BigDecimal, Long, LocalDate ...)
     */
    public ModelGenerator typeMapping(String dbType, String javaType) {
        typeMappings.put(normalizeKey(dbType), resolveJavaType(javaType));
        return this;
    }

    public ModelGenerator typeMappings(Map<String, String> mappings) {
        mappings.forEach(this::typeMapping);
        return this;
    }

    /**
     * Konkret sütun üçün tip: columnTypeMapping("cash_flow.total_price", "BigDecimal").
     * typeMapping-dən üstündür.
     */
    public ModelGenerator columnTypeMapping(String tableDotColumn, String javaType) {
        columnTypeMappings.put(normalizeKey(tableDotColumn), resolveJavaType(javaType));
        return this;
    }

    public ModelGenerator columnTypeMappings(Map<String, String> mappings) {
        mappings.forEach(this::columnTypeMapping);
        return this;
    }

    /**
     * "numeric:Long,int8:Long" formatını Map-ə çevirir (GeneratorMain / Gradle arqumentləri üçün).
     */
    public static Map<String, String> parseMappings(String spec) {
        Map<String, String> result = new LinkedHashMap<>();
        if (spec == null || spec.isBlank()) {
            return result;
        }
        for (String entry : spec.split(",")) {
            String e = entry.trim();
            if (e.isEmpty()) {
                continue;
            }
            int idx = e.lastIndexOf(':');
            if (idx <= 0 || idx == e.length() - 1) {
                throw new IllegalArgumentException(
                        "Yanlış tip xəritəsi: '" + e + "'. Format: dbTip:JavaTip (məs. numeric:Long)");
            }
            result.put(e.substring(0, idx).trim(), e.substring(idx + 1).trim());
        }
        return result;
    }

    static String resolveJavaType(String javaType) {
        String t = javaType.trim();
        return JAVA_TYPE_ALIASES.getOrDefault(t.toLowerCase(Locale.ROOT), t);
    }

    private static String normalizeKey(String key) {
        return key.trim().replace("\"", "").toLowerCase(Locale.ROOT);
    }

    public ModelGenerator driverClass(String driver) {
        this.driverClass = driver;
        return this;
    }

    /**
     * Model-ləri generate et
     */
    public void generate() throws Exception {
        System.out.println("🔨 Model generation başlandı...");
        System.out.println("   Database: " + jdbcUrl);
        System.out.println("   Package: " + targetPackage);
        System.out.println("   Path: " + targetPath);
        if (!typeMappings.isEmpty()) {
            System.out.println("   Tip xəritəsi: " + typeMappings);
        }
        if (!columnTypeMappings.isEmpty()) {
            System.out.println("   Sütun tip xəritəsi: " + columnTypeMappings);
        }
        
        Class.forName(driverClass);
        
        try (Connection conn = DriverManager.getConnection(jdbcUrl, username, password)) {
            DatabaseMetaData dbMeta = conn.getMetaData();
            
            int generatedCount = 0;
            int skippedCount = 0;
            
            for (String schema : schemas) {
                System.out.println("\n📊 Schema: " + schema);
                
                String[] types = {"TABLE"};
                ResultSet tables = dbMeta.getTables(null, schema, "%", types);
                
                while (tables.next()) {
                    String tableName = tables.getString("TABLE_NAME");
                    
                    // System tables skip et
                    if (tableName.startsWith("pg_") || tableName.equals("information_schema")) {
                        continue;
                    }
                    
                    // ✅ Invalid class names skip et
                    String className = toCamelCase(tableName, true);
                    if (!isValidClassName(className)) {
                        System.out.println("   ⏭️  " + tableName + " - Invalid class name: " + className);
                        skippedCount++;
                        continue;
                    }
                    
                    List<ColumnInfo> columns = getColumns(dbMeta, schema, tableName);
                    if (!columns.isEmpty()) {
                        generateModelClass(tableName, columns);
                        System.out.println("   ✅ " + tableName + " -> " + className + ".java");
                        generatedCount++;
                    }
                }
                tables.close();
            }
            
            System.out.println("\n✅ " + generatedCount + " model class(es) generated!");
            if (skippedCount > 0) {
                System.out.println("⏭️  " + skippedCount + " table(s) skipped (invalid names)");
            }
        }
    }

    /**
     * Class adının valid olub olmadığını yoxla
     */
    private boolean isValidClassName(String className) {
        if (className == null || className.isEmpty()) {
            return false;
        }
        
        // Java class adı letters, digits və underscores ilə başlamalı
        if (!Character.isJavaIdentifierStart(className.charAt(0))) {
            return false;
        }
        
        // Hamısı valid olmalı
        for (char c : className.toCharArray()) {
            if (!Character.isJavaIdentifierPart(c)) {
                return false;
            }
        }
        
        return true;
    }

    /**
     * Cədvəl sütunlarını oxu
     */
    private List<ColumnInfo> getColumns(DatabaseMetaData dbMeta, String schema, String tableName) 
            throws SQLException {
        List<ColumnInfo> columns = new ArrayList<>();
        
        ResultSet columns_rs = dbMeta.getColumns(null, schema, tableName, null);
        while (columns_rs.next()) {
            String columnName = columns_rs.getString("COLUMN_NAME");
            int dataType = columns_rs.getInt("DATA_TYPE");
            String typeName = columns_rs.getString("TYPE_NAME");
            boolean nullable = columns_rs.getInt("NULLABLE") == DatabaseMetaData.columnNullable;
            
            ColumnInfo col = new ColumnInfo();
            col.setColumnName(columnName);
            col.setJavaType(resolveColumnType(tableName, columnName, dataType, typeName));
            col.setNullable(nullable);
            
            columns.add(col);
        }
        columns_rs.close();
        
        return columns;
    }

    /**
     * Model class faylı yarad - TABLE_NAME və column constants ilə
     */
    private void generateModelClass(String tableName, List<ColumnInfo> columns) throws IOException {
        String className = toCamelCase(tableName, true);
        String packagePath = targetPackage.replace(".", File.separator);
        String dirPath = targetPath + File.separator + packagePath;
        
        Files.createDirectories(Paths.get(dirPath));
        
        StringBuilder code = new StringBuilder();
        code.append("package ").append(targetPackage).append(";\n\n");
        code.append("public class ").append(className).append(" {\n\n");
        
        // ✅ TABLE_NAME constant
        code.append("    public static final String TABLE_NAME = \"")
            .append(tableName).append("\";\n\n");
        
        // ✅ Column constants - cədvəl adı ilə: "cash_flow.id".
        // Alias yazmadan birbaşa select/filter-də istifadə olunur; alias verilibsə kütüphane özü çevirir.
        for (ColumnInfo col : columns) {
            String constantName = col.getColumnName().toUpperCase();
            code.append("    public static final String ").append(constantName)
                .append(" = \"").append(tableName).append(".").append(col.getColumnName()).append("\";\n");
        }
        code.append("\n");

        // ✅ Cədvəl adı olmayan sütun adları - alias ilə istifadə üçün: "t2." + CashFlow.Col.ID
        code.append("    /** Sütun adları cədvəl adı olmadan, alias ilə istifadə üçün: \"t2.\" + ")
            .append(className).append(".Col.ID */\n");
        code.append("    public static final class Col {\n");
        code.append("        private Col() {\n        }\n\n");
        for (ColumnInfo col : columns) {
            code.append("        public static final String ").append(col.getColumnName().toUpperCase())
                .append(" = \"").append(col.getColumnName()).append("\";\n");
        }
        code.append("    }\n\n");
        
        // Fields
        for (ColumnInfo col : columns) {
            code.append("    private ").append(col.getJavaType()).append(" ");
            code.append(toCamelCase(col.getColumnName(), false)).append(";\n");
        }
        
        code.append("\n");
        
        // Getters və Setters
        for (ColumnInfo col : columns) {
            String fieldName = toCamelCase(col.getColumnName(), false);
            String methodName = toCamelCase(col.getColumnName(), true);
            
            // Getter
            code.append("    public ").append(col.getJavaType()).append(" get").append(methodName)
                .append("() {\n");
            code.append("        return ").append(fieldName).append(";\n");
            code.append("    }\n\n");
            
            // Setter
            code.append("    public void set").append(methodName).append("(")
                .append(col.getJavaType()).append(" ").append(fieldName).append(") {\n");
            code.append("        this.").append(fieldName).append(" = ").append(fieldName).append(";\n");
            code.append("    }\n\n");
        }
        
        code.append("}\n");
        
        String filePath = dirPath + File.separator + className + ".java";
        Files.write(Paths.get(filePath), code.toString().getBytes());
    }

    /**
     * Sütunun Java tipi: əvvəl sütun xəritəsi, sonra DB tip xəritəsi, sonra standart çevirmə.
     */
    String resolveColumnType(String tableName, String columnName, int sqlType, String typeName) {
        String byColumn = columnTypeMappings.get(normalizeKey(tableName + "." + columnName));
        if (byColumn != null) {
            return byColumn;
        }
        if (typeName != null) {
            String byType = typeMappings.get(normalizeKey(typeName));
            if (byType != null) {
                return byType;
            }
        }
        return sqlTypeToJavaType(sqlType, typeName);
    }

    /**
     * SQL tipini Java tipinə çevir (standart)
     */
    private String sqlTypeToJavaType(int sqlType, String typeName) {
        switch (sqlType) {
            case Types.BIGINT:
                return "Long";
            case Types.NUMERIC:
            case Types.DECIMAL:
                return "java.math.BigDecimal";
            case Types.INTEGER:
            case Types.SMALLINT:
                return "Integer";
            case Types.FLOAT:
            case Types.REAL:
                return "Float";
            case Types.DOUBLE:
                return "Double";
            case Types.BOOLEAN:
            case Types.BIT:
                return "Boolean";
            case Types.DATE:
                return "java.time.LocalDate";
            case Types.TIME:
                return "java.time.LocalTime";
            case Types.TIMESTAMP:
                return "java.time.LocalDateTime";
            case Types.VARCHAR:
            case Types.CHAR:
            case Types.LONGVARCHAR:
                return "String";
            case Types.BLOB:
            case Types.BINARY:
            case Types.VARBINARY:
                return "byte[]";
            default:
                return "Object";
        }
    }

    /**
     * snake_case -> camelCase çevrilməsi
     */
    private String toCamelCase(String input, boolean capitalizeFirst) {
        String[] parts = input.split("_");
        StringBuilder result = new StringBuilder();
        
        for (int i = 0; i < parts.length; i++) {
            if (i == 0 && !capitalizeFirst) {
                result.append(parts[i].toLowerCase());
            } else {
                result.append(parts[i].substring(0, 1).toUpperCase())
                      .append(parts[i].substring(1).toLowerCase());
            }
        }
        
        return result.toString();
    }

    /**
     * Metadata tutacağı
     */
    public static class ColumnInfo {
        private String columnName;
        private String javaType;
        private boolean nullable;

        public String getColumnName() { return columnName; }
        public void setColumnName(String columnName) { this.columnName = columnName; }
        
        public String getJavaType() { return javaType; }
        public void setJavaType(String javaType) { this.javaType = javaType; }
        
        public boolean isNullable() { return nullable; }
        public void setNullable(boolean nullable) { this.nullable = nullable; }
    }
}
