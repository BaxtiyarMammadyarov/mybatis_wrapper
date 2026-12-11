# Gradle Qilavuzu

## Gradle Nədir?

Gradle bir açıq qaynaq təmir sahibəsi olub, Maven və Apache Ant-ə alternativ kimi istifadə edilir. Java layihələrini qurmaq, sınamaq və dağıtmaq üçün istifadə olunur.

## Əsas Gradle Əmrləri

### Layihəni Qurun
```bash
gradle build
```
Bütün kodu derləyir və test edir.

### Testləri Çalıştırın
```bash
gradle test
```
Sadəcə unit testləri icra edir.

### Jar Yaradın
```bash
gradle jar
```
Silindirilmiş JAR faylı yaratır.

### Gradle Wrapper-i İstifadə Edin
```bash
# Linux/Mac
./gradlew build

# Windows
gradlew.bat build
```

### Clean Əmri
```bash
gradle clean
```
Əvvəlki build-i silin.

### Əvvəlki Şərtlər Olmadan Rebuild Et
```bash
gradle clean build
```

### Kompilyasiya Xətalarını Görmə
```bash
gradle build --stacktrace
```

## build.gradle Konfiqrasiyası

### Sadə Konfiqrasiya

```gradle
plugins {
    id 'java'
}

repositories {
    mavenCentral()
}

dependencies {
    implementation 'org.apache.ibatis:ibatis-core:3.5.9'
    testImplementation 'junit:junit:4.13.2'
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}
```

### Mürəkkəb Konfiqrasiya

```gradle
plugins {
    id 'java'
    id 'maven-publish'
    id 'com.github.johnrengelman.shadow' version '7.1.2'
}

group = 'az.mbm'
version = '1.0.0'

repositories {
    mavenCentral()
    google()
}

dependencies {
    // Compile
    implementation 'org.apache.ibatis:ibatis-core:3.5.9'
    implementation 'org.slf4j:slf4j-api:2.0.5'
    
    // Runtime
    runtimeOnly 'org.slf4j:slf4j-simple:2.0.5'
    
    // Test
    testImplementation 'junit:junit:4.13.2'
    testImplementation 'org.h2database:h2:2.1.214'
    
    // Annotations
    compileOnly 'org.projectlombok:lombok:1.18.30'
    annotationProcessor 'org.projectlombok:lombok:1.18.30'
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

tasks.named('test') {
    useJUnit()
}

// JAR konfigurasyonu
jar {
    manifest {
        attributes(
            'Main-Class': 'az.mbm.wapper.Main',
            'Implementation-Version': version
        )
    }
}
```

## Asılılıqları Idarə Etmə

### Asılılık Əlavə Etmə

```gradle
dependencies {
    // Implementation - compile time və runtime-da tələb olunur
    implementation 'org.apache.ibatis:ibatis-core:3.5.9'
    
    // CompileOnly - sadəcə compile time-da
    compileOnly 'org.projectlombok:lombok:1.18.30'
    
    // RuntimeOnly - sadəcə runtime-da
    runtimeOnly 'org.postgresql:postgresql:42.6.0'
    
    // TestImplementation - testlər üçün
    testImplementation 'junit:junit:4.13.2'
    
    // TestRuntimeOnly - testlərin icrasında
    testRuntimeOnly 'org.h2database:h2:2.1.214'
}
```

### Asılılıq Versiyasını Yeniləmə

```gradle
// Version property-nin istifadəsi
ext {
    mybatisVersion = '3.5.9'
    junitVersion = '4.13.2'
}

dependencies {
    implementation "org.apache.ibatis:ibatis-core:${mybatisVersion}"
    testImplementation "junit:junit:${junitVersion}"
}
```

### Asılılıq Ziddiyyətlərini Həll Etmə

```bash
# Asılılıq ağacını görmə
gradle dependencies

# Konflikt olacaq asılılıqları görme
gradle dependencyInsight --dependency org.apache.ibatis
```

## Gradle Tasks

### Cari Taskları Görmə
```bash
gradle tasks
```

### Custom Task Yaratma

