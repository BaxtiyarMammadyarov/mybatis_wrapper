# Dəyişikliklər

## 1.1.0

Geriyə uyğundur: mövcud kodda dəyişiklik lazım deyil.

### DTO-ya çevirmə (yeni)

- **`executeAs(row -> new Dto(...))`:** nəticəni funksiya ilə `List<T>`-yə çevirir. Funksiya hər sətri **`Row`** kimi alır.
- **`executeAs(Dto.class)`:** sinfə görə avtomatik: `record`, parametrsiz konstruktoru olan sinif (Lombok `@Data`), skalyar tip
  (`executeAs(String.class)` bir sütunlu sorğu üçün) və ya `Map`. Sütun → sahə adı alt xətt / hərf böyüklüyü nəzərə alınmadan
  (`fk_item_id` → `fkItemId`); dəyərlər sahənin tipinə çevrilir (`numeric` → `Long`, `Timestamp` → `LocalDate`, mətn → enum ...).
  Dəqiqlik itirən çevrilmə (`1.5` → `Integer`) xəta verir.
- **`executeOne(fn)` / `executeOne(Dto.class)`:** `Optional<T>`; birdən çox sətir → `TooManyResultsException`.
- **`SelectTable.mapTo(Dto.class)` / `mapTo(fn)`:** DTO siyahısı + say, **`SelectResult<T>`**
  `withCount()` yoxdursa `totalCount` = siyahının ölçüsü.
- **`Row`:** nəticə sətri (`LinkedHashMap<String, Object>`), tipli getter-lərlə: `getString`, `getLong`, `getBigDecimal`,
  `getLocalDate`, `get(key, Type.class)`, `as(Dto.class)`. `SelectTable.getList()` elementləri artıq `Row`-dur
  (`Map` kimi işləyir, köhnə kod dəyişmir).
- **`DtoMapper.map(map, Dto.class)`:** eyni avtomatik çevirmə istənilən `Map` üçün.
- Yeni xəta: **`DtoMappingException`** (`IllegalStateException`-dan).

### Cursor (yeni)

- **`cursor()` / `cursor(Dto.class)` / `cursor(row -> ...)`:** MyBatis `Cursor` üzərində **`QueryCursor<T>`** (`Iterable`,
  `Closeable`, `stream()`). Sətirlər DB-dən hissə-hissə (fetchSize 1000) oxunur, hər sətir iterasiya zamanı çevrilir.
  try-with-resources ilə bağlanır; `stream()` bağlananda cursor da bağlanır.
- **`forEach(Dto.class, dto -> ...)`**, `forEach(fn, action)`, `forEach(row -> ...)`: cursor-u açır, emal edir və
  (xəta olsa da) bağlayır; emal olunan sətir sayını qaytarır.
- Spring-də cursor aktiv transaction tələb edir (`readOnly = true` olar); yoxdursa DB-yə getmədən `IllegalStateException`.
- `GenericMyBatisMapper`-ə `selectDynamicCursor` və `selectDynamicLimited` əlavə olundu.

## 1.0.1

### DELETE (yeni)

- **`MyBatisDelete.from(table)`:** fiziki (hard) DELETE qurucusu. `MyBatisUpdate`-dəki eyni sərt qayda:
  WHERE məcburidir, dəyəri `null` / boş / boş kolleksiya olan şərt `InvalidQueryException` verir və DELETE icra olunmur.
- `optimisticLock(column, expected)` dəstəklənir — uyğun sətir yoxdursa (başqası artıq dəyişib/silibsə) `OptimisticLockException`.
- ⚠️ **Fiziki silmədir, geri qaytarıla bilməz.** Soft-delete lazımdırsa `status` / `is_active` sütununu `MyBatisUpdate` ilə dəyişin.
- Hər uğurlu DELETE, `show-sql` ayarından və log səviyyəsindən asılı olmayaraq, həmişə **`WARN`** səviyyəsində loglanır.
- `GenericMyBatisMapper`-ə `deleteDynamic` əlavə olundu.

### Yayım

