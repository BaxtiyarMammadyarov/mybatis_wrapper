# MyBatis Fluent Query Builder - İstifadə Nümunələri

Burada 15+ praktik nümunə göstərilir.

## 1. Sadə SELECT Sorğu

```java
import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.model.Op;

MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username", "u.email");

QueryContext context = query.getContext();
String sql = DynamicSqlProvider.buildSelectSql(
    Map.of("query", context, "params", new HashMap<>(context.getParameters())));
// SELECT u.id, u.username, u.email FROM users u
```

## 2. WHERE İlə Filtrasiya

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .filter("u.status", Op.EQUAL, "ACTIVE")
    .filter("u.country", Op.EQUAL, "AZE");

// SELECT u.id, u.username FROM users u 
// WHERE u.status = #{params.p0} AND u.country = #{params.p1}
```

## 3. Tərəqqi Edilmiş Müqayisələr

```java
MyBatisQuery query = MyBatisQuery.from("orders", "o")
    .select("o.id", "o.total_price")
    .filter("o.total_price", Op.GREATER_THAN, 100)
    .filter("o.created_at", Op.LESS_THAN, "2024-12-31");

// SELECT o.id, o.total_price FROM orders o
// WHERE o.total_price > #{params.p0} AND o.created_at < #{params.p1}
```

## 4. IN Operatoru

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .filter("u.status", Op.IN, "(1, 2, 3)");

// SELECT u.id, u.username FROM users u
// WHERE u.status IN (1, 2, 3)
```

## 5. LIKE Operatoru

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .filter("u.username", Op.LIKE, "%john%");

// SELECT u.id, u.username FROM users u
// WHERE u.username LIKE #{params.p0}
```

## 6. NULL Yoxlamalar

```java
MyBatisQuery query = MyBatisQuery.from("orders", "o")
    .select("o.id", "o.user_id")
    .filter("o.deleted_at", Op.IS_NULL, null)
    .filter("o.pay_date", Op.IS_NOT_NULL, null);

// SELECT o.id, o.user_id FROM orders o
// WHERE o.deleted_at IS NULL AND o.pay_date IS NOT NULL
```

## 7. DISTINCT

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.status", "u.country")
    .distinct();

// SELECT DISTINCT u.status, u.country FROM users u
```

## 8. INNER JOIN

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username", "r.name")
    .innerJoin("roles", "r")
        .on("u.role_id", "r.id")
        .done();

// SELECT u.id, u.username, r.name FROM users u
// INNER JOIN roles r ON u.role_id = r.id
```

## 9. Multiple Joins

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username", "r.name", "d.dept_name")
    .leftJoin("roles", "r")
        .on("u.role_id", "r.id")
        .done()
    .innerJoin("departments", "d")
        .on("u.dept_id", "d.id")
        .done();

// SELECT u.id, u.username, r.name, d.dept_name FROM users u
// LEFT JOIN roles r ON u.role_id = r.id
// INNER JOIN departments d ON u.dept_id = d.id
```

## 10. Join İlə Şərtlər

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .leftJoin("orders", "o")
        .on("u.id", "o.user_id")
        .andOn("o.status", Op.EQUAL, "COMPLETED")
        .andOnIsNotNull("o.pay_date")
        .done();

// SELECT u.id, u.username FROM users u
// LEFT JOIN orders o ON u.id = o.user_id AND o.status = 'COMPLETED' 
//                        AND o.pay_date IS NOT NULL
```

## 11. GROUP BY

```java
MyBatisQuery query = MyBatisQuery.from("orders", "o")
    .select("o.user_id", "COUNT(o.id)")
    .groupBy("o.user_id");

// SELECT o.user_id, COUNT(o.id) FROM orders o
// GROUP BY o.user_id
```

## 12. SUM Aggregation

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .leftJoin("orders", "o")
        .on("u.id", "o.user_id")
        .done()
    .groupBy("u.id", "u.username")
    .agg(Agg.SUM, "o.total_price", "totalRevenue", 2, "DESC");

// SELECT u.id, u.username, SUM(o.total_price) AS totalRevenue FROM users u
// LEFT JOIN orders o ON u.id = o.user_id
// GROUP BY u.id, u.username
```

## 13. HAVING Şərti

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .leftJoin("orders", "o")
        .on("u.id", "o.user_id")
        .done()
    .groupBy("u.id", "u.username")
    .agg(Agg.SUM, "o.total_price", "totalRevenue")
    .havingFilter("totalRevenue", Op.GREATER_THAN, 500);

// SELECT u.id, u.username, SUM(o.total_price) AS totalRevenue FROM users u
// LEFT JOIN orders o ON u.id = o.user_id
// GROUP BY u.id, u.username
// HAVING totalRevenue > #{params.p1}
```

## 14. ORDER BY

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username", "u.created_at")
    .orderBy("u.created_at", "DESC")
    .orderBy("u.username", "ASC");

// SELECT u.id, u.username, u.created_at FROM users u
// ORDER BY u.created_at DESC, u.username ASC
```

## 15. Pagination

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .orderBy("u.id", "ASC")
    .page(0, 10);  // 1-ci səhifə, 10 sətir

// SELECT u.id, u.username FROM users u
// ORDER BY u.id ASC
// LIMIT #{params.p0} OFFSET #{params.p1}
```

## 16. SELECT AS İlə Alias

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id")
    .selectAs("u.username", "name")
    .selectAs("u.email", "emailAddress");

// SELECT u.id, u.username AS name, u.email AS emailAddress FROM users u
```

