# MyBatis Fluent Query Builder

MyBatis üzərində zəncirvari (fluent) API ilə dinamik SQL sorğuları qurmaq üçün kitabxana.
Verilənlər bazasından model sinifləri generasiya edir. Sorğunu Java-da yazırsınız, kitabxana
təhlükəsiz (parametrləşdirilmiş) SQL qurur, icra edir və nəticəni `camelCase` açarlı `Map` siyahısı kimi qaytarır.

```java
SelectTable result = MyBatisQuery.from(CashFlow.TABLE_NAME)
    .select(CashFlow.ID, CashFlow.OPERATION_DATE, CashItem.FK_OPERATION_TYPE)
    .leftJoin(CashItem.TABLE_NAME, CashFlow.FK_CASH_ITEM_ID, CashItem.ID).done()
    .filter(CashFlow.STATUS, Op.EQUAL, "A")
    .filter(CashFlow.ACTION_TYPE, Op.IN, dto.getActionType())      // null / boş list -> atlanır
    .agg(Agg.SUM, CashFlow.TOTAL_PRICE, "totalPrice")
    .groupBy(CashFlow.ID, CashFlow.OPERATION_DATE, CashItem.FK_OPERATION_TYPE)
    .orderBy(dto.getOrderByDirection())                            // [{"totalPrice":"desc"}]
    .defaultOrderBy(CashFlow.OPERATION_DATE, "DESC")
    .page(dto.getPageNumber(), dto.getPageSize())                  // 0-dan başlayır
    .withCount()
    .execute();                                                    // SqlSession inject etmək lazım deyil

result.getList();        // [{id: "...", operationDate: 20260911154600, fkOperationType: "mexaric", totalPrice: 84.04}, ...]
result.getTotalCount();  // 337
```

Nəticəni birbaşa DTO kimi almaq: funksiya ilə (əsas yol) və ya sinfə görə avtomatik:

```java
List<CashFlowDto> list = MyBatisQuery.from(CashFlow.TABLE_NAME)
    .select(CashFlow.ID, CashFlow.TOTAL_PRICE)
    .filter(CashFlow.STATUS, Op.EQUAL, "A")
    .executeAs(row -> new CashFlowDto(row.getString("id"), row.getBigDecimal("totalPrice")));

List<CashFlowDto> same = query.executeAs(CashFlowDto.class);                     // total_price -> totalPrice
Optional<CashFlowDto> one = query.filter(CashFlow.ID, Op.EQUAL, id).executeOne(CashFlowDto.class);
SelectResult<CashFlowDto> page = query.page(0, 20).withCount().execute().mapTo(CashFlowDto.class);
```

Böyük nəticəni yaddaşa yükləmədən, cursor ilə sətir-sətir (hər sətir oxunanda DTO-ya çevrilir):

```java
@Transactional(readOnly = true)
public void export(Writer out) {
    MyBatisQuery.from(CashFlow.TABLE_NAME)
        .filter(CashFlow.STATUS, Op.EQUAL, "A")
        .forEach(CashFlowDto.class, dto -> write(out, dto));      // cursor avtomatik bağlanır
}
```

```java
MyBatisInsert.into(CashFlow.TABLE_NAME).rows(flows).batchSize(500).execute();

MyBatisUpdate.table(CashFlow.TABLE_NAME)
    .set(CashFlow.Col.STATUS, "D")
    .where(CashFlow.ID, Op.EQUAL, dto.getId())   // null olarsa InvalidQueryException, UPDATE icra olunmur
    .execute();

// DİQQƏT: fiziki (hard) silmədir, geri qaytarıla bilməz. "Soft delete" lazımdırsa status sütununu
// yuxarıdakı kimi MyBatisUpdate ilə dəyişin.
MyBatisDelete.from(CashFlow.TABLE_NAME)
    .where(CashFlow.ID, Op.EQUAL, dto.getId())   // null olarsa InvalidQueryException, DELETE icra olunmur
    .execute();                                  // hər icra WARN səviyyəsində loglanır (show-sql ayarından asılı olmayaraq)
```

## Xüsusiyyətlər

- **Fluent API:** select, join, filter, group by, having, order by, səhifələmə.
- **DTO-ya çevirmə:** `executeAs(row -> new Dto(...))` (funksiya, tipli `Row` getter-ləri ilə) və ya
  `executeAs(Dto.class)` (record / Lombok sinfi, ada görə avtomatik, tip çevrilməsi ilə); `executeOne`; say ilə: `execute().mapTo(...)` → `SelectResult`.
- **Cursor:** böyük nəticə üçün `forEach(...)` / `cursor(...)` — MyBatis `Cursor` üzərində, sətirlər hissə-hissə oxunur və
  lazy çevrilir, resurslar avtomatik (və ya try-with-resources ilə) bağlanır.