- Maven Central-a (Sonatype Central Portal) yayım Vanniktech `maven-publish` plugin-i ilə konfiqurasiya olundu
  (imzalama, POM metadatası, `automaticRelease`).
- Dublikat/işlənməyən `build.gradle` (Groovy) silindi; bütün build konfiqurasiyası vahid `build.gradle.kts`-dədir.

## 1.0.0

Versiya nömrəsi dəyişməyib, amma aşağıdakı dəyişikliklər mövcud kodu təsir edir.
**⚠️** ilə işarələnənlər geriyə uyğun deyil.

### Kilidləmə (yeni)

- **Pessimistic:** `forUpdate()`, `forNoKeyUpdate()`, `forShare()`, `lock(LockMode)`, `noWait()`, `skipLocked()`, `lockOf(...)`.
  JOIN olan sorğuda default olaraq yalnız əsas cədvəl kilidlənir. Transaction yoxdursa / read-only-dirsə,
  GROUP BY / agg / HAVING / DISTINCT ilə birlikdə `IllegalStateException`. COUNT sorğusu kilid qoymur.
- **Optimistic:** `MyBatisUpdate.optimisticLock(column, expected)` (`version = version + 1`) və
  `optimisticLock(column, expected, newValue)`. 0 sətir → `OptimisticLockException`.
- `spring-tx` `compileOnly` asılılıq kimi əlavə olundu (yalnız Spring istifadə olunanda yüklənir).

### INSERT / UPDATE (yeni)

- **`MyBatisInsert`:** `row(model / Map)`, `rows(list)`, `value(column, value)`, `exclude`, `skipNulls` (null → `DEFAULT`),
  `batchSize` (default 500, parametr limiti 32 000-ə görə avtomatik azalır). Çox sətir `INSERT ... VALUES (...), (...)` ilə.
- **`MyBatisUpdate`:** `set`, `setIfNotNull`, `setAll(model).exclude(...)`, `where`, `whereIsNull`, `whereIsNotNull`.
  WHERE məcburidir; dəyəri `null` / boş / boş kolleksiya olan şərt `InvalidQueryException` verir və UPDATE icra olunmur.
- INSERT/UPDATE-də sütun və cədvəl adları yoxlanılır və dırnaqla yazılır.
- `GenericMyBatisMapper`-ə `insertDynamic` və `updateDynamic` əlavə olundu.

### Model generator

- ⚠️ **Sütun sabitləri cədvəl adını daşıyır:** `CashFlow.ID = "cash_flow.id"`.
  Əvvəl `"fkCashItemId"` idi (camelCase), bu da `column t.fkcashitemid does not exist` xətası verirdi.
  Köhnə yazılış `"t." + CashFlow.ID` indi `t.cash_flow.id` verir. Bunu `CashFlow.ID` və ya `"t." + CashFlow.Col.ID` ilə əvəz edin.
- Yeni: **`Col` daxili sinfi**, yalnız sütun adları ilə: `CashFlow.Col.ID = "id"`. Alias ilə istifadə üçündür.
- ⚠️ **`numeric` / `decimal` → `BigDecimal`.** Əvvəl `numeric` → `Long`, `decimal` → `Double` idi.
  Köhnə davranış lazımdırsa: `typeMapping=numeric:Long`.
- Yeni: **`typeMapping` və `columnTypeMapping` arqumentləri** (DB tipi / sütun → Java tipi).

### Sorğu qurucusu (`MyBatisQuery`)

- ⚠️ **Nəticə açarları camelCase-dir:** `fk_currency_id` → `fkCurrencyId`.
- ⚠️ **`page()` 0-dan başlayır** (`PageRequest.of` kimi). `pageNumber = 1` ikinci səhifədir.
  `page(null, size)` artıq NPE vermir; `pageSize` null/≤0 olsa səhifələmə tətbiq olunmur.
