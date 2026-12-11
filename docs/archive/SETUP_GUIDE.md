# Qurulma Qilavuzu (Setup Guide)

## Tələblər

- Java 8 və ya daha yüksək versiya
- Gradle 7.0+
- MyBatis 3.5.9+

## Addımlar

### 1. Gradle Layihəsi Yaradın

```bash
gradle init --type java-library --dsl kotlin
```

### 2. Asılılıqları Əlavə Edin

`build.gradle` faylını redaktə edin:

```gradle
plugins {
    id 'java'
}

repositories {
    mavenCentral()
}

dependencies {
    // MyBatis
    implementation 'org.apache.ibatis:ibatis-core:3.5.9'
    
    // Logging
    implementation 'org.slf4j:slf4j-api:2.0.5'
    implementation 'org.slf4j:slf4j-simple:2.0.5'
    
    // Database
    implementation 'mysql:mysql-connector-java:8.0.33'
    
    // Test
    testImplementation 'junit:junit:4.13.2'
    testImplementation 'org.h2database:h2:2.1.214'
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}
```

### 3. Qaynaq Kodunuzu Əlavə Edin

```bash
# Direktoriləri yaradın
mkdir -p src/main/java/az/mbm/wapper/{core,model,query,provider,mapper,config}
mkdir -p src/test/java/az/mbm/wapper/tests

# Fayl kopyalarını əlavə edin
# MyBatisQuery.java, SelectTable.java və digər fayllar...
```

### 4. MyBatis Konfiqrasiyası

`src/main/resources/mybatis-config.xml` yaradın:

```xml
<?xml version="1.0" encoding="UTF-8" ?>
<!DOCTYPE configuration PUBLIC "-//mybatis.org//DTD Config 3.0//EN"
        "http://mybatis.org/dtd/mybatis-3-config.dtd">
<configuration>
    <settings>
        <setting name="mapUnderscoreToCamelCase" value="true"/>
        <setting name="cacheEnabled" value="true"/>
        <setting name="lazyLoadingEnabled" value="true"/>
    </settings>
    
    <environments default="development">
        <environment id="development">
            <transactionManager type="JDBC"/>
            <dataSource type="POOLED">
                <property name="driver" value="com.mysql.cj.jdbc.Driver"/>
                <property name="url" value="jdbc:mysql://localhost:3306/testdb"/>
                <property name="username" value="root"/>
                <property name="password" value="password"/>
            </dataSource>
        </environment>
    </environments>
    
    <mappers>
        <mapper class="az.mbm.wapper.mapper.GenericMyBatisMapper"/>
    </mappers>
</configuration>
```

### 5. Testləri Yazın

`src/test/java/az/mbm/wapper/tests/MyBatisQueryBuilderTest.java`:

```java
package az.mbm.wapper.tests;

import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.model.Op;
import az.mbm.wapper.query.QueryContext;
import org.junit.Test;

import static org.junit.Assert.*;

public class MyBatisQueryBuilderTest {
    
    @Test
    public void testBasicSelect() {
        MyBatisQuery query = MyBatisQuery.from("users", "u")
            .select("u.id", "u.username")
            .filter("u.status", Op.EQUAL, "ACTIVE");
        
        QueryContext context = query.getContext();
        assertEquals(2, context.getSelectColumns().size());
    }
}
```

### 6. Layihəni Qurun

```bash
gradle build
gradle test
```

### 7. Jar Yaradın

```bash
gradle jar
```

Jar faylı `build/libs/` direktoriyasında olacaq.

## IDE Konfiqrasiyası

### IntelliJ IDEA

1. Layihəni aç: `File > Open`
2. Gradle pencərəsini aç: `View > Tool Windows > Gradle`
3. Gradle sinkronizasiyası avtomatik başlanacaq
4. `Build > Build Project` seçin

### Eclipse

1. `File > Import > Gradle > Existing Gradle Project`
2. Layihə kökünü seçin
3. `Finish` düyməsini basın

### VS Code

1. `Extension Pack for Java` qurulumunu quraşdırın
2. Gradle View-i istifadə edin
3. `Tasks > build > build` seçin

## Problemlərin Həlli

### Problem: `ModuleNotFoundError`

**Həll**: Gradle dependency cache-i təmizləyin:
```bash
gradle clean
gradle build --refresh-dependencies
```

### Problem: Test keçmir

**Həll**: H2 database qurulumunun doğru olduğunu yoxlayın:
```gradle
testImplementation 'org.h2database:h2:2.1.214'
```

### Problem: MyBatis mapper tapa bilmir

**Həll**: Mapper sinfini konfiqrasiyaya əlavə edin:
```java
config.addMapper(GenericMyBatisMapper.class);
```

## Sonrakı Addımlar

- [Gradle Qilavuzu](GRADLE_GUIDE.md) oxuyun
- [İstifadə Nümunələri](USAGE_EXAMPLES.md) baxın
- Öz sorğularınızı yazmağa başlayın
