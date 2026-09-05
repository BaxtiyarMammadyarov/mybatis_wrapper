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
        
        Class.forName(driverClass);
        
        try (Connection conn = DriverManager.getConnection(jdbcUrl, username, password)) {
            DatabaseMetaData dbMeta = conn.getMetaData();
            
            int generatedCount = 0;
            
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
                    
                    List<ColumnInfo> columns = getColumns(dbMeta, schema, tableName);
                    if (!columns.isEmpty()) {
                        generateModelClass(tableName, columns);
                        System.out.println("   ✅ " + tableName + " -> " + toCamelCase(tableName, true) + ".java");
                        generatedCount++;
                    }
                }
                tables.close();
            }
            
            System.out.println("\n✅ " + generatedCount + " model class(es) generated!");
        }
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
            col.setJavaType(sqlTypeToJavaType(dataType, typeName));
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
        
        // ✅ Column name constants (camelCase)
        for (ColumnInfo col : columns) {
            String camelFieldName = toCamelCase(col.getColumnName(), false);
            String constantName = col.getColumnName().toUpperCase();
            code.append("    public static final String ").append(constantName)
                .append(" = \"").append(camelFieldName).append("\";\n");
        }
        code.append("\n");
        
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
     * SQL tipini Java tipinə çevir
     */
    private String sqlTypeToJavaType(int sqlType, String typeName) {
        switch (sqlType) {
            case Types.BIGINT:
            case Types.NUMERIC:
                return "Long";
            case Types.INTEGER:
            case Types.SMALLINT:
                return "Integer";
            case Types.FLOAT:
            case Types.REAL:
                return "Float";
            case Types.DOUBLE:
            case Types.DECIMAL:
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