- ⚠️ **`selectAs` alias-ı dırnaqla yazır:** `AS "averageCost"`. Açar artıq kiçik hərfə çevrilmir.
- Düzəliş: **`agg()` SQL-ə yazılmırdı.** İndi `SUM(...) AS "alias"`, `roundScale` → `ROUND`, `orderDirection` → ORDER BY.
- Düzəliş: **GROUP BY olan sorğularda COUNT** `SELECT *` alt sorğusu qururdu və Postgres-də xəta verirdi.
- Düzəliş: **`page()`-dən sonra əlavə olunan filtr** LIMIT/OFFSET parametrlərini sürüşdürürdü.
- Düzəliş (təhlükəsizlik): **`on/andOn(col, Op, value)`** dəyəri SQL-ə dırnaqsız yapışdırırdı (`t1.status = A`). İndi parametrdir.
- Yeni: **alias-sız JOIN** formaları: `leftJoin(table)`, `leftJoin(table, left, right)` (inner/right/full üçün də).
- Yeni: **cədvəl adı → alias avtomatik çevrilməsi** (`cash_flow.id` → `t.id`), self-join qaydası ilə.
- Yeni: `MyBatisQuery.col(alias, column)`.
- Yeni: **`orderBy(List<Map<String,String>>)`.** Frontend sıralaması; sahə SELECT-dən tapılır, naməlum sahə → `InvalidQueryException`.
- Yeni: **`defaultOrderBy(column, direction)`.**
- Yeni: **`execute()`** parametrsiz, default SqlSession ilə.

### Spring Boot

- Yeni: **`MyBatisFluentAutoConfiguration`.** `SqlSession` inject etmək və `@MapperScan` lazım deyil.
- Yeni: **`mybatis-fluent.show-sql`** parametri.

### Loglama

- Yeni: SQL **parametrlər yerinə qoyulmuş** halda, icra müddəti və sətir sayı ilə loglanır. Logger: `az.mbm.wapper.sql`.
- Əvvəlki `Executing query with context: QueryContext@...` log sətri silindi.

### Sənədlər

- README yeniləndi; `USAGE_GUIDE.md`, `QUICK_REFERENCE.md`, `SPRING_INTEGRATION.md`, `MODEL_GENERATOR.md` yenidən yazıldı.
- Köhnə sənədlər `docs/archive/` qovluğuna köçürüldü.

### Sonrakı düzəlişlər

- Düzəliş: **`concat()`** yanlış SQL qururdu (`CONCAT(, a, ' ', b)`). İndi `CONCAT(a, ' ', b) AS "alias"`; `separator` `null`/boş ola bilər.
- ⚠️ **`orFilter()` məntiqi dəyişdi.** Əvvəl şərtlər mötərizəsiz, qarışıq `OR`/`AND` ilə birləşirdi. İndi eyni qrup mötərizə içində `OR`, qalan şərtlərlə `AND`: `a AND (b OR c)`.
- Yeni: **`orFilter(group, column, op)`** dəyərsiz forma (`IS_NULL`).
- Düzəliş: **`Op.BETWEEN`** işləmirdi. İndi 2 elementli `List`/massiv qəbul edir. Yeni metod: **`between(column, from, to)`**; açıq sərhəddə `>=` və ya `<=` tətbiq olunur.
- Yeni: `IN` / `NOT_IN` massiv və tək dəyər də qəbul edir; boş massiv atlanır.
- ⚠️ **`selectRound`, `coalesce`, `computedColumn`, `caseWhen`, `concat` alias-ı dırnaqla yazır**, camelCase alias artıq kiçik hərfə çevrilmir. Əvvəl `"fullname"` açarına baxan kod indi `"fullName"`-ə baxmalıdır.
- Düzəliş (təhlükəsizlik): `caseWhen`, `coalesce`, `concat` dəyərlərindəki tək dırnaqlar escape olunur (`'O''Brien'`).
- `caseWhen` `IS_NULL` / `IS_NOT_NULL` ilə işləyir. `coalesce`-də `default` `null` ola bilər.
- **`slf4j-simple` artıq runtime asılılıq deyil** (yalnız testlər üçün). İstifadəçi layihələrində `exclude` lazım deyil (qalsa da zərəri yoxdur).
- ⚠️ **Generator: `url`, `username`, `package` məcburidir.** Əvvəl verilməyəndə layihəyə aid daxili default dəyərlər istifadə olunurdu.
