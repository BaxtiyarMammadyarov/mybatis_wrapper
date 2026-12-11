# MyBatis Fluent Query Builder

**Azərbaycanca | English**

MyBatis Fluent Query Builder, Java-da dinamik SQL sorğuları yazmaq üçün zəncirvari (fluent) API təmin edən güclü bir kitabxanadır.

## Haqqında

Bu layihə MyBatis framework-ünü istifadə edərək SQL sorğuları qurmaq prosesini sadələşdirir. Zəncirvari API sayəsində kod oxunması və yazılması daha asandır.

### Əsas Xüsusiyyətlər

- **Fluent API**: Zəncirvari metod çağırışları ilə intuitiv sorğu qurma
- **JOIN Dəstəyi**: INNER, LEFT, RIGHT, FULL OUTER JOIN əməliyyatları
- **Dinamik SQL**: Parametrləşdirilmiş SQL sorğuları
- **Aggregations**: SUM, AVG, COUNT, MAX, MIN funksiyaları
- **Pagination**: Səhifələr halında nəticə almaq
- **Filtering**: Mürəkkəb WHERE şərtləri
- **GROUP BY & HAVING**: Qruplandırma və şərtlərdən sonra filtrasiya
- **ORDER BY**: Nəticələrin sıralanması
- **SELECT İlə Hesablamalar**: Computed columns, CONCAT, COALESCE və s.

### Paket Strukturu

```
az.mbm.wapper
├── core/
│   ├── MyBatisQuery.java       (Əsas query builder)
│   └── SelectTable.java         (Nəticə konteyner)
├── model/
│   ├── Op.java                  (SQL operatorları)
│   ├── Agg.java                 (Aggregation funksiyaları)
│   └── MathOp.java              (Riyazi operatorları)
├── query/
│   └── QueryContext.java        (Sorğu konteksti AST)
├── provider/
│   └── DynamicSqlProvider.java  (SQL builder)
├── mapper/
│   └── GenericMyBatisMapper.java (MyBatis mapper)
└── config/
    └── MyBatisConfiguration.java (Konfiqrasyon utility)
```

## Qurulma

### Gradle

```gradle
dependencies {
    implementation 'org.apache.ibatis:ibatis-core:3.5.9'
    implementation 'org.slf4j:slf4j-api:2.0.5'
    
    // Test dependencies
    testImplementation 'junit:junit:4.13.2'
    testImplementation 'org.h2database:h2:2.1.214'
}
```

### Maven

```xml
<dependency>
    <groupId>org.apache.ibatis</groupId>
    <artifactId>ibatis-core</artifactId>
    <version>3.5.9</version>
</dependency>
```

## Sadə İstifadə Nümunəsi

```java
import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.model.Op;

// Sadə SELECT sorğu
MyBatisQuery query = MyBatisQuery.from("users", "u")
    .select("u.id", "u.username", "u.email")
    .filter("u.status", Op.EQUAL, "ACTIVE");

QueryContext context = query.getContext();
```

## Model Generator: tip xəritəsi

`generateModels` taskında DB tipinin hansı Java tipinə çevriləcəyini özünüz seçə bilərsiniz.

```groovy
task generateModels(type: JavaExec) {
    classpath = configurations.runtimeClasspath
    mainClass = 'az.mbm.wapper.generator.GeneratorMain'
    args = [
        'url=jdbc:postgresql://localhost:5432/mydb',
        'username=user',
        'password=pass',
        'package=com.example.model',
        'path=' + projectDir.absolutePath + '/src/main/java',
        'schemas=public',

        // DB tipi -> Java tipi
        'typeMapping=numeric:Long,timestamptz:OffsetDateTime',

        // Konkret sütun -> Java tipi (typeMapping-dən üstündür)
        'columnTypeMapping=cash_flow.total_price:BigDecimal'
    ]
}
```

- **Format:** `dbTip:JavaTip`, bir neçəsi vergüllə ayrılır. Böyük/kiçik hərf fərqi yoxdur.
- **DB tip adları (Postgres):** `numeric`, `int8`, `int4`, `int2`, `float8`, `varchar`, `text`, `bool`, `date`, `timestamp`, `timestamptz`, `uuid`, `jsonb` ...
- **Java tipi:** qısa ad (`Long`, `Integer`, `BigDecimal`, `LocalDate`, `LocalDateTime`, `OffsetDateTime`, `UUID`, `String` ...) və ya tam ad (`com.example.Money`).
- **Prioritet:** `columnTypeMapping` → `typeMapping` → standart çevirmə.
- **Standart çevirmə:** `numeric`/`decimal` → `BigDecimal`, `int8` → `Long`, `int4` → `Integer`, `float8` → `Double`, `varchar`/`text` → `String`, `date` → `LocalDate`, `timestamp` → `LocalDateTime`, `bool` → `Boolean`.

Kodla istifadə:

```java
new ModelGenerator()
    .jdbcUrl(url).credentials(user, pass)
    .targetPackage("com.example.model").targetPath("src/main/java")
    .schemas("public")
    .typeMapping("numeric", "Long")
    .columnTypeMapping("cash_flow.total_price", "BigDecimal")
    .generate();
```

## Lisenziya

Apache License 2.0

## Tərtibçi

MyBatis Fluent Query Builder - 2024

## Dəstək

Problemlər və fikirləriniz üçün GitHub issue-ları qeyd etmələri xahiş olunur.
