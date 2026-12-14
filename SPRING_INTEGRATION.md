# Spring Boot İnteqrasiyası

## Qısa qurulma

`build.gradle`:

```groovy
repositories { mavenLocal(); mavenCentral() }

dependencies {
    implementation 'az.mbm:mybatis-fluent-builder:1.1.0'   // log implementasiyası gətirmir, Logback istifadə olunur
    implementation 'org.mybatis.spring.boot:mybatis-spring-boot-starter:3.0.3'
    runtimeOnly 'org.postgresql:postgresql:42.6.0'
}
```

`application.yaml`:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/mydb
    username: user
    password: pass

mybatis-fluent:
  show-sql: false
```

Servis:

```java
@Service
public class CashFlowReportService {
    public Map<String, Object> list(CashFlowRequestDto dto) {
        SelectTable r = MyBatisQuery.from(CashFlow.TABLE_NAME)
            .select(CashFlow.ID, CashFlow.TOTAL_PRICE)
            .filter(CashFlow.STATUS, Op.EQUAL, "A")
            .page(dto.getPageNumber(), dto.getPageSize())
            .withCount()
            .execute();                 // SqlSession inject etmək lazım deyil
        return Map.of("flowList", r.getList(), "rowCount", r.getTotalCount());
    }
}
```

Bu qədər. `@MapperScan`, `SqlSession` inject etmək və ya əlavə `@Configuration` lazım deyil.

## Auto-configuration nə edir

`MyBatisFluentAutoConfiguration` (`META-INF/spring/...AutoConfiguration.imports` ilə qeydiyyatdadır) tətbiq başlayanda:

1. Konteynerdən **tək** `SqlSessionTemplate`-i götürür. Yoxdursa, tək `SqlSessionFactory`-dən yaradır.
2. `GenericMyBatisMapper`-i MyBatis konfiqurasiyasına əlavə edir, əgər artıq yoxdursa. Ona görə `@MapperScan("az.mbm.wapper.mapper")` lazım deyil, olsa da zərəri yoxdur.
3. Həmin template-i default session edir. `MyBatisQuery.execute()` onu istifadə edir.
4. `mybatis-fluent.show-sql` parametrini oxuyur.

Başlanğıcda logda bu sətir görünür:

```
MyBatis Fluent: default SqlSession quruldu (show-sql=false)
```

Şərtlər:

- `org.mybatis:mybatis-spring` classpath-da olmalıdır. `mybatis-spring-boot-starter` bunu gətirir.
- `mybatis-spring-boot-starter`-in öz auto-configuration-undan **sonra** işləyir, ona görə onun yaratdığı template-i görür.
- Öz `SqlSessionFactory` bean-iniz varsa (`SqlSessionFactoryBean` ilə), o da tapılır.

### Transaction-lar

Default session Spring-in `SqlSessionTemplate`-idir: thread-safe-dir və `@Transactional`-a qoşulur.
Eyni transaction daxilindəki sorğular eyni bağlantını istifadə edir.

### INSERT / UPDATE və transaction

`MyBatisInsert` və `MyBatisUpdate` eyni default session-u istifadə edir:

- `@Transactional` metodda Spring transaction-ına qoşulur, xətada rollback olunur.
- Transaction olmadan hər statement dərhal commit olunur. Böyük siyahının insert-i bir neçə statement-ə
  bölündüyü üçün yarıda xəta olsa, əvvəlki hissələr qalır. Atomik olmalıdırsa `@Transactional` yazın.

### Pessimistic kilid və transaction

`forUpdate()` / `forShare()` olan sorğu `@Transactional` metodda olmalıdır. Kitabxana bunu yoxlayır:
transaction yoxdursa və ya `readOnly = true`-dursa, sorğu DB-yə getmədən `IllegalStateException` atılır.
Kilid transaction commit / rollback olanda azad olunur.

### Bir neçə DataSource / SqlSessionFactory

Bir neçə `SqlSessionFactory` varsa, auto-configuration hansını seçəcəyini bilmir. Default session qurulmur və logda xəbərdarlıq görünür.
Bu halda session-u açıq ötürün:

```java
@Autowired @Qualifier("reportSqlSessionTemplate")
SqlSessionTemplate reportSession;

