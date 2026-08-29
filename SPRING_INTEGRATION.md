# MyBatis Fluent Query Builder - Spring Boot İntegrasiyonu

Bu bələdçi `az.mbm:mybatis-fluent-builder` kitabxanasını Spring Boot proyektində necə istifadə etmək barədədir.

---

## 🚀 Sürətli Setup (5 dəqiqə)

### 1. Dependency Əlavə Et (build.gradle)

```gradle
dependencies {
    // MyBatis Wrapper Library
    implementation 'az.mbm:mybatis-fluent-builder:1.0.0'
    
    // MyBatis Spring Boot Starter
    implementation 'org.mybatis.spring.boot:mybatis-spring-boot-starter:3.0.3'
    
    // Database Driver
    runtimeOnly 'org.postgresql:postgresql:42.6.0'
    
    // Spring Boot Web
    implementation 'org.springframework.boot:spring-boot-starter-web'
}
```

### 2. application.yml Konfigürə Et

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/your_database
    username: your_username
    password: your_password

mybatis:
  configuration:
    map-underscore-to-camel-case: true
    jdbc-type-for-null: NULL
```

### 3. Spring Configuration Yazı

```java
package your.package.config;

import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration
public class MyBatisConfig {
    
    @Autowired
    private DataSource dataSource;
    
    @Bean
    public SqlSessionFactory sqlSessionFactory() throws Exception {
        SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        return factory.getObject();
    }
}
```

### 4. Main Application Class

```java
package your.package;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.mybatis.spring.annotation.MapperScan;

@SpringBootApplication
@MapperScan("your.package.mapper")
public class YourApplication {
    public static void main(String[] args) {
        SpringApplication.run(YourApplication.class, args);
    }
}
```

### 5. Service Yazı

```java
package your.package.service;

import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.core.SelectTable;
import az.mbm.wapper.model.Op;
import org.apache.ibatis.session.SqlSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class UserService {
    
    @Autowired
    private SqlSession sqlSession;
    
    public List<Map<String, Object>> getAllUsers() {
        SelectTable result = MyBatisQuery.from("users", "u")
            .select("u.id", "u.name", "u.email")
            .orderBy("u.name", "ASC")
            .execute(sqlSession);
        
        return result.getRows();
    }
    
    public Map<String, Object> getUserById(Long id) {
        SelectTable result = MyBatisQuery.from("users", "u")
            .select("u.id", "u.name", "u.email")
            .filter("u.id", Op.EQUAL, id)
            .execute(sqlSession);
        
        return result.getRows().isEmpty() ? null : result.getRows().get(0);
    }
}
```

### 6. Controller Yazı

```java
package your.package.controller;

import your.package.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {
    
    @Autowired
    private UserService userService;
    
    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> getAllUsers() {
        return ResponseEntity.ok(userService.getAllUsers());
    }
    
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getUserById(@PathVariable Long id) {
        Map<String, Object> user = userService.getUserById(id);
        return user == null ? ResponseEntity.notFound().build() 
                           : ResponseEntity.ok(user);
    }
}
```

---

## 🏗️ Project Struktur

```
your-project/
├── src/main/java/your/package/
│   ├── YourApplication.java
│   ├── config/
│   │   └── MyBatisConfig.java
│   ├── controller/
│   │   └── UserController.java
│   ├── service/
│   │   └── UserService.java
│   └── model/
│       └── User.java (optional - POJO)
└── src/main/resources/
    └── application.yml
```

---

## 💡 MyBatisQuery API

### Əsas Methods

```java
// FROM - Cədvəldən başla
MyBatisQuery.from("table_name", "t")

// SELECT - Sütunları seç
.select("t.id", "t.name", "t.email")

// FILTER - WHERE şərti
.filter("t.id", Op.EQUAL, 5)
.filter("t.name", Op.LIKE, "%John%")

// JOIN - Birləş
.leftJoin("other_table", "o", "t.id", "o.table_id")
.innerJoin("third_table", "th", "o.id", "th.other_id")

