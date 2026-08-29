# MyBatis Fluent Query Builder - Sürətli Referensə

Bir səhifəli API cheat sheet.

---

## ⚡ Sürətli Başlama

```java
// 1. SqlSession inject et
@Autowired
private SqlSession sqlSession;

// 2. Query qurun
SelectTable result = MyBatisQuery
    .from("table_name", "alias")
    .select("alias.id", "alias.name")
    .filter("alias.id", Op.EQUAL, 5)
    .execute(sqlSession);

// 3. Nəticələri istifadə edin
List<Map<String, Object>> rows = result.getRows();
```

---

## 🔧 Əsas Methods

| Method | Parametr | Məqsəd |
|--------|----------|--------|
| `from(table, alias)` | String, String | Cədvəldən başla |
| `select(columns...)` | String... | Sütunları seç |
| `filter(col, op, value)` | String, Op, Object | WHERE şərti |
| `leftJoin(table, alias, key1, key2)` | 4x String | LEFT JOIN |
| `innerJoin(table, alias, key1, key2)` | 4x String | INNER JOIN |
| `groupBy(columns...)` | String... | GROUP BY |
| `agg(col, func, alias)` | String, Agg, String | Aggregation |
| `orderBy(col, dir)` | String, String | ORDER BY (ASC/DESC) |
| `page(num, size)` | int, int | PAGINATION |
| `withCount()` | - | Total sayını al |
| `execute(session)` | SqlSession | Çalıştır |

---

## 📝 Nümünələr

### Basit SELECT
```java
MyBatisQuery.from("users", "u")
    .select("u.id", "u.name")
    .orderBy("u.name", "ASC")
    .execute(sqlSession);
```

### WHERE Şərti
```java
MyBatisQuery.from("users", "u")
    .select("u.id", "u.name", "u.email")
    .filter("u.id", Op.EQUAL, 5)
    .filter("u.name", Op.LIKE, "%John%")
    .execute(sqlSession);
```

### JOIN
```java
MyBatisQuery.from("employees", "e")
    .select("e.name", "c.name as company")
    .leftJoin("companies", "c", "e.company_id", "c.id")
    .execute(sqlSession);
```

### GROUP BY
```java
MyBatisQuery.from("orders", "o")
    .select("o.customer_id", "c.name")
    .leftJoin("customers", "c", "o.customer_id", "c.id")
    .groupBy("o.customer_id", "c.name")
    .agg("o.id", Agg.COUNT, "order_count")
    .execute(sqlSession);
```

### PAGINATION
```java
MyBatisQuery.from("products", "p")
    .select("p.id", "p.name", "p.price")
    .page(2, 50)      // Page 2, 50 items/page
    .withCount()      // Total sayı
    .execute(sqlSession);

// Nəticə
SelectTable result = ...;
List<Map<String, Object>> page = result.getRows();
Long totalCount = result.getTotalCount();
```

---

## 🔍 Operation Types (Op)

```
EQUAL             =
NOT_EQUAL         !=
LIKE              LIKE
NOT_LIKE          NOT LIKE
IN                IN (...)
NOT_IN            NOT IN (...)
GREATER_THAN      >
LESS_THAN         <
GREATER_EQUAL     >=
LESS_EQUAL        <=
BETWEEN           BETWEEN x AND y
IS_NULL           IS NULL
IS_NOT_NULL       IS NOT NULL
```

---

## 📊 Aggregation Functions (Agg)

```
SUM               SUM()
AVG               AVG()
COUNT             COUNT()
MAX               MAX()
MIN               MIN()
```

---

## 📤 SelectTable - Nəticə Holder

```java
SelectTable result = query.execute(sqlSession);

// Cərgələri al
List<Map<String, Object>> rows = result.getRows();

// Total sayı (əgər withCount() çağrılmışsa)
Long total = result.getTotalCount();

// İterate et
for (Map<String, Object> row : rows) {
    Long id = ((Number) row.get("id")).longValue();
    String name = (String) row.get("name");
}
```

---

## 🔗 Zəncirvari API

Hamısı zəncirvari:

```java
MyBatisQuery.from("t", "t")
    .select("t.id")           // MyBatisQuery qaytarır
    .filter("t.id", Op.EQUAL, 5)  // MyBatisQuery qaytarır
    .orderBy("t.id", "ASC")   // MyBatisQuery qaytarır
    .execute(sqlSession);     // SelectTable qaytarır
```

---

## 💾 Service Template

```java
@Service
public class MyService {
    
    @Autowired
    private SqlSession sqlSession;
    
    public List<Map<String, Object>> getAll() {
        SelectTable result = MyBatisQuery
            .from("table", "t")
            .select("t.id", "t.name")
            .execute(sqlSession);
        return result.getRows();
    }
    
    public Map<String, Object> getById(Long id) {
        SelectTable result = MyBatisQuery
            .from("table", "t")
            .select("t.id", "t.name")
            .filter("t.id", Op.EQUAL, id)
            .execute(sqlSession);
        return result.getRows().isEmpty() ? null : result.getRows().get(0);
    }
}
```

---

## 🎯 Tips

- ✅ Əl ilə result mapping yazma - Stream ilə çevir
- ✅ Complex queries - Subqueries yazan zaman test et
- ✅ Null checks - Optional istifadə et
- ✅ Performance - PAGINATION istifadə et

---

## ❌ Etməmə Lazım Gələnlər

- ❌ XML mapper faylları
- ❌ @Select annotations
- ❌ Manual JDBC
- ❌ SQL concatenation
- ❌ CREATE/UPDATE/DELETE (read-only)

---

**Başla! Kodlama zamanı bu səhifəyə qayıt!** 🚀
