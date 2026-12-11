# MyBatis Fluent Query Builder - Layihə İndeksi

## Layihənin Qısa Xülasəsi

Bu layihə MyBatis framework üçün güclü bir Fluent Query Builder kitabxanasıdır. Package `az.mbm.wapper` ilə tamamilə yenidən yaradılmışdır.

## Faylların Yerləşdiyi Yerlər

Bütün fayllar `/tmp/mybatis_gradle/` direktoriyasında yerləşir.

### Əsas Java Qaynaq Kodları (src/main/java/az/mbm/wapper/)

| Faylı | Məqsədi |
|------|--------|
| `core/MyBatisQuery.java` | Zəncirvari API ilə sorğu qurma (Fluent Builder) |
| `core/SelectTable.java` | Sorğu nəticələrinin konteyner strukturu |
| `model/Op.java` | SQL operatorları (EQUAL, LIKE, IN, vs.) |
| `model/Agg.java` | Aggregation funksiyaları (SUM, AVG, COUNT, MAX, MIN) |
| `model/MathOp.java` | Riyazi operatorları (+, -, *, /) |
| `query/QueryContext.java` | SQL sorğusunun AST (Abstract Syntax Tree) modeli |
| `provider/DynamicSqlProvider.java` | QueryContext-dən SQL stringi generasiyası |
| `mapper/GenericMyBatisMapper.java` | MyBatis mapper interface (@SelectProvider ilə) |
| `config/MyBatisConfiguration.java` | SqlSessionFactory qurulması utility-si |

### Test Kodları (src/test/java/az/mbm/wapper/)

| Faylı | Məqsədi |
|------|--------|
| `tests/MyBatisQueryBuilderTest.java` | 14+ unit test (H2 in-memory database ilə) |

### Gradle Konfigurasyonu

| Faylı | Məqsədi |
|------|--------|
| `build.gradle` | Gradle build konfiqurasyonu (asılılıqlar, plugins, tasks) |
| `settings.gradle` | Gradle project settings |
| `gradle.properties` | Gradle property-ləri (JVM args, parallelism, cache) |

### Dokumentasiya Faylları

| Faylı | Məqsədi |
|------|--------|
| `README.md` | Azərbaycanca layihə müqəddimə və xüsusiyyətlər |
| `SETUP_GUIDE.md` | Qurulma dörd addım (IDE-nin seçilməsi, konfiqrasiyası, vb.) |
| `GRADLE_GUIDE.md` | Gradle əsasları, əmrləri, konfigurasyonu (dərin məlumat) |
| `USAGE_EXAMPLES.md` | 25+ praktik kod nümunəsi |
| `PROJECT_STRUCTURE.md` | Layihə strukturu və paket izahı |
| `INDEX.md` | Bu faylı (layihə indeksi) |

### Xüsusi Fayllar

| Faylı | Məqsədi |
|------|--------|
| `LICENSE` | Apache License 2.0 lisenziya metni |
| `.gitignore` | Git üçün ignore kuralları |

## Paket Strukturu (Package az.mbm.wapper)

```
az.mbm.wapper
├── core/         (Sorğu qurucusu)
│   ├── MyBatisQuery
│   └── SelectTable
├── model/        (Enums)
│   ├── Op
│   ├── Agg
│   └── MathOp
├── query/        (Context AST)
│   └── QueryContext
│       ├── JoinClause
│       ├── OnCondition
│       ├── FilterClause
│       ├── AggregateColumn
│       └── OrderByColumn
├── provider/     (SQL Generator)
│   └── DynamicSqlProvider
├── mapper/       (MyBatis Interface)
│   └── GenericMyBatisMapper
└── config/       (Configuration)
    └── MyBatisConfiguration
```

## Əsas Xüsusiyyətlər

### SELECT Xüsusiyyətləri
- Standart SELECT
- Alias ilə SELECT (AS)
- ROUND ilə rounding
- CONCAT (string birləşdirmə)
- COALESCE (default dəyər)
- CASE WHEN (şərtli seçim)
- Computed columns (hesablanmış sütunlar)
- DISTINCT

