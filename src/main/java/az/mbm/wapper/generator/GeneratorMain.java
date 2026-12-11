package az.mbm.wapper.generator;

/**
 * Command-line model generator entry point
 */
public class GeneratorMain {
    
    public static void main(String[] args) throws Exception {
        // Məcburi parametrlər (layihəyə aid default yoxdur)
        String jdbcUrl = requireArg(args, "url");
        String username = requireArg(args, "username");
        String password = getArg(args, "password", "");
        String targetPackage = requireArg(args, "package");
        // İstəyə görə
        String targetPath = getArg(args, "path", "src/main/java");
        String schemasStr = getArg(args, "schemas", "public");
        String[] schemas = schemasStr.split(",");
        // DB tipi -> Java tipi, məs: typeMapping=numeric:Long,int8:Long
        String typeMapping = getArg(args, "typeMapping", "");
        // Sütun -> Java tipi, məs: columnTypeMapping=cash_flow.total_price:BigDecimal
        String columnTypeMapping = getArg(args, "columnTypeMapping", "");
        
        try {
            new ModelGenerator()
                .jdbcUrl(jdbcUrl)
                .credentials(username, password)
                .targetPackage(targetPackage)
                .targetPath(targetPath)
                .schemas(schemas)
                .typeMappings(ModelGenerator.parseMappings(typeMapping))
                .columnTypeMappings(ModelGenerator.parseMappings(columnTypeMapping))
                .generate();
                
            System.exit(0);
        } catch (Exception e) {
            System.err.println("❌ Error: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
    
    private static String requireArg(String[] args, String key) {
        String value = getArg(args, key, null);
        if (value == null || value.isBlank()) {
            System.err.println("❌ '" + key + "' parametri verilməyib. İstifadə:");
            System.err.println("   url=jdbc:postgresql://host:5432/db username=user password=pass package=com.example.model"
                    + " [path=src/main/java] [schemas=public] [typeMapping=numeric:Long] [columnTypeMapping=t.c:BigDecimal]");
            System.exit(2);
        }
        return value;
    }

    private static String getArg(String[] args, String key, String defaultValue) {
        for (String arg : args) {
            if (arg.startsWith(key + "=")) {
                return arg.substring(key.length() + 1);
            }
        }
        return defaultValue;
    }
}
