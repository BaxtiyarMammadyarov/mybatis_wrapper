# İstifadə Kılavuzu

Bu sənəd `MyBatisQuery` (SELECT, DTO-ya çevirmə, cursor), `MyBatisInsert`, `MyBatisUpdate` və `MyBatisDelete` API-sini tam izah edir. Qurulma üçün [README.md](README.md), Spring təfərrüatları üçün
[SPRING_INTEGRATION.md](SPRING_INTEGRATION.md), model generasiyası üçün [MODEL_GENERATOR.md](MODEL_GENERATOR.md).

Nümunələrdə istifadə olunan modellər (`CashFlow`, `CashItem`, `WarehouseFlow`, `Product`, `Warehouse`)
[model generator](MODEL_GENERATOR.md) ilə yaradılıb.

## Mündəricat

1. [Əsas anlayışlar](#1-əsas-anlayışlar)
2. [Sütun sabitləri: alias-sız və alias ilə](#2-sütun-sabitləri-alias-sız-və-alias-ilə)
3. [SELECT](#3-select)
4. [JOIN](#4-join)
5. [Filtrlər (WHERE)](#5-filtrlər-where)
6. [GROUP BY, aqreqatlar, HAVING](#6-group-by-aqreqatlar-having)
7. [Sıralama (ORDER BY)](#7-sıralama-order-by)
8. [Səhifələmə və say](#8-səhifələmə-və-say)
9. [İcra və nəticə](#9-icra-və-nəticə)
10. [SQL loglama](#10-sql-loglama)
11. [Xətalar](#11-xətalar)
12. [INSERT](#12-insert)
13. [UPDATE](#13-update)
14. [Kilidləmə: pessimistic və optimistic](#14-kilidləmə-pessimistic-və-optimistic)
15. [DTO-ya çevirmə: executeAs və executeOne](#15-dto-ya-çevirmə-executeas-və-executeone)
16. [Cursor: böyük nəticəni sətir-sətir oxumaq](#16-cursor-böyük-nəticəni-sətir-sətir-oxumaq)
17. [Tam nümunə: hesabat servisi](#17-tam-nümunə-hesabat-servisi)
18. [Diqqət ediləcək məqamlar](#18-diqqət-ediləcək-məqamlar)

---

## 1. Əsas anlayışlar

Hər sorğu `MyBatisQuery.from(...)` ilə başlayır və `execute()` ilə bitir:

```java
SelectTable result = MyBatisQuery.from(CashFlow.TABLE_NAME)   // FROM cash_flow
    .select(CashFlow.ID, CashFlow.TOTAL_PRICE)                 // SELECT cash_flow.id, cash_flow.total_price
    .filter(CashFlow.STATUS, Op.EQUAL, "A")                    // WHERE cash_flow.status = 'A'
    .execute();

List<Map<String, Object>> rows = result.getList();   // [{id=..., totalPrice=...}, ...]
```

Bilməli olduğunuz qaydalar:

- **Metodların sırası SQL-in sırasına təsir etmir.** `filter` `select`-dən əvvəl də yazıla bilər; SQL düzgün qurulur.
- **Dəyərlər həmişə parametrdir** (`#{params.p0}`), SQL-ə mətn kimi yapışdırılmır.
- **Sütun adları və ifadələr isə SQL-ə olduğu kimi yazılır.** Onları frontend-dən gələn məlumatla qurmayın.
  Frontend-dən gələn sıralama üçün [orderBy(List)](#dinamik-sıralama-frontend-dən) var.
- **Nəticə açarları camelCase-dir:** `fk_currency_id` → `fkCurrencyId`.

## 2. Sütun sabitləri: alias-sız və alias ilə

Generator hər model üçün iki dəst sabit yaradır:

```java
public class CashFlow {
    public static final String TABLE_NAME = "cash_flow";
    public static final String ID = "cash_flow.id";             // cədvəl adı ilə
    ...
    public static final class Col {
        public static final String ID = "id";                   // yalnız sütun adı
        ...
    }
}
```

### Alias-sız (tövsiyə olunan, sadə hallar üçün)

Sabitlər cədvəl adını daşıyır, ona görə alias yazmağa ehtiyac yoxdur. JOIN olanda da sütunlar qarışmır:

```java
MyBatisQuery.from(CashFlow.TABLE_NAME)
    .select(CashFlow.ID, CashItem.ID + " AS cash_item_id")
    .leftJoin(CashItem.TABLE_NAME, CashFlow.FK_CASH_ITEM_ID, CashItem.ID).done()
    .filter(CashFlow.STATUS, Op.EQUAL, "A");
// SELECT cash_flow.id, cash_item.id AS cash_item_id FROM cash_flow
//   LEFT JOIN cash_item ON cash_flow.fk_cash_item_id = cash_item.id WHERE cash_flow.status = ?
```

### Alias ilə (custom alias)

Qısa alias istəyirsinizsə, `Col` sabitlərini alias ilə birləşdirin:

```java
private static final String T = "t.";    // warehouse_flow
private static final String T1 = "t1.";  // product

MyBatisQuery.from(WarehouseFlow.TABLE_NAME, "t")
    .select(T + WarehouseFlow.Col.ID, T1 + Product.Col.PRODUCT_NAME)
    .leftJoin(Product.TABLE_NAME, "t1")
        .on(T + WarehouseFlow.Col.FK_PRODUCT_ID, T1 + Product.Col.ID)
        .done();
// SELECT t.id, t1.product_name FROM warehouse_flow t LEFT JOIN product t1 ON t.fk_product_id = t1.id
```

### Qarışıq: alias verilib, amma cədvəl adlı sabit yazılıb

Kitabxana `cash_flow.` önəkini avtomatik olaraq alias-a çevirir:

```java
MyBatisQuery.from(CashFlow.TABLE_NAME, "t")
    .select(CashFlow.ID)                       // -> t.id
    .filter(CashFlow.STATUS, Op.EQUAL, "A");   // -> t.status
```

Bu çevirmə select, filter, join ON, group by, having, order by və aqreqatların hamısında işləyir.

### Eyni cədvələ iki dəfə JOIN (self-join)

Qayda: **cədvəl adlı sabit (`CashFlow.ID`) həmişə cədvəlin İLK istifadəsinə aiddir.**
Əvvəl `from`-a, sonra sıra ilə join-lərə baxılır. İkinci istifadəyə alias verin və onu `Col` ilə yazın:

```java
// FK_PARENT_ID - nümunə üçün (cədvəlin özünə istinad edən sütun)
MyBatisQuery.from(CashFlow.TABLE_NAME)                                // 1-ci istifadə: alias yoxdur
    .select(CashFlow.ID, "t2." + CashFlow.Col.ID + " AS parent_id")
    .leftJoin(CashFlow.TABLE_NAME, "t2", CashFlow.FK_PARENT_ID, "t2." + CashFlow.Col.ID).done();
// SELECT cash_flow.id, t2.id AS parent_id FROM cash_flow LEFT JOIN cash_flow t2 ON cash_flow.fk_parent_id = t2.id
```

`MyBatisQuery.col("t2", CashFlow.ID)` də `"t2.id"` qaytarır.

## 3. SELECT

| Metod | SQL | Qeyd |
|---|---|---|
| `select(String... columns)` | `col1, col2` | Heç nə seçilməsə `SELECT *` |
| `selectAs(column, alias)` | `column AS "alias"` | Alias dırnaqla yazılır, açar dəyişmir (`averageCost`) |
| `selectRound(column, scale, alias)` | `ROUND(column, 2) AS "alias"` | |
| `concat(alias, separator, cols...)` | `CONCAT(a, ' ', b) AS "alias"` | `separator` `null`/boş → ayırıcısız |
| `coalesce(alias, default, cols...)` | `COALESCE(a, b, 'default') AS "alias"` | `default` `null` → default əlavə olunmur |
| `computedColumn(alias, t1, MathOp, c1, t2, c2)` | `(t1.c1 * t2.c2) AS "alias"` | `MathOp`: `ADD`, `SUBTRACT`, `MULTIPLY`, `DIVIDE` |
| `caseWhen(col, Op, value, then, else, alias)` | `CASE WHEN col = 'v' THEN 't' ELSE 'e' END AS "alias"` | `IS_NULL`/`IS_NOT_NULL` ilə `value` nəzərə alınmır |
| `distinct()` | `SELECT DISTINCT` | |

Köməkçi metodların hamısı alias-ı dırnaqla yazır, ona görə camelCase alias olduğu kimi qalır (`fullName`).
`concat`, `coalesce`, `caseWhen` dəyərləri SQL literal kimi yazır: tək dırnaqlar ikiləşdirilir (`O'Brien` → `'O''Brien'`).

```java
.concat("fullName", " ", "u.first_name", "u.last_name")              // CONCAT(u.first_name, ' ', u.last_name) AS "fullName"
.coalesce("productName", "-", T1 + Product.Col.PRODUCT_NAME)          // COALESCE(t1.product_name, '-') AS "productName"
.caseWhen(T + WarehouseFlow.Col.ACTION_TYPE, Op.EQUAL, "in", "Mədaxil", "Məxaric", "actionText")
```

`select` daxilində `AS` də yaza bilərsiniz:

```java
.select(CashItem.FK_CASH_ITEM_GROUP + " as fk_cash_group_id")    // nəticədə açar: fkCashGroupId
```

Hesablanmış sütun üçün ən etibarlı yol `selectAs`-dir:

```java
.selectAs("(" + T + WarehouseFlow.Col.AVERAGE_COST + " + " + T + WarehouseFlow.Col.PURCHASE_EXPENSE + ")",
          "averageCost")
// (t.average_cost + t.purchase_expense) AS "averageCost"
```

> **Alias və açar adı.** Postgres dırnaqsız adları kiçik hərfə çevirir: `AS totalPrice` → açar `totalprice` olur.
> İki yol var: snake_case alias yazın (`AS total_price` → açar `totalPrice`), ya da dırnaqlı alias verən
> `selectAs`/`agg` istifadə edin.

## 4. JOIN

### Formalar

```java
// Alias-sız, qısa forma
.leftJoin(CashItem.TABLE_NAME, CashFlow.FK_CASH_ITEM_ID, CashItem.ID).done()

// Alias ilə, qısa forma
.leftJoin(Warehouse.TABLE_NAME, "w", T + WarehouseFlow.Col.FK_WAREHOUSE_ID, "w." + Warehouse.Col.ID).done()

// Bir neçə şərt
.leftJoin(Product.TABLE_NAME, "t1")
    .on(T + WarehouseFlow.Col.FK_PRODUCT_ID, "t1." + Product.Col.ID)   // sütun = sütun
    .andOn("t1." + Product.Col.STATUS, Op.EQUAL, "A")                   // sütun = dəyər (parametr)
    .andOnIsNotNull("t1." + Product.Col.PRODUCT_NAME)
    .done()
```

- Mövcud növlər: `leftJoin`, `innerJoin`, `rightJoin`, `fullJoin`. Hər birinin 4 forması var: `(table)`, `(table, alias)`, `(table, left, right)`, `(table, alias, left, right)`.
- **`.done()` mütləqdir.** `done()` çağırılmasa, join sorğuya əlavə olunmur.
- `on(column, Op, value)` / `andOn(column, Op, value)` dəyəri parametr kimi ötürür.

| JoinBuilder metodu | SQL |
|---|---|
| `on(left, right)` / `andOn(left, right)` | `left = right` |
| `on(col, Op, value)` / `andOn(col, Op, value)` | `col = #{param}` |
| `andOnIsNull(col)` / `andOnIsNotNull(col)` | `col IS NULL` / `col IS NOT NULL` |

## 5. Filtrlər (WHERE)

```java
.filter(CashFlow.STATUS, Op.EQUAL, "A")
.filter(CashFlow.ACTION_TYPE, Op.IN, dto.getActionType())             // List / Set
.filter(CashFlow.OPERATION_DATE, Op.GREATER_THAN_OR_EQUAL, dto.getFromDate())
.filter(Product.PRODUCT_NAME, Op.LIKE, "%" + text + "%")
.filter(CashFlow.FK_REQUEST_ID, Op.IS_NULL)                           // dəyərsiz forma
```

**Boş dəyərlər atlanır:** `value` `null`, `""` və ya boş kolleksiyadırsa filtr əlavə olunmur.
Ona görə DTO-dan gələn bütün filtrləri `if` yazmadan ardıcıl yaza bilərsiniz.

| `Op` | SQL | Dəyər |
|---|---|---|
| `EQUAL`, `NOT_EQUAL` | `=`, `!=` | tək dəyər |
| `GREATER_THAN`, `GREATER_THAN_OR_EQUAL` | `>`, `>=` | tək dəyər |
| `LESS_THAN`, `LESS_THAN_OR_EQUAL` | `<`, `<=` | tək dəyər |
| `IN`, `NOT_IN` | `IN (?, ?, ...)` | `Collection`, massiv və ya tək dəyər; hər element ayrıca parametrdir |
| `LIKE`, `NOT_LIKE` | `LIKE ?` | `%`-i özünüz əlavə edin |
| `IS_NULL`, `IS_NOT_NULL` | `IS NULL` | `filter(column, op)` formasından istifadə edin |
| `BETWEEN` | `BETWEEN ? AND ?` | 2 elementli `List` və ya massiv; və ya `between(col, from, to)` |

Filtrlər `AND` ilə birləşir; `OR` üçün [orFilter](#or-şərtləri-orfilter).

### BETWEEN

```java
.between(CashFlow.OPERATION_DATE, dto.getFromDate(), dto.getToDate())
// ikisi də var   -> cash_flow.operation_date BETWEEN ? AND ?
// yalnız from    -> cash_flow.operation_date >= ?
// yalnız to      -> cash_flow.operation_date <= ?
// ikisi də null  -> filtr yoxdur

.filter(CashFlow.OPERATION_DATE, Op.BETWEEN, List.of(from, to))   // eyni nəticə
```

`Op.BETWEEN` ilə 2-dən fərqli sayda element `IllegalArgumentException` verir.

### OR şərtləri (orFilter)

Eyni qrup adı ilə verilən şərtlər mötərizə içində `OR` ilə birləşir; qrup qalan şərtlərə `AND` ilə qoşulur:

```java
.filter(T + WarehouseFlow.Col.STATUS, Op.EQUAL, "A")
.orFilter("search", T1 + Product.Col.PRODUCT_NAME, Op.LIKE, "%" + text + "%")
.orFilter("search", T1 + Product.Col.PRODUCT_BARCODE, Op.LIKE, "%" + text + "%")
.orFilter("noGroup", T1 + Product.Col.FK_PRODUCT_GROUP_ID, Op.IN, groupIds)
.orFilter("noGroup", T1 + Product.Col.FK_PRODUCT_GROUP_ID, Op.IS_NULL)
// t.status = ? AND (t1.product_name LIKE ? OR t1.product_barcode LIKE ?)
//              AND (t1.fk_product_group_id IN (?, ?) OR t1.fk_product_group_id IS NULL)
```

- Qrup ilk şərtinin yerində durur; eyni qrupun şərtləri arada başqa filtr olsa da birlikdə qalır.
- Boş dəyərlər `filter` kimi atlanır. Qrupda tək şərt qalırsa, mötərizə qoyulmur; heç biri qalmırsa qrup yoxa çıxır.
  Diqqət: `"search"` qrupunda yalnız bir şərt boş olsa, qalan şərt tək başına tətbiq olunur.
- `IN`, `BETWEEN`, `IS_NULL` (`orFilter(group, col, op)`) da işləyir.

**`globalFilter(Map<String, Object>)`** hər cüt üçün `filter(key, Op.EQUAL, value)` çağırır.
Açarlar SQL-ə birbaşa yazılır, ona görə frontend-dən gələn Map-i olduğu kimi ötürməyin.

### Tarixlər `bigint` kimi saxlanılırsa

Bəzi cədvəllərdə tarix `bigint` (`yyyyMMddHHmmss`) kimi saxlanılır, məsələn `operation_date = 20260911154600`.
Belə sütunu `LocalDate` ilə müqayisə etmək olmaz (`operator does not exist: bigint >= date`); ədəd göndərin:

```java
.filter(CashFlow.OPERATION_DATE, Op.GREATER_THAN_OR_EQUAL, 20260901000000L)
.filter(CashFlow.OPERATION_DATE, Op.LESS_THAN_OR_EQUAL, 20260911235959L)
```

### Ortaq filtrlər

Siyahı və cəm sorğuları eyni filtrləri istifadə edirsə, onları bir metoda çıxarın:

```java
private void applyFilters(MyBatisQuery query, CashFlowRequestDto dto) {
    query.filter(CashFlow.STATUS, Op.EQUAL, "A")
         .filter(CashFlow.ACTION_TYPE, Op.IN, dto.getActionType())
         .filter(CashFlow.OPERATION_DATE, Op.GREATER_THAN_OR_EQUAL, dto.getFromDate());
}
```

## 6. GROUP BY, aqreqatlar, HAVING

```java
MyBatisQuery.from(CashFlow.TABLE_NAME)
    .select(CashFlow.FK_CURRENCY_ID)
    .groupBy(CashFlow.FK_CURRENCY_ID)
    .agg(Agg.SUM, CashFlow.TOTAL_PRICE, "totalPrice")                  // SUM(cash_flow.total_price) AS "totalPrice"
    .agg(Agg.SUM, CashFlow.TOTAL_PRICE_IN, "totalPriceIn", 2, "DESC")  // ROUND(SUM(...), 2) AS "totalPriceIn", ORDER BY ... DESC
    .havingFilter("SUM(" + CashFlow.TOTAL_PRICE + ")", Op.GREATER_THAN, 1000)
    .execute();
```

- `Agg`: `SUM`, `AVG`, `COUNT`, `MAX`, `MIN`.
- `agg(func, column, alias, roundScale, orderDirection)`: `roundScale` verilsə `ROUND(..., n)` tətbiq olunur. `orderDirection` verilsə, ORDER BY-a əlavə olunur. Hər ikisi `null` ola bilər.
- Alias dırnaqla yazılır, ona görə açar olduğu kimi qalır (`totalPrice`).
- **HAVING-də alias işləmir** (Postgres qaydası), ifadənin özünü yazın: `"SUM(cash_flow.total_price)"`.
- SELECT-dəki aqreqat olmayan hər sütun GROUP BY-da olmalıdır. Postgres-də cədvəlin primary key-i GROUP BY-dadırsa, o cədvəlin digər sütunları avtomatik qəbul olunur.

Bütün sətirlər üzrə ümumi cəm (GROUP BY-sız):

```java
MyBatisQuery.from(CashFlow.TABLE_NAME)
    .agg(Agg.SUM, CashFlow.TOTAL_PRICE, "totalPrice")
    .agg(Agg.SUM, CashFlow.TOTAL_PRICE_IN, "totalPriceIn")
    .execute();   // 1 sətir: {totalPrice=..., totalPriceIn=...}
```

## 7. Sıralama (ORDER BY)

### Sabit sıralama

```java
.orderBy(CashFlow.OPERATION_DATE, "DESC")
.orderBy("cash_flow.operation_date desc, cash_flow.id asc")   // mətn forması
```

### Dinamik sıralama (frontend-dən)

Frontend sıralamanı nəticə açarı ilə göndərir: `[{"productName":"asc"}, {"operationDate":"desc"}]`.
Bunu birbaşa ötürün:

```java
.orderBy(dto.getOrderByDirection())                                  // List<Map<String, String>>
.defaultOrderBy(T + WarehouseFlow.Col.OPERATION_DATE, "DESC")        // heç bir sıralama gəlməsə
.defaultOrderBy(T + WarehouseFlow.Col.ID, "DESC")
```

Kitabxana sahə adını **SELECT siyahısında** axtarır:

| Gələn sahə | SELECT-də | ORDER BY |
|---|---|---|
| `productName` | `t1.product_name` | `t1.product_name ASC` (alias-ı özü tapır) |
| `averageCost` | `selectAs(..., "averageCost")` | `"averageCost"` |
| `totalPrice` | `agg(..., "totalPrice")` | `"totalPrice"` |
| `fkCashGroupId` | `... as fk_cash_group_id` | `fk_cash_group_id` |
| `operation_date` | `t.operation_date` | snake_case yazılış da qəbul olunur |

Qaydalar:

- **Yalnız SELECT-də olan sahə ilə sıralamaq olar.** Bu, SQL injection-un qarşısını alır.
  Naməlum sahə üçün `InvalidQueryException` atılır, mesajda mümkün sahələrin siyahısı olur.
- **İstiqamət** `asc`/`desc` olmalıdır (böyük-kiçik hərf fərq etmir); `null` → `ASC`. Başqa dəyər `InvalidQueryException` verir.
- **`defaultOrderBy` yalnız** heç bir başqa sıralama olmadıqda tətbiq olunur. Başqa sıralama dedikdə `orderBy(column, dir)`, `orderBy(List)` və ya `agg(..., orderDirection)` nəzərdə tutulur.
- `null` və ya boş siyahı heç nə etmir.
- SELECT boşdursa (`SELECT *`), sahə əsas cədvəlin sütunu kimi qəbul olunur: `operationDate` → `t.operation_date`.

## 8. Səhifələmə və say

```java
.page(dto.getPageNumber(), dto.getPageSize())   // LIMIT ? OFFSET ?
.withCount()                                    // ayrıca COUNT sorğusu -> getTotalCount()
```

- **`pageNumber` 0-dan başlayır** (Spring-in `PageRequest.of` kimi): `OFFSET = pageNumber × pageSize`.
  Birinci səhifəni `1` kimi göndərsəniz, ilk `pageSize` qədər sətir atlanar.
- `pageNumber` `null` və ya mənfidirsə 0 qəbul olunur. `pageSize` `null` və ya `<= 0`-dırsa səhifələmə tətbiq olunmur.
- `page()` istənilən yerdə çağırıla bilər, sonradan əlavə olunan filtrlər onu pozmur.

| Metod | Nə edir |
|---|---|
| `withCount()` | Data + `COUNT` sorğusu. `getTotalCount()` = səhifələmədən əvvəlki ümumi say |
| `skipCount()` | `withCount()`-u ləğv edir |
| `onlyCount()` | Yalnız say; `getList()` boş olur (`withCount()` ilə birlikdə istifadə edin) |

COUNT sorğusu JOIN, GROUP BY və ya DISTINCT olanda alt sorğu (`SELECT COUNT(*) FROM (...) _count`) kimi qurulur.
Bu alt sorğuda LIMIT/OFFSET və ORDER BY yoxdur.

## 9. İcra və nəticə

```java
SelectTable result = query.execute();            // default SqlSession (Spring-də avtomatik)
SelectTable result = query.execute(sqlSession);  // öz session-unuzla
```

`SelectTable`:

| Metod | Qaytarır |
|---|---|
| `getList()` | `List<Map<String, Object>>`, açarlar camelCase-dir |
| `getTotalCount()` | `withCount()` olubsa ümumi say, yoxsa `0` |

Nəticə haqqında:

- **Açarlar:** sütun adı (`fk_currency_id`) → `fkCurrencyId`. Alt xətt olmayan açarlar olduğu kimi qalır.
- **Eyni adlı iki sütun** (`t.id` və `t1.id`) eyni açara düşür. Birinə alias verin: `"t1." + Product.Col.ID + " AS product_id"`.
- **NULL dəyərli sütunlar** MyBatis-in standart davranışına görə Map-ə düşmür. Həmişə görünməsini istəyirsinizsə:
  `mybatis.configuration.call-setters-on-nulls: true`.
- **Tiplər:** `numeric` → `BigDecimal`, `bigint` → `Long`, `double precision` → `Double` və s. JDBC sürücüsü necə qaytarırsa, elə qalır.
- **Sətirlər `Row` tipindədir** (`LinkedHashMap<String, Object>`), `Map` kimi işləyir, üstəlik tipli getter-lər var:
  `row.getLong("fkItemId")`, `row.getBigDecimal("totalPrice")`.

`Map` əvəzinə DTO lazımdırsa: [15. DTO-ya çevirmə](#15-dto-ya-çevirmə-executeas-və-executeone).
Nəticə böyükdürsə (export, batch emal): [16. Cursor](#16-cursor-böyük-nəticəni-sətir-sətir-oxumaq).

## 10. SQL loglama

```yaml
# application.yaml - iki yoldan biri
logging:
  level:
    az.mbm.wapper.sql: DEBUG       # yalnız debug-da

mybatis-fluent:
  show-sql: true                   # log səviyyəsini dəyişmədən, INFO ilə
```

Log nümunəsi (parametrlər yerinə qoyulub, DB alətinə kopyalanıb işlədilə bilər):

```
INFO az.mbm.wapper.sql : [select] SELECT t.id, ... FROM warehouse_flow t LEFT JOIN product t1 ON ... AND t1.status = 'A' WHERE t.status = 'A' ORDER BY t.operation_date DESC LIMIT 20 OFFSET 0
INFO az.mbm.wapper.sql : [select] 115 ms, 20 rows
INFO az.mbm.wapper.sql : [count] SELECT COUNT(*) FROM (...) AS _count
INFO az.mbm.wapper.sql : [count] 30 ms, count=247
```

> Logda dəyərlər açıq görünür. Production-da həssas məlumat varsa söndürün.

## 11. Xətalar

| Xəta | Nə vaxt | Tövsiyə |
|---|---|---|
| `InvalidQueryException` (`IllegalArgumentException`-dan) | Naməlum sıralama sahəsi, yanlış istiqamət; UPDATE-də boş WHERE dəyəri; INSERT/UPDATE-də yanlış sütun adı | 400 Bad Request-ə çevirin |
| `IllegalStateException` | Default `SqlSession` qurulmayıb; `forUpdate()` / `cursor()` transaction-sız | Spring-də `mybatis-spring-boot-starter`, ya da `execute(session)`; `@Transactional` |
| `DtoMappingException` (`IllegalStateException`-dan) | `executeAs` / `Row.getXxx`: DTO qurula bilmir, dəyər tipə çevrilə bilmir | DTO-nu düzəldin (500) |
| `TooManyResultsException` (MyBatis) | `executeOne` birdən çox sətir tapdı | Filtri dəqiqləşdirin |
| `OptimisticLockException` | `optimisticLock(...)` ilə UPDATE heç bir sətri dəyişmədi | 409 Conflict-ə çevirin |
| `CannotAcquireLockException` (Spring) | `noWait()`, `lock_timeout`, deadlock | 409 Conflict və ya təkrar cəhd |
| `BadSqlGrammarException` / `PersistenceException` | SQL-də səhv: naməlum sütun, tip uyğunsuzluğu | Logda SQL-ə baxın ([10](#10-sql-loglama)) |

`InvalidQueryException`-ı 400-ə çevirmək:

```java
@RestControllerAdvice
public class QueryExceptionHandler {
    @ExceptionHandler(InvalidQueryException.class)
    public ResponseEntity<Map<String, Object>> handle(InvalidQueryException e) {
        return ResponseEntity.badRequest().body(Map.of("status", 400, "message", e.getMessage()));
    }
}
```

Tez-tez rast gəlinən SQL xətaları:

| Xəta | Səbəb |
|---|---|
| `column t.fkcashitemid does not exist` | Sütun adı camelCase yazılıb; sabitlərdən istifadə edin (`CashFlow.Col.FK_CASH_ITEM_ID`) |
| `operator does not exist: bigint >= date` | `bigint` tarix sütunu `LocalDate` ilə müqayisə olunur, bax [5](#tarixlər-bigint-kimi-saxlanılırsa) |
| `column "x" must appear in the GROUP BY clause` | SELECT-dəki sütun GROUP BY-da deyil və aqreqat deyil |
| `column reference "id" is ambiguous` | JOIN olan sorğuda `Col` sabiti alias-sız yazılıb (`CashFlow.Col.ID`); cədvəl adlı sabit (`CashFlow.ID`) və ya `"t." + CashFlow.Col.ID` yazın |

## 12. INSERT

```java
// Model obyekti: bütün sahələr bir sütundur (null olanlar da NULL kimi yazılır)
MyBatisInsert.into(CashFlow.TABLE_NAME).row(cashFlow).execute();

// Çox sətir: INSERT ... VALUES (...), (...), ...  - 500-lük hissələrlə
int inserted = MyBatisInsert.into(CashFlow.TABLE_NAME)
    .rows(cashFlowList)
    .batchSize(500)
    .execute();

// Əl ilə bir sətir
MyBatisInsert.into(CashFlow.TABLE_NAME)
    .value(CashFlow.Col.ID, UUID.randomUUID().toString())
    .value(CashFlow.Col.STATUS, "A")
    .value(CashFlow.TOTAL_PRICE, new BigDecimal("12.50"))    // cədvəl adlı sabit də olar
    .execute();
```

| Metod | Nə edir |
|---|---|
| `into(table)` | `INSERT INTO "table"` |
| `row(Object)` | Model obyekti (bütün sahələr) və ya `Map` (yalnız verilən açarlar) |
| `rows(Collection)` | Bir neçə sətir; boş / `null` siyahı → heç nə edilmir, `execute()` `0` qaytarır |
| `value(column, value)` | Əl ilə qurulan sətrə sütun; bütün `value(...)` çağırışları **eyni** sətrə aiddir |
| `exclude(columns...)` | Bu sütunlar yazılmır (məs. DB-nin özü yaradan id) |
| `skipNulls()` | `null` dəyərlər üçün `NULL` əvəzinə `DEFAULT` yazılır, DB-dəki default dəyər tətbiq olunur |
| `batchSize(n)` | Bir statement-dəki maksimum sətir sayı (default 500) |
| `build()` | Statement-ləri qurur, icra etmir (`List<WriteStatement>`, `toDebugSql()` ilə SQL) |
| `execute()` / `execute(session)` | İcra edir, insert olunan sətir sayını qaytarır |

**Sütunlar necə tapılır:**

- **Model obyekti:** `static` və `transient` olmayan bütün sahələr. Sütun adı modelin `Col` sinfindən götürülür
  (`fkCashItemId` → `fk_cash_item_id`); `Col` yoxdursa camelCase → snake_case.
- **Map:** açar `"cash_flow.id"`, `"id"`, `"fkCashItemId"` (məs. SELECT nəticəsindən) və ya `"ID"` ola bilər.
  Bir sətirdə olmayan sütun üçün `DEFAULT` yazılır.
- Sütun və cədvəl adları dırnaqla yazılır (`"user"`, `"order"` kimi rezerv sözlər də işləyir).
  Yalnız sadə adlar qəbul olunur (`[A-Za-z_][A-Za-z0-9_$]*`); başqa cədvələ aid sütun (`"other.id"`) `InvalidQueryException` verir.
  Ona görə Map frontend-dən gəlsə belə SQL injection mümkün deyil.

**Null və default:** standart olaraq model obyektinin bütün sütunları yazılır, `null` olanlar da. Sütunun DB-də
default dəyəri varsa (`id DEFAULT gen_random_uuid()`, `created_date DEFAULT now()`), `NULL` onu ləğv edir.
Belə hallarda `skipNulls()` və ya `exclude(...)` istifadə edin.

**Batch:**

- Siyahı `batchSize` sətirlik hissələrə bölünür, hər hissə bir `INSERT ... VALUES (...), (...)` statement-idir.
- Bir statement-də ən çox 32 000 parametr olur (PostgreSQL JDBC limiti). Sütun çoxdursa hissə avtomatik kiçilir.
- ⚠️ **Hissələr ayrı statement-lərdir.** Spring-də `@Transactional` olmadan biri xəta versə, əvvəlkilər artıq
  yazılmış olur. Ya hamısı, ya heç biri lazımdırsa, metodu `@Transactional` edin.

```java
@Transactional
public int importFlows(List<CashFlow> flows) {
    return MyBatisInsert.into(CashFlow.TABLE_NAME).rows(flows).skipNulls().execute();
}
```

## 13. UPDATE

```java
int updated = MyBatisUpdate.table(CashFlow.TABLE_NAME)
    .set(CashFlow.Col.STATUS, "D")
    .set(CashFlow.Col.MODIFICATION_DATE, now)
    .where(CashFlow.ID, Op.EQUAL, dto.getId())                 // null / "" olarsa XƏTA
    .where(CashFlow.FK_CURRENCY_ID, Op.IN, dto.getCurrencyIds()) // boş list olarsa XƏTA
    .whereIsNull(CashFlow.Col.FK_REQUEST_ID)                    // NULL yoxlaması açıq yazılır
    .execute();
// UPDATE "cash_flow" SET "status" = ?, "modification_date" = ?
//   WHERE "id" = ? AND "fk_currency_id" IN (?, ?) AND "fk_request_id" IS NULL
```

### WHERE qaydaları

SELECT-dəki `filter(...)` boş dəyəri **atlayır**. UPDATE-in `where(...)`-i isə atlamır, **xəta verir**:
yazılan şərtlərin hamısı dəyərlə gəlməlidir, biri belə gəlməsə UPDATE icra olunmur.

| Vəziyyət | Nəticə |
|---|---|
| Heç bir `where(...)` yoxdur | `InvalidQueryException`: bütün cədvəli yeniləmək qadağandır |
| Dəyər `null`, `""`, yalnız boşluq | `InvalidQueryException` |
| `IN` üçün boş kolleksiya / massiv və ya `null` element | `InvalidQueryException` |
| `BETWEEN` sərhədlərindən biri `null` | `InvalidQueryException` |
| Heç bir `set(...)` yoxdur | `InvalidQueryException` |
| `NULL` yoxlamaq lazımdır | `whereIsNull(column)` / `whereIsNotNull(column)`; `where(col, EQUAL, null)` xəta verir |

Xəta mesajı boş gələn **bütün** şərtləri sadalayır və DB-yə heç bir sorğu getmir:

```
UPDATE cash_flow: WHERE şərtinin dəyəri boşdur: [cash_flow.id, cash_flow.fk_request_id].
Heç bir sətir yenilənmədi. NULL yoxlamaq üçün whereIsNull(...) istifadə edin.
```

`InvalidQueryException` `QueryExceptionHandler` ilə 400-ə çevrilir ([11](#11-xətalar)).

### Metodlar

| Metod | Nə edir |
|---|---|
| `table(table)` | `UPDATE "table"` |
| `set(column, value)` | `SET column = value`; `value` `null` → `NULL` |
| `setIfNotNull(column, value)` | `value` `null` deyilsə SET edir, `null`-dırsa sütun dəyişmir (PATCH üçün) |
| `setAll(Object)` | Model obyektinin / Map-in bütün sütunlarını SET edir |
| `exclude(columns...)` | `setAll` bu sütunları dəyişmir (id, created_date ...) |
| `skipNulls()` | `setAll` `null` sahələri dəyişmir |
| `where(column, Op, value)` | Məcburi dəyərli şərt; `EQUAL`, `NOT_EQUAL`, `>`, `<`, `LIKE`, `IN`, `NOT_IN`, `BETWEEN` |
| `whereIsNull(column)` / `whereIsNotNull(column)` | `IS NULL` / `IS NOT NULL` |
| `build()` | Statement-i qurur və yoxlayır, icra etmir (`WriteStatement`) |
| `execute()` / `execute(session)` | İcra edir, yenilənən sətir sayını qaytarır |

Şərtlər `AND` ilə birləşir. Ayrıca `set(...)` `setAll(...)`-ın eyni sütununun üzərinə yazılır.

Bütün sətri yeniləmək (id dəyişmədən):

```java
MyBatisUpdate.table(CashFlow.TABLE_NAME)
    .setAll(cashFlow)
    .exclude(CashFlow.Col.ID, CashFlow.Col.CREATED_DATE)
    .where(CashFlow.ID, Op.EQUAL, cashFlow.getId())
    .execute();
```

Qismən yeniləmə (DTO-da gələn sahələr):

```java
MyBatisUpdate.table(Product.TABLE_NAME)
    .setIfNotNull(Product.Col.PRODUCT_NAME, dto.getProductName())
    .setIfNotNull(Product.Col.PRODUCT_BARCODE, dto.getBarcode())
    .where(Product.ID, Op.EQUAL, dto.getId())
    .execute();   // heç bir sahə gəlməyibsə: "yenilənəcək sütun yoxdur"
```

> Yenilənən sətir sayını yoxlamaq tövsiyə olunur: `if (updated == 0) throw new NotFoundException(...)`.

### Transaction və commit

- **Spring:** `@Transactional` metodda transaction-a qoşulur. Transaction yoxdursa hər statement dərhal commit olunur (`SqlSessionTemplate`).
- **Spring-siz:** `execute(session)`-dan sonra `session.commit()` sizin işinizdir.

## 14. Kilidləmə: pessimistic və optimistic

Eyni sətri iki istifadəçi / thread eyni anda dəyişəndə biri digərinin dəyişikliyini üstündən yazmasın deyə.

| | Pessimistic | Optimistic |
|---|---|---|
| Fikir | Sətri oxuyanda kilidlə, başqaları gözləsin | Kilidləmə, yazanda yoxla: oxuduğumdan bəri dəyişibmi? |
| Kitabxanada | `MyBatisQuery ... .forUpdate()` | `MyBatisUpdate ... .optimisticLock(version, expected)` |
| Nə vaxt | Qısa, tez-tez toqquşan əməliyyatlar: anbar qalığı, balans, nömrə ardıcıllığı, növbə emalı | İstifadəçi formada uzun müddət redaktə edir; toqquşma nadirdir |
| Transaction | **Məcburi** (`@Transactional`) | Lazım deyil |
| Toqquşmada | Gözləyir (və ya `noWait` → xəta, `skipLocked` → keçir) | `OptimisticLockException` → 409 |

### Pessimistic: SELECT ... FOR UPDATE

Nümunələrdə `Product.STOCK`, `Product.Col.VERSION` və `Job` modeli şərtidir (sxeminizdə olmaya bilər).

```java
@Transactional
public void decreaseStock(String productId, BigDecimal qty) {
    Map<String, Object> row = MyBatisQuery.from(Product.TABLE_NAME)
        .select(Product.ID, Product.STOCK)
        .filter(Product.ID, Op.EQUAL, productId)
        .forUpdate()                    // SELECT ... FOR UPDATE - transaction bitənə qədər kilidli
        .execute().getList().get(0);

    BigDecimal stock = (BigDecimal) row.get("stock");
    if (stock.compareTo(qty) < 0) throw new IllegalStateException("Qalıq kifayət deyil");

    MyBatisUpdate.table(Product.TABLE_NAME)
        .set(Product.Col.STOCK, stock.subtract(qty))
        .where(Product.ID, Op.EQUAL, productId)
        .execute();
}   // commit -> kilid azad olunur
```

Eyni məhsul üçün paralel gələn ikinci çağırış `forUpdate()`-də gözləyir, birinci commit edəndən sonra **yenilənmiş** qalığı oxuyur.

| Metod | SQL |
|---|---|
| `forUpdate()` | `FOR UPDATE` |
| `forNoKeyUpdate()` | `FOR NO KEY UPDATE`: açar sütunları dəyişməyən UPDATE üçün daha yüngül; bu sətrə FK ilə istinad edən insert-ləri bloklamır |
| `forShare()` | `FOR SHARE`: oxuduğum sətir transaction bitənə qədər dəyişməsin |
| `lock(LockMode.KEY_SHARE)` | `FOR KEY SHARE` |
| `noWait()` | `NOWAIT`: sətir kilidlidirsə gözləmədən xəta |
| `skipLocked()` | `SKIP LOCKED`: kilidli sətirləri buraxır |
| `lockOf(tables...)` | `OF t, o`: yalnız bu cədvəllər; cədvəl adı və ya alias |

Qaydalar (pozulduqda DB-yə getmədən `IllegalStateException`):

- **Transaction məcburidir.** Spring-də `@Transactional` olmadan və ya `@Transactional(readOnly = true)` ilə `execute()` xəta verir:
  transaction olmasa kilid SELECT bitən kimi azad olunur və heç nəyi qorumur. Spring-siz `execute(session)`-da session autocommit olmamalıdır (`factory.openSession()`).
- **JOIN varsa default olaraq yalnız əsas cədvəl kilidlənir** (`FOR UPDATE OF t`). Join olunan cədvəlləri də kilidləmək üçün `lockOf(...)`.
  PostgreSQL LEFT JOIN-in nullable tərəfini onsuz da kilidləyə bilmir.
- `GROUP BY`, `agg(...)`, `HAVING`, `DISTINCT` ilə işləmir: kilid konkret sətirlərə qoyulur.
- `withCount()`-un COUNT sorğusu kilid qoymur; yalnız data sorğusu kilidləyir.
- Kilid `LIMIT/OFFSET`-dən sonra yazılır, yəni yalnız qaytarılan səhifə kilidlənir.

**Növbə emalı (bir neçə worker eyni cədvəldən iş götürür):**

```java
@Transactional
public List<Map<String, Object>> takeJobs() {
    List<Map<String, Object>> jobs = MyBatisQuery.from(Job.TABLE_NAME)
        .select(Job.ID, Job.PAYLOAD)
        .filter(Job.STATUS, Op.EQUAL, "NEW")
        .orderBy(Job.CREATED_DATE, "ASC")
        .page(0, 10)
        .forUpdate().skipLocked()       // başqa worker-in götürdüyü işlər buraxılır
        .execute().getList();
    // ... status = 'PROCESSING' et
    return jobs;
}
```

**Gözləmə müddəti:** `noWait()` dərhal xəta verir. Məhdud gözləmə üçün DB-nin `lock_timeout` parametrindən istifadə edin
(məs. `ALTER ROLE app_user SET lock_timeout = '5s'` və ya bağlantı parametri `options=-c lock_timeout=5000`).

**Xətalar:** `NOWAIT`, `lock_timeout` → PostgreSQL `55P03`; deadlock → `40P01`. Spring onları
`CannotAcquireLockException` / `PessimisticLockingFailureException`-a çevirir, adətən 409 qaytarılır
([SPRING_INTEGRATION.md](SPRING_INTEGRATION.md#xətaların-idarəsi)).

> Deadlock-dan qaçmaq üçün: bir transaction-da bir neçə sətri kilidləyirsinizsə, həmişə eyni ardıcıllıqla kilidləyin
> (məs. `orderBy(Product.ID, "ASC")` ilə bir sorğuda) və transaction-ı qısa saxlayın.

### Optimistic: version yoxlaması

Cədvəldə ədədi `version` sütunu (`version INT NOT NULL DEFAULT 0`):

```java
// 1. Oxu: frontend-ə version-u da göndərin
// 2. Yadda saxla: frontend köhnə version-u geri göndərir
int updated = MyBatisUpdate.table(Product.TABLE_NAME)
    .set(Product.Col.PRODUCT_NAME, dto.getProductName())
    .where(Product.ID, Op.EQUAL, dto.getId())
    .optimisticLock(Product.Col.VERSION, dto.getVersion())
    .execute();
// UPDATE "product" SET "product_name" = ?, "version" = "version" + 1
//   WHERE "id" = ? AND "version" = ?
// 0 sətir -> OptimisticLockException (başqası artıq dəyişib və ya silib)
```

Ayrıca `version` sütunu yoxdursa, mövcud dəyişmə tarixini token kimi istifadə edin:

```java
MyBatisUpdate.table(CashFlow.TABLE_NAME)
    .set(CashFlow.Col.MODIFICATION_BY, userId)
    .where(CashFlow.ID, Op.EQUAL, dto.getId())
    .optimisticLock(CashFlow.Col.MODIFICATION_DATE, dto.getModificationDate(), nowAsLong())
    .execute();
// SET ..., "modification_date" = :yeni WHERE "id" = ? AND "modification_date" = :köhnə
```

Qaydalar:

- Heç bir sətir yenilənməsə `OptimisticLockException` (`getTable()`, `getVersionColumn()`, `getExpectedVersion()`).
  Bu həm "başqası dəyişib", həm də "sətir silinib" deməkdir; istifadəçi məlumatı yenidən oxumalıdır.
- Gözlənilən version `null`-dırsa, digər WHERE dəyərləri kimi `InvalidQueryException`.
- Ən azı bir başqa `where(...)` (adətən id) məcburidir; tək version şərti ilə UPDATE qurulmur.
- Version sütunu `set(...)` / `setAll(...)`-dan avtomatik çıxarılır, onu kitabxana idarə edir.
- Insert-də version-un başlanğıc dəyərini (0) özünüz verin və ya DB default-u (`DEFAULT 0`) istifadə edin.
- Tarix token-i kimi istifadə edəndə dəqiqlik vacibdir: saniyə dəqiqliyində eyni saniyədə iki dəyişiklik toqquşmanı gizlədə bilər. Ədədi version daha etibarlıdır.

## 15. DTO-ya çevirmə: executeAs və executeOne

Nəticəni `Map` əvəzinə birbaşa DTO kimi almaq üçün iki yol var. Hər ikisi kitabxananın öz Java kodudur (`DtoMapper`):
MyBatis yalnız sətirləri `Map` kimi qaytarır, DTO-ya çevirməni MyBatis yox, kitabxana edir.

| Metod | Necə çevirir | Qaytarır |
|---|---|---|
| `executeAs(row -> new Dto(...))` | **Sizin funksiyanız** (əsas yol): hər sətir `Row` kimi verilir | `List<T>` |
| `executeAs(Dto.class)` | Avtomatik: sütun adı → sahə adı | `List<T>` |
| `executeOne(row -> ...)` / `executeOne(Dto.class)` | Eyni, tək sətir üçün | `Optional<T>` |
| `execute().mapTo(fn)` / `execute().mapTo(Dto.class)` | Eyni, say ilə birlikdə | `SelectResult<T>` |

Hamısının `SqlSession` qəbul edən forması da var: `executeAs(sqlSession, Dto.class)`.

### Funksiya ilə (executeAs)

Funksiya hər sətri `Row` kimi alır. `Row` adi `Map`-dir (açarlar camelCase), üstəlik tipli getter-ləri var.
Getter dəyəri lazım olan tipə çevirir: DB `numeric` qaytarsa da `getLong` `Long` verir.

```java
List<CashFlowDto> list = MyBatisQuery.from(CashFlow.TABLE_NAME)
    .select(CashFlow.ID, CashFlow.TOTAL_PRICE, CashFlow.OPERATION_DATE, CashItem.NAME)
    .leftJoin(CashItem.TABLE_NAME, CashFlow.FK_CASH_ITEM_ID, CashItem.ID).done()
    .filter(CashFlow.STATUS, Op.EQUAL, "A")
    .executeAs(row -> new CashFlowDto(
        row.getString("id"),
        row.getBigDecimal("totalPrice"),
        row.getLong("operationDate"),
        row.getString("name")));

// method reference da olar
List<CashFlowDto> list = query.executeAs(CashFlowDto::fromRow);
```

| `Row` metodu | Qaytarır |
|---|---|
| `getString`, `getInteger`, `getLong`, `getDouble`, `getBigDecimal`, `getBoolean` | Çevrilmiş dəyər və ya `null` |
| `getLocalDate`, `getLocalDateTime` | `Timestamp` / `Date` / `OffsetDateTime`-dan çevrilmiş |
| `get(key, Type.class)` | İstənilən dəstəklənən tip (enum, `UUID`, `Instant`, `OffsetDateTime` ...) |
| `as(Dto.class)` | Bütün sətri DTO-ya (aşağıdakı avtomatik qaydalarla) |
| `get(key)` | `Map.get`, dəyər olduğu kimi |

Açar camelCase və ya snake_case yazıla bilər: `row.getLong("fk_item_id")` = `row.getLong("fkItemId")`.
Sütun yoxdursa və ya NULL-dırsa `null` qaytarılır.

### Sinif ilə (executeAs)

```java
List<CashFlowDto> list = query.executeAs(CashFlowDto.class);

// bir sütunlu sorğu: skalyar tip
List<String> ids = MyBatisQuery.from(CashFlow.TABLE_NAME).select(CashFlow.ID).executeAs(String.class);
Optional<Long> count = MyBatisQuery.from(CashFlow.TABLE_NAME)
    .agg(Agg.COUNT, CashFlow.ID, "cnt").executeOne(Long.class);
```

| DTO növü | Necə qurulur |
|---|---|
| `record` | Kanonik konstruktor ilə. Nəticədə olmayan komponent `null` (primitivdə `0` / `false`) |
| Adi sinif (Lombok `@Data` + `@NoArgsConstructor`) | Parametrsiz konstruktor (private də olar) + sahələr (üst siniflərinki də). `static` / `final` sahələr atlanır |
| Skalyar: `String`, `Long`, `BigDecimal`, `LocalDate`, enum ... | Sətirdə **bir** sütun olmalıdır, onun dəyəri qaytarılır |
| `Map` / `Row` | Sətrin özü |

- **Ad uyğunlaşdırması:** alt xətt və hərf böyüklüyü nəzərə alınmır: `fk_item_id`, `fkItemId`, `FK_ITEM_ID` → `fkItemId` sahəsi.
  Fərqli ad lazımdırsa SELECT-də alias verin: `selectAs(CashItem.NAME, "itemName")`.
- **DTO-da olmayan sütunlar atlanır**, DTO-nun nəticədə olmayan sahələri default dəyərində qalır.
- **Tip çevrilməsi:** ədədlər bir-birinə (`numeric` → `Long`, `Integer`, `Double` ...), mətn → ədəd/enum/`UUID`,
  `Timestamp` → `LocalDateTime` / `LocalDate` / `Instant` / `OffsetDateTime`, `0/1`, `"t"/"f"` → `boolean`.
  Tam tipə çevirəndə kəsr hissə və ya daşma varsa (`1.5` → `Integer`) xəta verilir, dəqiqlik sakitcə itmir.
- **Xəta:** `DtoMappingException` (`IllegalStateException`-dan): parametrsiz konstruktor yoxdur, dəyər çevrilə bilmir
  (mesajda sütun və sahə adı olur), skalyar tipə çox sütunlu sətir. Bu, kod səhvidir, 500-ə uyğundur.
- Sinfin strukturu bir dəfə oxunub yadda saxlanılır; təkrar çağırışlar reflection-u yenidən etmir.

### Tək nəticə (executeOne)

```java
Optional<CashFlowDto> dto = MyBatisQuery.from(CashFlow.TABLE_NAME)
    .filter(CashFlow.ID, Op.EQUAL, id)
    .executeOne(CashFlowDto.class);

CashFlowDto found = dto.orElseThrow(() -> new NotFoundException(id));
```

Sətir yoxdursa `Optional.empty()`. Birdən çox sətir varsa MyBatis-in `TooManyResultsException`-ı (DB-dən ən çox 2 sətir oxunur).

### Say ilə birlikdə (səhifələmə)

`executeAs` COUNT sorğusunu icra etmir. Siyahı + ümumi say lazımdırsa `execute()`-dən sonra çevirin:

```java
SelectResult<CashFlowDto> page = query
    .page(dto.getPageNumber(), dto.getPageSize())
    .withCount()
    .execute()
    .mapTo(CashFlowDto.class);            // və ya .mapTo(row -> ...)

page.getList();         // List<CashFlowDto>
page.getTotalCount();   // withCount() ilə: ümumi say; onsuz: getList().size()
```

## 16. Cursor: böyük nəticəni sətir-sətir oxumaq

`execute()` / `executeAs()` bütün nəticəni yaddaşa yükləyir. Yüz minlərlə sətir (export, hesabat faylı, batch emal) üçün
cursor istifadə edin: sətirlər DB-dən hissə-hissə (hər dəfə 1000) oxunur və **iterasiya zamanı, bir-bir** DTO-ya çevrilir.

| Metod | Qaytarır | Bağlanma |
|---|---|---|
| `forEach(Dto.class, dto -> ...)` | Emal olunan sətir sayı (`long`) | **Avtomatik** (xəta olsa da) |
| `forEach(row -> ..., dto -> ...)` | — | Avtomatik |
| `forEach(row -> ...)` | — | Avtomatik |
| `cursor(Dto.class)` / `cursor(row -> ...)` / `cursor()` | `QueryCursor<T>` | **Siz bağlayırsınız** (try-with-resources) |

Hamısının `SqlSession` qəbul edən forması da var.

```java
// 1. Ən sadə: callback, cursor özü bağlanır
@Transactional(readOnly = true)
public long exportFlows(Writer out) {
    return MyBatisQuery.from(CashFlow.TABLE_NAME)
        .select(CashFlow.ID, CashFlow.TOTAL_PRICE)
        .filter(CashFlow.STATUS, Op.EQUAL, "A")
        .orderBy(CashFlow.ID, "ASC")
        .forEach(row -> new CashFlowDto(row.getString("id"), row.getBigDecimal("totalPrice")),
                 dto -> write(out, dto));
}

// 2. Iterator: try-with-resources məcburidir
@Transactional(readOnly = true)
public void process() {
    try (QueryCursor<CashFlowDto> cursor = query.cursor(CashFlowDto.class)) {
        for (CashFlowDto dto : cursor) {
            handle(dto);
        }
    }
}

// 3. Stream: Stream bağlananda cursor da bağlanır
@Transactional(readOnly = true)
public BigDecimal total() {
    try (Stream<CashFlowDto> stream = query.cursor(CashFlowDto.class).stream()) {
        return stream.map(CashFlowDto::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
```

Qaydalar:

- **Spring-də `@Transactional` məcburidir** (`readOnly = true` kifayətdir). Transaction olmadan `SqlSessionTemplate`
  session-u sorğu bitən kimi bağlayır; buna görə cursor DB-yə getmədən `IllegalStateException` verir.
- **PostgreSQL:** sətirlər hissə-hissə yalnız transaction daxilində (autocommit=false) gəlir; əks halda sürücü bütün nəticəni
  yaddaşa yükləyir. Spring-siz istifadədə `factory.openSession()` (autocommit=false) istifadə edin.
- **Bağlayın.** `cursor(...)` açıq bağlantı/ResultSet saxlayır. `forEach` bunu özü edir; `cursor` üçün try-with-resources.
  `close()`-u təkrar çağırmaq təhlükəsizdir; tam oxunmadan bağlamaq olar.
- **Bir dəfə iterasiya** oluna bilər: ikinci `iterator()` / `stream()` → `IllegalStateException`.
- **Lazy çevirmə:** mapper funksiyası sətir oxunanda çağırılır, bütün nəticə üçün əvvəlcədən yox.
- `filter`, `join`, `orderBy`, `page`, `forUpdate` və s. adi sorğudakı kimi işləyir. `withCount()` nəzərə alınmır.
- Sabit sıra lazımdırsa `orderBy(...)` yazın. `QueryCursor` thread-safe deyil.
- Cursor bağlananda oxunan sətir sayı və müddət loglanır: `[cursor] 830 ms, 250000 rows`.

## 17. Tam nümunə: hesabat servisi

Custom alias, hesablanmış sütunlar, dinamik sıralama və səhifələmə bir yerdə:

```java
@Service
public class WarehouseFlowReportService {

    private static final String T = "t.";    // warehouse_flow
    private static final String T1 = "t1.";  // product
    private static final String W = "w.";    // warehouse

    public Map<String, Object> getWarehouseFlow(WarehouseFlowRequestDto dto) {
        MyBatisQuery query = MyBatisQuery.from(WarehouseFlow.TABLE_NAME, "t")
            .select(
                T + WarehouseFlow.Col.ID,
                T + WarehouseFlow.Col.OPERATION_DATE,
                T + WarehouseFlow.Col.QUANTITY,
                T1 + Product.Col.PRODUCT_NAME,
                W + Warehouse.Col.RESPONSIBLE_PERSON)
            .selectAs("(" + T + WarehouseFlow.Col.AVERAGE_COST + " + " + T + WarehouseFlow.Col.PURCHASE_EXPENSE + ")",
                      "averageCost")
            .leftJoin(Product.TABLE_NAME, "t1")
                .on(T + WarehouseFlow.Col.FK_PRODUCT_ID, T1 + Product.Col.ID)
                .andOn(T1 + Product.Col.STATUS, Op.EQUAL, "A")
                .done()
            .leftJoin(Warehouse.TABLE_NAME, "w", T + WarehouseFlow.Col.FK_WAREHOUSE_ID, W + Warehouse.Col.ID)
                .done();

        applyFilters(query, dto);

        SelectTable result = query
            .orderBy(dto.getOrderByDirection())
            .defaultOrderBy(T + WarehouseFlow.Col.OPERATION_DATE, "DESC")
            .page(dto.getPageNumber(), dto.getPageSize() != null ? dto.getPageSize() : 20)
            .withCount()
            .execute();

        return Map.of("flowList", result.getList(), "rowCount", result.getTotalCount());
    }

    private void applyFilters(MyBatisQuery query, WarehouseFlowRequestDto dto) {
        query.filter(T + WarehouseFlow.Col.STATUS, Op.EQUAL, "A")
             .filter(T + WarehouseFlow.Col.ACTION_TYPE, Op.EQUAL, dto.getActionType())
             .filter(T + WarehouseFlow.Col.FK_PRODUCT_ID, Op.IN, dto.getFkProductId())
             .filter(T1 + Product.Col.FK_PRODUCT_GROUP_ID, Op.IN, dto.getFkProductGroupId())
             .filter(W + Warehouse.Col.RESPONSIBLE_PERSON, Op.IN, dto.getResponsiblePerson());
    }
}
```

Eyni hesabatın siyahı və cəm sorğusu (alias-sız) üçün: `cheweek_my_batis` layihəsindəki `CashFlowReportService`.

## 18. Diqqət ediləcək məqamlar

| Mövzu | Nə bilməli | Tövsiyə |
|---|---|---|
| Sütun adları və ifadələr | `select`, `filter`-in sütunu, `groupBy`, `selectAs` ifadəsi və s. SQL-ə olduğu kimi yazılır | Frontend məlumatından qurmayın; sıralama üçün `orderBy(List)` |
| Paralel sorğular | Hər `from(...)` / `into(...)` / `table(...)` öz siyahı və map-ləri olan yeni obyekt yaradır; kitabxanada paylaşılan dəyişən vəziyyət yoxdur. Spring-in `SqlSessionTemplate`-i thread-safe-dir | Qurucunu (`MyBatisQuery`, `MyBatisInsert`, `MyBatisUpdate`) metod daxilində yaradın; servisin sahəsində (field) və ya `static` saxlamayın, threadlər arasında ötürməyin |
| `globalFilter(Map)` | Açarlar sütun adı kimi SQL-ə yazılır | Frontend-dən gələn Map-i birbaşa ötürməyin |
| `caseWhen`, `coalesce`, `concat` dəyərləri | Parametr deyil, escape olunmuş literal kimi yazılır | Təhlükəsizdir, amma SQL logda və plan keşində dəyər görünür; dəyişən dəyər üçün `filter` istifadə edin |
| `orFilter` | Qrupun bir şərti boş dəyər səbəbindən atlanarsa, qalan şərt tək tətbiq olunur | Axtarış qruplarında hamısına eyni dəyəri verin |
| Generator | Sxem adı `TABLE_NAME`-ə daxil deyil (`backlog.user` → `user`) | Lazım olduqda sxemi əl ilə yazın |
| `cursor(...)` | Açıq bağlantı saxlayır; Spring-də transaction-sız işləmir | `forEach(...)` və ya try-with-resources; metodu `@Transactional(readOnly = true)` edin |
| `executeAs(Dto.class)` | Ada görə uyğunlaşdırır; sütun adı sahə adından fərqlidirsə sahə boş qalır (xəta yoxdur) | SELECT-də alias verin və ya `executeAs(row -> ...)` yazın |