MyBatisQuery.from(...)...execute(reportSession);
```

## Konfiqurasiya parametrləri

| Parametr | Default | Təsvir |
|---|---|---|
| `mybatis-fluent.show-sql` | `false` | `true`: SQL (parametrlər yerinə qoyulmuş), icra müddəti və sətir sayı INFO ilə yazılır |

IntelliJ bu parametri `application.yaml`-da avtomatik tamamlayır (`META-INF/spring-configuration-metadata.json`).

SQL-i yalnız debug-da görmək üçün:

```yaml
logging:
  level:
    az.mbm.wapper.sql: DEBUG
```

Faydalı MyBatis parametrləri:

```yaml
mybatis:
  configuration:
    call-setters-on-nulls: true   # NULL dəyərli sütunlar da nəticə Map-inə düşsün
```

> **Diqqət:** öz `SqlSessionFactory` bean-iniz varsa (`SqlSessionFactoryBean`), `mybatis.configuration.*`
> parametrləri ona avtomatik tətbiq olunmur. Ya bean-i silin və starter-in özününkünü istifadə edin,
> ya da `factoryBean.setConfiguration(...)` ilə əl ilə verin.

## Xətaların idarəsi

| Xəta | Səbəb | HTTP |
|---|---|---|
| `InvalidQueryException` | Naməlum sıralama sahəsi, yanlış istiqamət, UPDATE-də boş WHERE dəyəri, INSERT/UPDATE-də yanlış sütun adı | 400 |
| `OptimisticLockException` | `optimisticLock(...)` ilə UPDATE heç bir sətri dəyişmədi | 409 |
| `PessimisticLockingFailureException` (Spring; `CannotAcquireLockException` də daxil) | `noWait()`, `lock_timeout`, deadlock | 409 |

```java
@RestControllerAdvice
public class QueryExceptionHandler {

    @ExceptionHandler(InvalidQueryException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidQuery(InvalidQueryException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(OptimisticLockException.class)
    public ResponseEntity<Map<String, Object>> handleOptimisticLock(OptimisticLockException e) {
        return error(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<Map<String, Object>> handlePessimisticLock(PessimisticLockingFailureException e) {
        return error(HttpStatus.CONFLICT, "Qeyd hazırda başqa əməliyyat tərəfindən istifadə olunur, bir az sonra təkrar cəhd edin");
    }

    private static ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .body(Map.of("status", status.value(), "error", status.getReasonPhrase(), "message", message));
    }
}
```

Cavab nümunəsi:

```json
{"status": 400, "error": "Bad Request",
 "message": "Naməlum sıralama sahəsi: 'foo'. Mümkün sahələr: [id, operationDate, productName, ...]"}
```

## Spring-siz istifadə

```java
SqlSessionFactory factory = MyBatisConfiguration.buildSqlSessionFactory(dataSource); // mapper qeydiyyatdadır

try (SqlSession session = factory.openSession()) {
    SelectTable r = MyBatisQuery.from("users").select("users.id").execute(session);
}
```

`SqlSession` thread-safe deyil. Ona görə Spring-siz mühitdə `MyBatisQuerySession.setDefault(...)` ilə tək bir
session-u bütün tətbiqə default etməyin; hər iş vahidi üçün `execute(session)` istifadə edin.

`show-sql` Spring-siz: `SqlLogging.setShowSql(true)`.

## Problemlər

| Simptom | Səbəb / həll |
|---|---|
| `IllegalStateException: Default SqlSession tapılmadı` | `mybatis-spring-boot-starter` yoxdur, ya da bir neçə `SqlSessionFactory` var; `execute(session)` istifadə edin |
| Tətbiq başlamır, `LoggerFactory is not a Logback LoggerContext` | Classpath-da köhnə kitabxana jar-ı var (əvvəlki versiya `slf4j-simple` gətirirdi); `publishToMavenLocal` və Gradle refresh |
| `Mapped Statements collection does not contain ... GenericMyBatisMapper` | Auto-configuration işləməyib (köhnə jar?); `./gradlew publishToMavenLocal` və Gradle refresh |
| Dəyişiklik görünmür | `mavenLocal` jar-ı keşlənib: `./gradlew build --refresh-dependencies`, IntelliJ-də Gradle reload |
