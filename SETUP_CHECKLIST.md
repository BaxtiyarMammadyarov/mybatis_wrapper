# MyBatis Fluent Query Builder - Setup Kontrol Listi

Yeni Spring Boot proyektində bu kitabxanasını qurarkən istifadə edin.

---

## ✅ Phase 1: Dependencies

- [ ] `build.gradle`-ə əlavə et:
  ```gradle
  implementation 'az.mbm:mybatis-fluent-builder:1.0.0'
  implementation 'org.mybatis.spring.boot:mybatis-spring-boot-starter:3.0.3'
  runtimeOnly 'org.postgresql:postgresql:42.6.0'
  implementation 'org.springframework.boot:spring-boot-starter-web'
  ```

- [ ] `gradle build` - Hamısı download olundu?

---

## ✅ Phase 2: Configuration Files

### application.yml
- [ ] Database URL yazıldı?
- [ ] Username yazıldı?
- [ ] Password yazıldı?
- [ ] `map-underscore-to-camel-case: true` yazıldı?
- [ ] `jdbc-type-for-null: NULL` yazıldı?

**Nümünə:**
```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/my_database
    username: my_user
    password: my_pass

mybatis:
  configuration:
    map-underscore-to-camel-case: true
    jdbc-type-for-null: NULL
```

---

## ✅ Phase 3: Java Configuration

### MyBatisConfig.java
- [ ] `config` paketi yaradıldı?
- [ ] `MyBatisConfig.java` yaradıldı?
- [ ] `@Configuration` annotation yazıldı?
- [ ] `SqlSessionFactory` bean-i var?
- [ ] Compiler xətası yoxdur?

**Nümünə:**
```java
@Configuration
public class MyBatisConfig {
    
    @Autowired
    private DataSource dataSource;
    
    @Bean
    public SqlSessionFactory sqlSessionFactory() throws Exception {
        SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        return factory.getObject();
    }
}
```

### Main Application Class
- [ ] `@SpringBootApplication` annotation var?
- [ ] `@MapperScan("your.package.mapper")` annotation var?
- [ ] Main method var?

**Nümünə:**
```java
@SpringBootApplication
@MapperScan("your.package.mapper")
public class YourApplication {
    public static void main(String[] args) {
        SpringApplication.run(YourApplication.class, args);
    }
}
```

---

## ✅ Phase 4: Database Connection Test

- [ ] PostgreSQL qalması başladı? (`psql` test et)
- [ ] Database adı düzgündür?
- [ ] Username düzgündür?
- [ ] Password düzgündür?
- [ ] Portu düzgündür (default 5432)?

**Test əmri:**
```bash
psql -h localhost -U your_user -d your_database -c "SELECT 1;"
```

- [ ] "SELECT 1" cavabı var?

---

## ✅ Phase 5: Service Layer

### UserService.java (Example)
- [ ] `service` paketi yaradıldı?
- [ ] `UserService.java` yaradıldı?
- [ ] `@Service` annotation var?
- [ ] `@Autowired SqlSession sqlSession` var?
- [ ] Minimum bir method var?

**Nümünə:**
```java
@Service
public class UserService {
    
    @Autowired
    private SqlSession sqlSession;
    
    public List<Map<String, Object>> getAllUsers() {
        SelectTable result = MyBatisQuery
            .from("users", "u")
            .select("u.id", "u.name")
            .execute(sqlSession);
        return result.getRows();
    }
}
```

---

## ✅ Phase 6: Controller Layer

### UserController.java (Example)
- [ ] `controller` paketi yaradıldı?
- [ ] `UserController.java` yaradıldı?
- [ ] `@RestController` annotation var?
- [ ] `@RequestMapping("/api/...")` var?
- [ ] `@Autowired UserService` var?
- [ ] Minimum bir endpoint var?

**Nümünə:**
```java
@RestController
@RequestMapping("/api/users")
public class UserController {
    
    @Autowired
    private UserService userService;
    
    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> getAll() {
        return ResponseEntity.ok(userService.getAllUsers());
    }
}
```

---

## ✅ Phase 7: Build & Run

- [ ] `gradle clean build` - Uğurlu?
- [ ] Compiler xətaları yoxdur?
- [ ] `gradle bootRun` - Başladı?
- [ ] Server port 8080-də dinləmir?
- [ ] Logs-da xəta yoxdur?

**Logs kontrol et:**
```
Started YourApplication in X.XXX seconds
```

---

## ✅ Phase 8: API Test

### Test Et
```bash
# Bütün istifadəçilər
curl http://localhost:8080/api/users

# Tək istifadəçi (əgər endpointiniz varsa)
curl http://localhost:8080/api/users/1

# Status kodu 200 alınız?
```

- [ ] Response JSON format-da?
- [ ] Data döndürülüyor?
- [ ] Xəta yoxdur?

---

## ✅ Phase 9: Feature Test

### MyBatisQuery Features
- [ ] Simple SELECT işləyir?
- [ ] WHERE filter işləyir?
- [ ] JOIN işləyir?
- [ ] ORDER BY işləyir?
- [ ] PAGINATION işləyir?

**Test:**
```java
// Simple
MyBatisQuery.from("table", "t")
    .select("t.id")
    .execute(sqlSession);

// Filter
MyBatisQuery.from("table", "t")
    .select("t.id")
    .filter("t.id", Op.EQUAL, 5)
    .execute(sqlSession);

// Join
MyBatisQuery.from("table", "t")
    .select("t.id")
    .leftJoin("other", "o", "t.id", "o.table_id")
    .execute(sqlSession);
```

---

## ✅ Phase 10: Documentation

- [ ] `SPRING_INTEGRATION.md` oxundu?
- [ ] `QUICK_REFERENCE.md` saklandı?
- [ ] Proyektə notes yazıldı?

---

## ❌ Ümumi Problemlər

### "SqlSession not found"
- [ ] MyBatisConfig yaradıldı?
- [ ] SqlSessionFactory bean-i var?
- [ ] Service-də @Autowired var?

### "Cannot connect to database"
- [ ] PostgreSQL başladı?
- [ ] URL düzgündür?
- [ ] Credentials düzgündür?
- [ ] Driver dependency var?

### "Mapper not found"
- [ ] @MapperScan annotation var?
- [ ] Paket adı düzgündür?

### "Column not found"
- [ ] Tabel adı düzgündür?
- [ ] Sütun adı düzgündür?
- [ ] map-underscore-to-camel-case: true?

---

## 📋 Yoxlama Siyahısı - Final

- [ ] Bütün dependencies yükləndi
- [ ] application.yml konfiqürə edildi
- [ ] MyBatisConfig yaradıldı
- [ ] Main class @MapperScan-a var
- [ ] Database bağlantısı işləyir
- [ ] Service yaradıldı
- [ ] Controller yaradıldı
- [ ] API test edildi
- [ ] Xətalar yoxdur

---

## 🚀 Hazırız!

Bütün itemlər ticked-sə, hazırsınız:

```bash
gradle bootRun
# Server başladı
# API çalışır
# Qeyd: Burada başlayın!
```

**Uğurlar!** 🎉

---

**Sual varsa** → `SPRING_INTEGRATION.md` oxu  
**Tez axtar** → `QUICK_REFERENCE.md` açın  
**API details** → Wrapper library docs
