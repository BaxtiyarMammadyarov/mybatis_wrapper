# Qısa Arayış

Təfərrüatlar: [USAGE_GUIDE.md](USAGE_GUIDE.md)

## Şablon

```java
SelectTable r = MyBatisQuery.from(Table.TABLE_NAME)            // və ya from(Table.TABLE_NAME, "t")
    .select(Table.COL_A, Table.COL_B)
    .leftJoin(Other.TABLE_NAME, Table.FK_OTHER_ID, Other.ID).done()
    .filter(Table.STATUS, Op.EQUAL, "A")                       // null/""/boş list -> atlanır
    .groupBy(...).agg(Agg.SUM, Table.AMOUNT, "amount")
    .orderBy(dto.getOrderByDirection())                        // frontend: [{"amount":"desc"}]
    .defaultOrderBy(Table.CREATED_DATE, "DESC")
    .page(dto.getPageNumber(), dto.getPageSize())              // 0-dan
    .withCount()
    .execute();

r.getList();        // List<Map<String,Object>>, açarlar camelCase
r.getTotalCount();  // withCount() ilə
```

## Sütun sabitləri

| Yazılış | Dəyər | Nə vaxt |
|---|---|---|
| `CashFlow.ID` | `"cash_flow.id"` | Alias-sız; alias verilibsə avtomatik `t.id` olur |
| `"t." + CashFlow.Col.ID` | `"t.id"` | Custom alias, self-join |
| `MyBatisQuery.col("t2", CashFlow.ID)` | `"t2.id"` | Self-join-də ikinci alias |

## SELECT

| Metod | Nəticə |
|---|---|
| `select(a, b)` | `a, b` (boşdursa `*`) |
| `select(X + " as some_name")` | açar `someName` |
| `selectAs(expr, "alias")` | `expr AS "alias"` |
| `distinct()` | `SELECT DISTINCT` |
| `selectRound(col, 2, "alias")` | `ROUND(col, 2) AS "alias"` |
| `concat("alias", " ", a, b)` | `CONCAT(a, ' ', b) AS "alias"` |
| `coalesce("alias", "-", a, b)` | `COALESCE(a, b, '-') AS "alias"` |
| `computedColumn("alias", "t", MathOp.MULTIPLY, "price", "t", "qty")` | `(t.price * t.qty) AS "alias"` |
| `caseWhen(col, Op.EQUAL, "A", "Aktiv", "Passiv", "alias")` | `CASE WHEN col = 'A' THEN ... END AS "alias"` |

## JOIN

```java
.leftJoin(T2.TABLE_NAME, T1.FK_ID, T2.ID).done()                     // alias-sız
.leftJoin(T2.TABLE_NAME, "b", "a." + T1.Col.FK_ID, "b." + T2.Col.ID).done()
.leftJoin(T2.TABLE_NAME, "b").on(left, right).andOn(col, Op.EQUAL, "A").andOnIsNotNull(col).done()
```
`innerJoin`, `rightJoin`, `fullJoin` eyni formalardadır. **`.done()` unudulmasın.**

## Op

| Op | SQL | Dəyər |
|---|---|---|
| `EQUAL` / `NOT_EQUAL` | `=` / `!=` | tək |
| `GREATER_THAN` / `GREATER_THAN_OR_EQUAL` | `>` / `>=` | tək |
| `LESS_THAN` / `LESS_THAN_OR_EQUAL` | `<` / `<=` | tək |
| `IN` / `NOT_IN` | `IN (...)` | Collection / massiv / tək |
| `LIKE` / `NOT_LIKE` | `LIKE` | `"%x%"` |
| `IS_NULL` / `IS_NOT_NULL` | `IS NULL` | `filter(col, op)` |
| `BETWEEN` | `BETWEEN ? AND ?` | `List.of(from, to)` və ya `between(col, from, to)` |

```java
.between(col, from, to)                       // biri null -> >= və ya <=
.orFilter("g", a, Op.LIKE, x).orFilter("g", b, Op.LIKE, x)   // ... AND (a LIKE ? OR b LIKE ?)
```

## Aqreqat