```gradle
task hello {
    doLast {
        println 'Salam Dünya!'
    }
}

task printVersion {
    doLast {
        println "Versiya: ${version}"
    }
}

// Asılılıqlar ilə
task build2 {
    dependsOn build, test
    doLast {
        println "Build sona çatdı!"
    }
}
```

### Task-ı Çalıştırmak

```bash
gradle hello
gradle printVersion
gradle build2
```

## Gradle Wrapper

Gradle Wrapper, müəyyən bir Gradle versiyasını otomatik yükləyir.

### Wrapper Yaratma

```bash
gradle wrapper --gradle-version 8.0
```

### .gitignore-a Əlavə Etmə

```
# gradlew tempfiles olmayan lakin build artefaktları
/build/
/out/
.gradle/
.idea/
*.iml
*.iws
*.ipr
```

### Wrapper İstifadəsi

```bash
# Linux/Mac
./gradlew build

# Windows
gradlew.bat build
```

## Logging Konfigurasyonu

### Quiet Modu
```bash
gradle build --quiet
```

### Verbose Modu
```bash
gradle build --info
gradle build --debug
```

## Performance Optimizasiyası

### Parallel Build-ləri Aktiv Etmə

```bash
gradle build --parallel
```

### gradle.properties-ə əlavə edin

```properties
# Parallel builds
org.gradle.parallel=true
org.gradle.workers.max=4

# Daemon qabil et (daha sürətli kompilya)
org.gradle.daemon=true

# JVM memory
org.gradle.jvmargs=-Xmx2g -XX:MaxPermSize=256m
```

## Maven-dən Gradle-ə Keçmə

### pom.xml-dən Konvertasiya

```bash
gradle init --type pom
```

## Dəbug Etme

### Gradle Daemon Log-ları

```bash
gradle build --info
```

### Verbose Output

```bash
gradle build -d
```

### Stack Trace-i Görmə

```bash
gradle build --stacktrace
gradle build --full-stacktrace
```

## Faydalı Əmrlər

### Gradle Versiyası
```bash
gradle --version
```

### Gradle Refresh
```bash
gradle build --refresh-dependencies
```

### Gradle Daemon-u Bağla
```bash
gradle --stop
```

### Dependency Tree
```bash
gradle dependencies --configuration implementation
```

### Build Cache-i Təmizlə
```bash
gradle build --rerun-tasks
```

## Gradle Plugin-ləri

### Application Plugin

```gradle
plugins {
    id 'application'
}

application {
    mainClass = 'az.mbm.wapper.Main'
}
```

Çalıştırmaq:
```bash
gradle run
```

### Shadow JAR Plugin

```gradle
plugins {
    id 'com.github.johnrengelman.shadow' version '7.1.2'
}

shadowJar {
    archiveClassifier.set('')
    mergeServiceFiles()
}
```

Yaratmak:
```bash
gradle shadowJar
```

## Publikasiya (Publishing)

### Maven Repository-ə Publikasiya

```gradle
plugins {
    id 'maven-publish'
}

publishing {
    publications {
        maven(MavenPublication) {
            groupId = 'az.mbm'
            artifactId = 'mybatis-fluent-builder'
            version = '1.0.0'
            from components.java
        }
    }
    
    repositories {
        maven {
            url = uri('https://repo.example.com/maven')
            credentials {
                username = 'user'
                password = 'password'
            }
        }
    }
}
```

Publikasiya:
```bash
gradle publish
```

## Tökərə Məsləhətlər

1. **Gradle Wrapper istifadə edin**: Müxtəlif Gradle versiyalarında tutarlılıq təmin edir
2. **Asılılıqları təsdiq edin**: `gradle dependencies` ilə versiya konfliktlərini yoxlayın
3. **Cache-i istifadə edin**: `org.gradle.caching=true` istifadə edin
4. **Daemon-u aktiv edin**: Daha sürətli yenidən qurulmalar
5. **Property-ləri istifadə edin**: Sərt kodlanmış versiyalar əvəzinə property-lərdən istifadə edin

## Əlavə Mənbələr

- [Gradle Rəsmi Dokumentasiyası](https://docs.gradle.org/)
- [Gradle Java Plugin](https://docs.gradle.org/current/userguide/java_plugin.html)
- [Gradle Dependency Management](https://docs.gradle.org/current/userguide/dependency_management.html)