// GROUP BY - Qrupla
.groupBy("t.id", "t.name")
.agg("o.id", Agg.COUNT, "other_count")

// HAVING - Qrup şərti
.havingFilter("o.id", Agg.COUNT, Op.GREATER_THAN, 5)

// ORDER BY - Sırala
.orderBy("t.name", "ASC")

// PAGINATION - Səhifələr
.page(1, 20)
.withCount()

// EXECUTE - Çalıştır
.execute(sqlSession)
```

### Operation Types

```java
Op.EQUAL              // =
Op.NOT_EQUAL          // !=
Op.LIKE               // LIKE
Op.NOT_LIKE           // NOT LIKE
Op.IN                 // IN
Op.NOT_IN             // NOT IN
Op.GREATER_THAN       // >
Op.LESS_THAN          // <
Op.GREATER_EQUAL      // >=
Op.LESS_EQUAL         // <=
Op.BETWEEN            // BETWEEN
Op.IS_NULL            // IS NULL
Op.IS_NOT_NULL        // IS NOT NULL
```

### Aggregation Functions

```java
Agg.SUM               // SUM()
Agg.AVG               // AVG()
Agg.COUNT             // COUNT()
Agg.MAX               // MAX()
Agg.MIN               // MIN()
```

---

## 📋 Tam Nümünə - Complex Query

```java
// Şirkətlərin sayı ilə əməkdaşları tapı
SelectTable result = MyBatisQuery
    .from("employees", "e")
    .select(
        "c.id",
        "c.name as company_name",
        "e.name as employee_name",
        "e.position"
    )
    .leftJoin("companies", "c", "e.company_id", "c.id")
    .filter("e.salary", Op.GREATER_THAN, 50000)
    .filter("c.status", Op.EQUAL, "ACTIVE")
    .orderBy("c.name", "ASC")
    .orderBy("e.name", "ASC")
    .page(1, 25)
    .withCount()
    .execute(sqlSession);

List<Map<String, Object>> employees = result.getRows();
Long totalCount = result.getTotalCount();
```

---

## 🔄 Model Generation (Optional)

Əgər database-dən POJO model-ləri auto-generate etmək istəsəniz:

### gradle.properties
```properties
db.url=jdbc:postgresql://localhost:5432/your_database
db.username=your_user
db.password=your_pass
model.package=your.package.model
model.schemas=public
```

### build.gradle
```gradle
task generateModels(type: JavaExec) {
    classpath = configurations.runtimeClasspath
    mainClass = 'az.mbm.wapper.generator.GeneratorMain'
    
    args = [
        'url=' + project.property('db.url'),
        'username=' + project.property('db.username'),
        'password=' + project.property('db.password'),
        'package=' + project.property('model.package'),
        'path=' + projectDir.absolutePath + '/src/main/java',
        'schemas=' + project.property('model.schemas')
    ]
}
```

### Generate
```bash
gradle generateModels
```

---

## ⚠️ Diqqət!

1. **SqlSession** - Spring context-dən @Autowired olmalı
2. **@MapperScan** - Application class-ında tələb olunur
3. **map-underscore-to-camel-case** - application.yml-də true olmalı
4. **Read-only** - CREATE/UPDATE/DELETE yoxdur, sadəcə SELECT

---

## 🐛 Problemlər & Həllər

| Problem | Həlli |
|---------|-------|
| "Cannot get SqlSession" | @Autowired ilə inject edin |
| "Mapper not found" | @MapperScan əlavə edin |
| "Column name mismatch" | map-underscore-to-camel-case: true |
| "No datasource" | application.yml-də datasource yazın |

---

## 📚 Daha Çox Məlumat

Bax proyekt repository-də:
- `README.md` - Overview
- `USAGE.md` - Detaylı bələdçi
- `CONFIGURATION.md` - Konfigürasyon

---

**Sualınız varsa, issue açın!** 🚀