```java
.agg(Agg.SUM, col, "alias")                      // SUM(col) AS "alias"
.agg(Agg.SUM, col, "alias", 2, "DESC")           // ROUND(SUM(col), 2) ... ORDER BY "alias" DESC
.havingFilter("SUM(" + col + ")", Op.GREATER_THAN, 100)   // HAVING-də alias yox, ifadə
```
`Agg`: `SUM`, `AVG`, `COUNT`, `MAX`, `MIN`

## Sıralama

| Metod | Qeyd |
|---|---|
| `orderBy(col, "DESC")` | sabit |
| `orderBy("a asc, b desc")` | mətn |
| `orderBy(List<Map<String,String>>)` | frontend; sahə SELECT-dən tapılır, naməlum → `InvalidQueryException` |
| `defaultOrderBy(col, "DESC")` | yalnız başqa sıralama yoxdursa |

## Səhifələmə / say

| Metod | Qeyd |
|---|---|
| `page(n, size)` | `n` 0-dan; `size` null/≤0 → səhifələmə yox |
| `withCount()` | `getTotalCount()` doldurulur |
| `skipCount()` | sayı söndürür |
| `onlyCount()` | yalnız say (`withCount()` ilə) |

## İcra

| Metod | Qeyd |
|---|---|
| `execute()` | default SqlSession (Spring-də avtomatik) |
| `execute(sqlSession)` | öz session-unuz |

## INSERT

```java
MyBatisInsert.into(T.TABLE_NAME).row(model).execute();                     // bütün sahələr
MyBatisInsert.into(T.TABLE_NAME).rows(list).skipNulls().batchSize(500).execute();
MyBatisInsert.into(T.TABLE_NAME).value(T.Col.ID, id).value(T.Col.STATUS, "A").execute();
```
`exclude(cols...)` · `skipNulls()` → null əvəzinə DEFAULT · bir neçə hissə atomik deyil → `@Transactional`

## UPDATE

```java
MyBatisUpdate.table(T.TABLE_NAME)
    .set(T.Col.STATUS, "D")                    // setIfNotNull / setAll(model).exclude(T.Col.ID)
    .where(T.ID, Op.EQUAL, id)                 // null / "" / boş list -> InvalidQueryException
    .whereIsNull(T.Col.DELETED_AT)             // NULL yoxlaması yalnız belə
    .execute();                                // yenilənən sətir sayı
```
WHERE yoxdursa və ya `set` yoxdursa → `InvalidQueryException`; DB-yə heç nə getmir.

## Kilidləmə

```java
// Pessimistic - @Transactional məcburidir
MyBatisQuery.from(T.TABLE_NAME).filter(T.ID, Op.EQUAL, id).forUpdate().execute();
    // forNoKeyUpdate() / forShare() · noWait() · skipLocked() · lockOf("t", "o")
    // JOIN varsa default: yalnız əsas cədvəl (FOR UPDATE OF t)

// Optimistic - 0 sətir -> OptimisticLockException
MyBatisUpdate.table(T.TABLE_NAME).set(...).where(T.ID, Op.EQUAL, id)
    .optimisticLock(T.Col.VERSION, dto.getVersion())                     // version = version + 1
    // .optimisticLock(T.Col.MODIFICATION_DATE, oldValue, newValue)      // öz token-iniz
    .execute();
```

## Konfiqurasiya (application.yaml)

```yaml
mybatis-fluent:
  show-sql: true                # SQL-i INFO ilə logla
logging:
  level:
    az.mbm.wapper.sql: DEBUG    # və ya yalnız DEBUG-da
```

## Generator (build.gradle → generateModels args)

```
'typeMapping=numeric:Long,timestamptz:OffsetDateTime'
'columnTypeMapping=cash_flow.total_price:BigDecimal'
```
Təfərrüat: [MODEL_GENERATOR.md](MODEL_GENERATOR.md)

## Yadda saxla

- Sütun adları və ifadələr SQL-ə birbaşa yazılır; frontend məlumatından qurmayın. Dəyərlər isə həmişə parametrdir.
- `bigint` tarix sütunları (`yyyyMMddHHmmss`) üçün ədəd göndərin, `LocalDate` yox.
- Kitabxananın metodları alias-ı dırnaqla yazır; `select("x AS camelCase")` isə kiçik hərfə çevrilir, orada snake_case yazın.
- NULL sütunlar nəticə Map-inə düşmür (`call-setters-on-nulls: true` ilə düşür).
