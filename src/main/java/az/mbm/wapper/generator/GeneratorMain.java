package az.mbm.wapper.generator;

/**
 * Command-line model generator entry point
 */
public class GeneratorMain {
    
    public static void main(String[] args) throws Exception {
        // Parametrləri oxu
        String jdbcUrl = getArg(args, "url", "jdbc:postgresql://localhost:5432/cheweekerp");
        String username = getArg(args, "username", "chwktwouser");
        String password = getArg(args, "password", "postgres");
        String targetPackage = getArg(args, "package", "az.cheweek.cheweek_my_batis.model");
        String targetPath = getArg(args, "path", "src/main/java");
        String schemasStr = getArg(args, "schemas", "public,backlog");
        String[] schemas = schemasStr.split(",");
        
        try {
            new ModelGenerator()
                .jdbcUrl(jdbcUrl)
                .credentials(username, password)
                .targetPackage(targetPackage)
                .targetPath(targetPath)
                .schemas(schemas)
                .generate();
                
            System.exit(0);
        } catch (Exception e) {
            System.err.println("❌ Error: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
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
