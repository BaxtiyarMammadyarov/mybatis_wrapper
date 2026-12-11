# MyBatis Fluent Query Builder - Layihə Strukturu

## Qeyd Layihəsinin Faylları

Layihə ilk dəfə quruluşu:

```
/tmp/mybatis_gradle/
├── src/
│   ├── main/
│   │   └── java/az/mbm/wapper/
│   │       ├── core/
│   │       │   ├── MyBatisQuery.java           (Əsas query builder - fluent API)
│   │       │   └── SelectTable.java            (Nəticə konteyner)
│   │       ├── model/
│   │       │   ├── Op.java                     (SQL operatorları enum)
│   │       │   ├── Agg.java                    (Aggregation funksiyaları enum)
│   │       │   └── MathOp.java                 (Riyazi operatorları enum)
│   │       ├── query/
│   │       │   └── QueryContext.java           (SQL AST konteksti)
│   │       ├── provider/
│   │       │   └── DynamicSqlProvider.java    (SQL generator)
│   │       ├── mapper/
│   │       │   └── GenericMyBatisMapper.java  (MyBatis mapper interface)
│   │       └── config/
│   │           └── MyBatisConfiguration.java  (Konfiqrasyon utility)
│   └── test/
│       └── java/az/mbm/wapper/
│           └── tests/
│               └── MyBatisQueryBuilderTest.java (Unit testlər)
├── build.gradle                 (Gradle konfiqrasiyası)
├── settings.gradle              (Gradle settings)
├── gradle.properties            (Gradle property-ləri)
├── .gitignore                   (Git ignore faylı)
├── LICENSE                      (Apache License 2.0)
├── README.md                    (Azərbaycanca layihə müqəddimə)
├── SETUP_GUIDE.md               (Qurulma qilavuzu)
├── GRADLE_GUIDE.md              (Gradle əsasları və komandaları)
├── USAGE_EXAMPLES.md            (25+ praktik nümunə)
└── PROJECT_STRUCTURE.md         (Bu faylı)
```

## Paket Yapısı (Package Structure)

### `az.mbm.wapper.core`
- **MyBatisQuery.java**: Əsas query builder sinif, zəncirvari API ilə sorğu qurma
- **SelectTable.java**: Sorğu nəticələrini saxlayan container

### `az.mbm.wapper.model`
- **Op.java**: SQL operatorları (EQUAL, LIKE, IN, vs.)
- **Agg.java**: Aggregation funksiyaları (SUM, AVG, COUNT, vs.)
- **MathOp.java**: Riyazi operatorları (MULTIPLY, DIVIDE, ADD, SUBTRACT)

### `az.mbm.wapper.query`
- **QueryContext.java**: SQL sorğusunun AST (Abstract Syntax Tree) modeli
  - JoinClause: JOIN şərtləri
  - OnCondition: JOIN ON şərtləri
  - FilterClause: WHERE şərtləri
  - AggregateColumn: GROUP BY və aggregation sütunları
  - OrderByColumn: ORDER BY sütunları

### `az.mbm.wapper.provider`
- **DynamicSqlProvider.java**: QueryContext-dən SQL stringi generasiya edir

### `az.mbm.wapper.mapper`
- **GenericMyBatisMapper.java**: MyBatis mapper interface (@SelectProvider ilə)

### `az.mbm.wapper.config`
- **MyBatisConfiguration.java**: SqlSessionFactory qurulması üçün utility

### `az.mbm.wapper.tests`
- **MyBatisQueryBuilderTest.java**: Unit testlər (H2 database ilə)

## Əsas Xüsusiyyətlər

### SELECT Metodları
- `select()`: Sütun seçmə
- `selectAs()`: Alias ilə seçmə
- `selectRound()`: Rounding ilə seçmə
- `concat()`: String concatenation
- `coalesce()`: Default dəyər ilə
- `computedColumn()`: Hesablanmış sütun
- `caseWhen()`: Şərtli seçim
- `distinct()`: Unikum dəyərlər

### JOIN Metodları
- `leftJoin()`: LEFT JOIN
- `innerJoin()`: INNER JOIN
- `rightJoin()`: RIGHT JOIN
- `fullJoin()`: FULL OUTER JOIN
- `on()`, `andOn()`: JOIN şərtləri
- `andOnIsNull()`, `andOnIsNotNull()`: NULL yoxlamaları

### WHERE/FILTER Metodları
- `filter()`: Standart filter
- `orFilter()`: OR filter
- `globalFilter()`: Bir çox filtri əlavə et

### GROUP BY & AGGREGATE
- `groupBy()`: GROUP BY sütunları
- `agg()`: Aggregation funksiyaları (SUM, AVG, COUNT, MAX, MIN)
- `havingFilter()`: HAVING şərti

### ORDER & Pagination
- `orderBy()`: Sıralama
- `page()`: Səhifələmə
- `withCount()`: Toplam sayı daxil et
- `skipCount()`: Sayı hesaplamıyı keç
- `onlyCount()`: Sadəcə sayı hesabla

### Execution
- `execute()`: SqlSession ilə sorğu icra et
- `getContext()`: QueryContext əldə et

## Asılılıqlar (Dependencies)

```
org.apache.ibatis:ibatis-core:3.5.9
org.slf4j:slf4j-api:2.0.5
org.slf4j:slf4j-simple:2.0.5
junit:junit:4.13.2 (test)
org.h2database:h2:2.1.214 (test)
```

## Gradle Əmrləri

```bash
# Layihəni qurma
gradle build

# Testləri çalıştırma
gradle test

# JAR yaratma
gradle jar

# Təmizliklə qurma
gradle clean build

# Javadoc yaratma
gradle javadoc

# Çıxarma (Maven local repo-ya)
gradle publish

# Versiyasını göstərmə
gradle printVersion

# Asılılıqları göstərmə
gradle dependencyList

# Build məlumatı
gradle buildInfo
```

## Gradle Wrapper Əmrləri (Linux/Mac)

```bash
./gradlew build
./gradlew test
./gradlew jar
./gradlew clean build
./gradlew publishToMavenLocal
```

## Dəstəklənən Java Versiyası

- Java 11+
- Gradle 7.0+
- MyBatis 3.5.9+

## Qurulma Addımları

1. Faylları `/tmp/mybatis_gradle/` direktoriyasına kopyalayın
2. `gradle build` çalıştırın
3. `gradle test` ilə testləri yoxlayın
4. `gradle jar` ilə JAR yaradın

## İstifadə Nümunəsi

```java
import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.model.Op;

MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username")
    .filter("u.status", Op.EQUAL, "ACTIVE")
    .orderBy("u.created_at", "DESC")
    .page(0, 10);

SelectTable result = query.execute(sqlSession);
```

## Dokumentasiya Faylları

- **README.md**: Azərbaycanca layihə müqəddimə
- **SETUP_GUIDE.md**: Qurulma təlimatları
- **GRADLE_GUIDE.md**: Gradle ayrıntıları
- **USAGE_EXAMPLES.md**: 25+ praktik nümunə
- **PROJECT_STRUCTURE.md**: Bu faylı (struktur izahı)

## Lisenziya

Apache License 2.0 - Açıq qaynaq layihə

## Qısa İşarələr

- Fluent API sayəsində kodu yazma sadə və oxunması da asandır
- Parametrləşdirmə SQL injeksiyasına qarşı qoruma təmin edir
- Dinamik sorğular yazılışı asanlaşdırılmışdır
- H2 veya hər hansı JDBC driver ilə sınana bilinir