- **INSERT / UPDATE:** model obyektindən bütün sütunlarla insert, çox sətirli batch insert; WHERE-i məcburi və sərt olan update
  (şərtin dəyəri boş gələrsə xəta, bütün cədvəl heç vaxt yenilənmir).
- **DELETE (fiziki silmə, diqqətli istifadə edin!):** eyni məcburi/sərt WHERE qaydaları update kimidir, əlavə olaraq
  `optimisticLock(...)` dəstəklənir. Geri qaytarıla bilmədiyi üçün hər icra `WARN` səviyyəsində loglanır.
- **Kilidləmə:** pessimistic (`forUpdate()`, `noWait()`, `skipLocked()`, transaction yoxlaması ilə) və optimistic
  (`optimisticLock(version, expected)` → `OptimisticLockException`).
- **Təhlükəsiz SQL:** bütün dəyərlər parametr kimi ötürülür. Frontend-dən gələn sıralama sahələri yalnız SELECT siyahısından qəbul olunur.
- **Boş filtrlər avtomatik atlanır:** `null`, `""` və boş kolleksiya. `if` yazmağa ehtiyac yoxdur.
- **Model generator:** DB-dən model sinifləri və sütun sabitləri (`CashFlow.ID`, `CashFlow.Col.ID`) yaradır. DB tipi → Java tipi xəritəsi konfiqurasiya olunur.
- **Alias-sız və ya alias ilə:** `CashFlow.ID` (`"cash_flow.id"`) birbaşa işləyir. Alias verilsə, kitabxana onu özü çevirir.
- **Spring Boot auto-configuration:** `SqlSession` inject etmək və `@MapperScan` yazmaq lazım deyil.
- **Nəticə açarları camelCase-dir:** `fk_currency_id` → `fkCurrencyId`.
- **SQL loglama:** parametrlər yerinə qoyulmuş SQL, icra müddəti və sətir sayı yazılır (`mybatis-fluent.show-sql`).

## Tələblər

| | Versiya |
|---|---|
| Java | 17+ |
| MyBatis | 3.5.x |
| Spring Boot (istəyə görə) | 3.x, `mybatis-spring-boot-starter` 3.x ilə |
| Verilənlər bazası | PostgreSQL ilə test olunub |

## Qurulma

### 1. Kitabxananı local Maven-ə yayımlayın

```bash
cd mybatis_wapper
./gradlew publishToMavenLocal
```

### 2. Layihənizə əlavə edin (Gradle)

```groovy
repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    implementation 'az.mbm:mybatis-fluent-builder:1.1.0'
    implementation 'org.mybatis.spring.boot:mybatis-spring-boot-starter:3.0.3'
    runtimeOnly 'org.postgresql:postgresql:42.6.0'
}
```

### 3. Hazırdır

Spring Boot-da əlavə konfiqurasiya lazım deyil: auto-configuration `SqlSessionTemplate`-i tapır,
mapper-i qeydiyyatdan keçirir və `execute()`-u parametrsiz işlək edir. Təfərrüatlar: [SPRING_INTEGRATION.md](SPRING_INTEGRATION.md).

## Sənədlər

| Sənəd | Məzmun |
|---|---|
| [USAGE_GUIDE.md](USAGE_GUIDE.md) | **İstifadə kılavuzu:** bütün API, nümunələr, xətalar |
| [QUICK_REFERENCE.md](QUICK_REFERENCE.md) | Bir səhifəlik qısa arayış |
| [SPRING_INTEGRATION.md](SPRING_INTEGRATION.md) | Auto-configuration, `show-sql`, xəta idarəsi, Spring-siz istifadə |
| [MODEL_GENERATOR.md](MODEL_GENERATOR.md) | Model generasiyası, sütun sabitləri, tip xəritəsi |
| [CHANGELOG.md](CHANGELOG.md) | Dəyişikliklər, o cümlədən geriyə uyğun olmayanlar |

Köhnə sənədlər [docs/archive/](docs/archive/) qovluğundadır. Onlar artıq aktual deyil.

## Kitabxananı inkişaf etdirmək

```bash
./gradlew test                  # testlər (H2 ilə, DB lazım deyil)
./gradlew publishToMavenLocal   # ~/.m2-yə yayımla
```

Paket strukturu:

```
az.mbm.wapper
├── core       MyBatisQuery (giriş nöqtəsi), SelectTable, Row, DtoMapper, SelectResult, QueryCursor,
│              MyBatisInsert/Update/Delete, MyBatisQuerySession, SqlLogging, InvalidQueryException
├── query      QueryContext (sorğunun modeli), OrderByResolver
├── provider   DynamicSqlProvider (QueryContext -> SQL)
├── mapper     GenericMyBatisMapper (@SelectProvider)
├── model      Op, Agg, MathOp
├── generator  ModelGenerator, GeneratorMain
├── spring     MyBatisFluentAutoConfiguration
└── config     MyBatisConfiguration (Spring-siz SqlSessionFactory)
```

## Lisenziya

Apache License 2.0