### JOIN Xüsusiyyətləri
- INNER JOIN
- LEFT JOIN
- RIGHT JOIN
- FULL OUTER JOIN
- Multiple ON conditions
- NULL checks (IS NULL, IS NOT NULL)

### WHERE/FILTERING
- Standart filter
- OR filter
- Global filter (bütöv map)
- NULL/NOT NULL yoxlamaları
- IN/NOT IN

### GROUP BY & AGGREGATION
- GROUP BY
- SUM, AVG, COUNT, MAX, MIN
- HAVING şərtləri
- Rounding ilə aggregation

### ORDER BY & PAGINATION
- ORDER BY (ASC/DESC)
- Pagination (LIMIT/OFFSET)
- Page-based results
- Total count support

## Asılılıqlar

```gradle
org.apache.ibatis:ibatis-core:3.5.9      // MyBatis
org.slf4j:slf4j-api:2.0.5                // Logging API
org.slf4j:slf4j-simple:2.0.5             // Logging Implementation
junit:junit:4.13.2                       // Unit Testing
org.h2database:h2:2.1.214                // In-memory Database (Test)
```

## Gradle Əmrləri

```bash
# Layihəni qurma
gradle build

# Testləri çalıştırma
gradle test

# JAR yaratma
gradle jar

# Javadoc yaratma
gradle javadoc

# Maven local repository-yə çıxarma
gradle publish

# Əvvəlki build-i silb yenidən qurma
gradle clean build

# Gradle Wrapper (daha portativ)
./gradlew build
./gradlew test
```

## Başlamaq

### 1. Qurulma
```bash
cd /tmp/mybatis_gradle
gradle build
```

### 2. Testləri Çalıştırma
```bash
gradle test
```

### 3. JAR Yaratma
```bash
gradle jar
# build/libs/mybatis-fluent-builder-1.0.0.jar
```

### 4. İstifadə

```java
import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.model.Op;

// Sorğu yaratma
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .filter("u.status", Op.EQUAL, "ACTIVE")
    .orderBy("u.created_at", "DESC");

// Nəticə əldə etmə
SelectTable result = query.execute(sqlSession);
```

## Dokumentasiya Səviyyəsi

1. **README.md** - Başlanğıc nöqtəsi (Azərbaycanca)
2. **SETUP_GUIDE.md** - Adım-adım qurulma
3. **GRADLE_GUIDE.md** - Gradle ayrıntılarına dərin dalış
4. **USAGE_EXAMPLES.md** - 25+ kod nümunəsi
5. **PROJECT_STRUCTURE.md** - Texniki strukturun izahı
6. **Java Javadoc** - Kodun içində açıklamalar

## Test Oluşturma

Layihə 14+ unit test ilə birlikte gəlir:

- Seçim və filtrasiya testləri
- JOIN testləri (multiple joins, conditions)
- Aggregation ve HAVING testləri
- Pagination testləri
- DISTINCT testləri
- ORDER BY testləri
- CASE WHEN testləri
- Global filter testləri
- NULL value handling testləri

## Sürüm Məlumatları

- **Versiya**: 1.0.0
- **Group**: az.mbm
- **Artifact ID**: mybatis-fluent-builder
- **Java Compatibility**: 11+
- **Gradle**: 7.0+
- **MyBatis**: 3.5.9+

## Lisenziya

Apache License 2.0 - Açıq qaynaq layihə

## Əlavə Qeydlər

- Bütün paketlər `az.mbm.wapper` paketinin altındadır
- Kodu Fluent API ilə yazılmış, oxunması asandır
- Parametrləşdirilmiş SQL sorğuları SQL injection-dan qorunur
- H2 in-memory database ilə sınama mümkündür
- Maven local repository-yə publikasiya etmə qabildir

## Faydalı Linkləri

- [MyBatis Documentation](https://mybatis.org/)
- [Gradle User Guide](https://docs.gradle.org/)
- [Java Best Practices](https://www.oracle.com/java/)

---

**Layihə 2024-də yaradılmışdır.**
