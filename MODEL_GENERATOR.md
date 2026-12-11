# Model Generator

Verilənlər bazasındakı cədvəllərdən Java model sinifləri yaradır: cədvəl adı, sütun sabitləri, sahələr, getter və setter-lər.

## Gradle task

İstifadəçi layihəsinin `build.gradle`-ında:

```groovy
task generateModels(type: JavaExec) {
    description = 'Generate model classes from database'
    classpath = configurations.runtimeClasspath          // kitabxana + JDBC sürücüsü
    mainClass = 'az.mbm.wapper.generator.GeneratorMain'

    args = [
        'url=jdbc:postgresql://localhost:5432/mydb',
        'username=user',
        'password=pass',
        'package=com.example.model',
        'path=' + projectDir.absolutePath + '/src/main/java',
        'schemas=public,backlog',

        // istəyə görə
        'typeMapping=numeric:Long,timestamptz:OffsetDateTime',
        'columnTypeMapping=cash_flow.total_price:BigDecimal'
    ]
}
```

```bash
./gradlew generateModels
```

| Arqument | Təsvir |
|---|---|
| `url`, `username` | JDBC bağlantısı (**məcburi**) |
| `password` | Parol (default boş) |
| `package` | Yaradılan siniflərin paketi (**məcburi**) |
| `path` | Mənbə kök qovluğu; paket qovluqları onun altında yaradılır (default `src/main/java`) |
| `schemas` | Vergüllə ayrılmış sxemlər (default `public`) |
| `typeMapping` | DB tipi → Java tipi, bax [Tip xəritəsi](#tip-xəritəsi) |
| `columnTypeMapping` | Konkret sütun → Java tipi |

> ⚠️ **Fayllar üzərinə yazılır.** Generasiya olunan siniflərə əl ilə dəyişiklik etməyin; yenidən generasiyada itəcək.
> Əlavə məntiq lazımdırsa, ayrıca sinifdə saxlayın.

> Məcburi arqumentlərdən biri verilməsə, generator heç nə yazmadan dayanır və istifadə qaydasını göstərir.

## Yaradılan sinif

`cash_flow` cədvəli üçün:

```java
package com.example.model;

public class CashFlow {

    public static final String TABLE_NAME = "cash_flow";

    // Cədvəl adı ilə sütunlar - alias-sız istifadə üçün
    public static final String ID = "cash_flow.id";
    public static final String FK_CASH_ITEM_ID = "cash_flow.fk_cash_item_id";
    public static final String TOTAL_PRICE = "cash_flow.total_price";
    ...

    /** Sütun adları cədvəl adı olmadan, alias ilə istifadə üçün: "t2." + CashFlow.Col.ID */
    public static final class Col {
        public static final String ID = "id";
        public static final String FK_CASH_ITEM_ID = "fk_cash_item_id";
        ...
    }

    private String id;
    private String fkCashItemId;
    private java.math.BigDecimal totalPrice;
    ...
    // getter / setter
}
```

| Element | Ad qaydası | Nümunə |
|---|---|---|
| Sinif | cədvəl adı → PascalCase | `cash_flow` → `CashFlow` |
| Sabit | sütun adı → UPPER_CASE | `fk_cash_item_id` → `FK_CASH_ITEM_ID` |
| Sahə | sütun adı → camelCase | `fk_cash_item_id` → `fkCashItemId` |

Sabitlərin istifadəsi: [USAGE_GUIDE.md → Sütun sabitləri](USAGE_GUIDE.md#2-sütun-sabitləri-alias-sız-və-alias-ilə).

Adı Java identifikatoru ola bilməyən cədvəllər buraxılır və logda göstərilir (`⏭️ ... Invalid class name`).

## Tip xəritəsi

### Standart çevirmə

| JDBC tipi (Postgres nümunəsi) | Java tipi |
|---|---|
| `NUMERIC`, `DECIMAL` (`numeric`) | `java.math.BigDecimal` |
| `BIGINT` (`int8`, `bigserial`) | `Long` |
| `INTEGER`, `SMALLINT` (`int4`, `int2`) | `Integer` |
| `DOUBLE` (`float8`) | `Double` |
| `FLOAT`, `REAL` (`float4`) | `Float` |
| `BOOLEAN`, `BIT` (`bool`) | `Boolean` |
| `VARCHAR`, `CHAR`, `LONGVARCHAR` (`varchar`, `text`, `bpchar`) | `String` |
| `DATE` (`date`) | `java.time.LocalDate` |
| `TIME` (`time`) | `java.time.LocalTime` |
| `TIMESTAMP` (`timestamp`) | `java.time.LocalDateTime` |
| `BINARY`, `VARBINARY`, `BLOB` (`bytea`) | `byte[]` |
| digərləri (`uuid`, `jsonb`, enum, ...) | `Object` |

### Öz xəritəniz

```groovy
'typeMapping=numeric:Long,uuid:UUID,timestamptz:OffsetDateTime',
'columnTypeMapping=cash_flow.total_price:BigDecimal,cash_flow.rate:BigDecimal'
```

- **Format:** `açar:JavaTip`, cütlər vergüllə ayrılır. Böyük-kiçik hərf fərq etmir.
- **`typeMapping` açarı:** DB-nin tip adıdır, yəni JDBC metadata-dakı `TYPE_NAME` (Postgres: `numeric`, `int8`, `int4`, `int2`, `float8`, `varchar`, `text`, `bool`, `date`, `timestamp`, `timestamptz`, `uuid`, `jsonb`, ...).
- **`columnTypeMapping` açarı:** `cədvəl.sütun`.
- **Prioritet:** `columnTypeMapping` → `typeMapping` → standart çevirmə.
- **Java tipi:** qısa ad və ya tam ad yazıla bilər:

| Qısa ad | Tam ad |
|---|---|
| `BigDecimal`, `BigInteger` | `java.math.*` |
| `LocalDate`, `LocalDateTime`, `LocalTime`, `OffsetDateTime`, `Instant` | `java.time.*` |
| `UUID` | `java.util.UUID` |
| `Date` | `java.util.Date` |
| `Timestamp` | `java.sql.Timestamp` |
| `Long`, `Integer`/`Int`, `Short`, `Double`, `Float`, `Boolean`, `String`, `Object`, `byte[]` | olduğu kimi |
| başqa hər şey | olduğu kimi yazılır (`com.example.Money`) |

Yanlış format (`numeric` kimi, `:` olmadan) generasiyanı aydın xəta ilə dayandırır.

Tətbiq olunan xəritə generasiya zamanı logda göstərilir:

```
   Tip xəritəsi: {numeric=Long}
   Sütun tip xəritəsi: {cash_flow.total_price_local=java.math.BigDecimal}
```

### Nümunə: hamısı `Long`, pul sütunları `BigDecimal`

```groovy
'typeMapping=numeric:Long',
'columnTypeMapping=cash_flow.total_price:BigDecimal,cash_flow.total_price_local:BigDecimal'
```

## Kodla istifadə

```java
new ModelGenerator()
    .jdbcUrl("jdbc:postgresql://localhost:5432/mydb")
    .credentials("user", "pass")
    .targetPackage("com.example.model")
    .targetPath("src/main/java")
    .schemas("public")
    .typeMapping("numeric", "Long")
    .columnTypeMapping("cash_flow.total_price", "BigDecimal")
    .driverClass("org.postgresql.Driver")      // default budur
    .generate();
```

`ModelGenerator.parseMappings("numeric:Long,int8:Long")` mətn formatını `Map`-ə çevirir.

## Məhdudiyyətlər

- `TABLE_NAME` sxem adını daxil etmir (`backlog.user` → `"user"`). Default `search_path`-da olmayan sxemlər üçün sxemi əl ilə yazın.
- Cədvəldə `table_name` adlı sütun varsa, onun sabiti `TABLE_NAME` ilə toqquşur və sinif kompilyasiya olunmur.
- Fərqli sxemlərdə eyni adlı cədvəllər eyni sinif adına düşür; sonuncu əvvəlkinin üzərinə yazılır.

## Qeyd: Gradle və Java versiyası

Gradle 8.10 Java 25-də işləmir (`Unsupported class file major version 69`). Komanda sətrindən işlədəndə Java 17 istifadə edin:

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 17) ./gradlew generateModels
```