## 17. CONCAT Funksiyası

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id")
    .concat("fullName", " ", "u.first_name", "u.last_name");

// SELECT u.id, CONCAT(u.first_name, ' ', u.last_name) AS fullName FROM users u
```

## 18. COALESCE Funksiyası

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id")
    .coalesce("displayName", "Guest", "u.username", "u.email");

// SELECT u.id, COALESCE(u.username, u.email, 'Guest') AS displayName FROM users u
```

## 19. Hesablanmış Sütunlar

```java
MyBatisQuery query = MyBatisQuery.from("orders", "o")
    .select("o.id")
    .computedColumn("totalAmount", "o", MathOp.MULTIPLY, "price", "o", "qty");

// SELECT o.id, (o.price * o.qty) AS totalAmount FROM orders o
```

## 20. WithCount İle Toplam Sayı

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .page(0, 10)
    .withCount();

// İcra zamanı həm nəticə sırası həm də toplam sayı qaytarılacaq
```

## 21. Global Filter

```java
Map<String, Object> filters = new HashMap<>();
filters.put("u.status", "ACTIVE");
filters.put("u.country", "AZE");

MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .globalFilter(filters);

// SELECT u.id, u.username FROM users u
// WHERE u.status = #{params.p0} AND u.country = #{params.p1}
```

## 22. Execution ilə Nəticə

```java
SqlSessionFactory sqlSessionFactory = MyBatisConfiguration.buildTestSqlSessionFactory();

try (SqlSession session = sqlSessionFactory.openSession()) {
    MyBatisQuery query = MyBatisQuery.from("users", "u")
        .select("u.id", "u.username")
        .filter("u.status", Op.EQUAL, "ACTIVE");
    
    SelectTable result = query.execute(session);
    
    List<Map<String, Object>> rows = result.getList();
    Integer totalCount = result.getTotalCount();
    
    rows.forEach(row -> {
        System.out.println("ID: " + row.get("id"));
        System.out.println("Username: " + row.get("username"));
    });
}
```

## 23. CASE WHEN

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .caseWhen("u.status", Op.EQUAL, "ACTIVE", "Fəal", "Qeyri-fəal", "statusDisplay");

// SELECT u.id, u.username, 
// CASE WHEN u.status = 'ACTIVE' THEN 'Fəal' ELSE 'Qeyri-fəal' END AS statusDisplay
// FROM users u
```

## 24. Multiple Aggregates

```java
MyBatisQuery query = MyBatisQuery.from("orders", "o")
    .select("o.user_id")
    .groupBy("o.user_id")
    .agg(Agg.SUM, "o.total_price", "totalRevenue")
    .agg(Agg.AVG, "o.total_price", "avgPrice")
    .agg(Agg.COUNT, "o.id", "orderCount");

// SELECT o.user_id, 
//        SUM(o.total_price) AS totalRevenue,
//        AVG(o.total_price) AS avgPrice,
//        COUNT(o.id) AS orderCount
// FROM orders o
// GROUP BY o.user_id
```

## 25. Complex Sorğu - Hamısını Birləşdirən Nümunə

```java
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .leftJoin("orders", "o")
        .on("u.id", "o.user_id")
        .andOn("o.status", Op.EQUAL, "COMPLETED")
        .done()
    .innerJoin("roles", "r")
        .on("u.role_id", "r.id")
        .done()
    .filter("u.status", Op.EQUAL, "ACTIVE")
    .filter("u.created_at", Op.GREATER_THAN, "2024-01-01")
    .groupBy("u.id", "u.username", "r.name")
    .agg(Agg.SUM, "o.total_price", "totalRevenue")
    .agg(Agg.COUNT, "o.id", "orderCount")
    .havingFilter("totalRevenue", Op.GREATER_THAN, 1000)
    .orderBy("totalRevenue", "DESC")
    .page(0, 20)
    .withCount();

// Tamamlanmış, mürəkkəb sorğu:
// SELECT u.id, u.username, r.name, 
//        SUM(o.total_price) AS totalRevenue,
//        COUNT(o.id) AS orderCount
// FROM users u
// LEFT JOIN orders o ON u.id = o.user_id AND o.status = 'COMPLETED'
// INNER JOIN roles r ON u.role_id = r.id
// WHERE u.status = 'ACTIVE' AND u.created_at > '2024-01-01'
// GROUP BY u.id, u.username, r.name
// HAVING totalRevenue > 1000
// ORDER BY totalRevenue DESC
// LIMIT 20 OFFSET 0
```

## İpuçları

1. **Zəncirvari Metod Çağırışları**: Kodu oxunması asandır
2. **Null Filtasiyası**: Null və boş dəyərlər avtomatik atlanır
3. **Parametrləşdirmə**: SQL injeksiyası əleyhinə qoruma
4. **Flexible Queries**: Dinamik şərtlər əlavə edin
5. **Reusable Code**: Query constructor pattern-i istifadə edin

## Xəta Ayıqlanması

```java
// SQL-i görmə
QueryContext context = query.getContext();
String sql = DynamicSqlProvider.buildSelectSql(
    Map.of("query", context, "params", new HashMap<>(context.getParameters())));
System.out.println("Generated SQL: " + sql);

// Parametrləri yoxlama
context.getParameters().forEach((key, value) -> 
    System.out.println(key + " = " + value)
);
```

Bu nümunələr MyBatis Fluent Query Builder-in gücünü göstərir!
