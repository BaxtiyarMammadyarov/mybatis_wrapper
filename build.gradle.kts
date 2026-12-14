import com.vanniktech.maven.publish.SonatypeHost
import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavadocJar

plugins {
    `java-library`
    signing
    id("com.vanniktech.maven.publish") version "0.30.0"
}

// ─── Layihə məlumatları ───────────────────────────────────────────────────────
group   = "az.mbm"
version = "1.1.0"
description = "MyBatis SQL Generate - Fluent Query Builder"

// ─── Java versiyası ───────────────────────────────────────────────────────────
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

// ─── Repo-lar ─────────────────────────────────────────────────────────────────
repositories {
    mavenCentral()
}

// ─── Asılılıqlar ──────────────────────────────────────────────────────────────
dependencies {
    // MyBatis
    implementation("org.mybatis:mybatis:3.5.13")

    // Spring Boot auto-configuration (istifadəçinin layihəsində artıq var, ona görə compileOnly)
    compileOnly("org.springframework.boot:spring-boot-autoconfigure:3.4.0")
    compileOnly("org.mybatis:mybatis-spring:3.0.3")
    compileOnly("org.springframework:spring-tx:6.2.0")

    // Logging
    implementation("org.slf4j:slf4j-api:2.0.9")
    // Log implementasiyası yalnız testlər üçün; istifadəçi layihəsi öz logger-ini (Logback və s.) istifadə edir
    testImplementation("org.slf4j:slf4j-simple:2.0.9")

    // Testing (JUnit 4)
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.h2database:h2:2.2.224")
    testImplementation("org.mybatis:mybatis-spring:3.0.3")
    testImplementation("org.springframework:spring-tx:6.2.0")
    testImplementation("org.springframework:spring-jdbc:6.2.0")
    testImplementation("org.springframework:spring-context:6.2.0")
}

// ─── Test konfiqurasiyası ─────────────────────────────────────────────────────
tasks.test {
    useJUnit()
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// ─── Javadoc UTF-8 ───────────────────────────────────────────────────────────
tasks.withType<Javadoc> {
    options.encoding = "UTF-8"
    (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:none", "-quiet")
}

// ─── Model Generator Task ─────────────────────────────────────────────────────
tasks.register<JavaExec>("generateModels") {
    description = "Generate model classes from database"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("az.mbm.wapper.generator.GeneratorMain")

    val generatorArgs = mutableListOf<String>()
    if (project.hasProperty("dbUrl")) generatorArgs += "url=${project.property("dbUrl")}"
    if (project.hasProperty("dbUser")) generatorArgs += "username=${project.property("dbUser")}"
    if (project.hasProperty("dbPass")) generatorArgs += "password=${project.property("dbPass")}"
    if (project.hasProperty("modelPackage")) generatorArgs += "package=${project.property("modelPackage")}"
    if (project.hasProperty("modelPath")) generatorArgs += "path=${project.property("modelPath")}"
    if (project.hasProperty("schemas")) generatorArgs += "schemas=${project.property("schemas")}"
    args = generatorArgs
}

// ─── İmzalama — köhnə setup: ~/.gradle/secret.pgp + signingPassword ──────────
val signingKeyFile = file("${System.getProperty("user.home")}/.gradle/secret.pgp")
val hasPgpKey = signingKeyFile.exists()
if (hasPgpKey) {
    signing {
        useInMemoryPgpKeys(
            signingKeyFile.readText(),
            project.findProperty("signingPassword") as String?
        )
    }
}

// ─── Maven Central (yeni Central Portal) — Vanniktech plugin ─────────────────
mavenPublishing {
    // Central Portal-a yükləyir və avtomatik release edir.
    // Yalnız staging-də saxlamaq üçün: publishToMavenCentral(SonatypeHost.CENTRAL_PORTAL, false)
    publishToMavenCentral(SonatypeHost.CENTRAL_PORTAL, automaticRelease = true)

    // İmzalama — yalnız PGP key mövcud olduqda (local publish-də atlanır).
    if (hasPgpKey) {
        signAllPublications()
    }

    configure(JavaLibrary(
        javadocJar = JavadocJar.Javadoc(),
        sourcesJar = true
    ))

    coordinates("az.mbm", "mybatis-fluent-builder", version.toString())

    pom {
        name.set("mybatis-fluent-builder")
        description.set("MyBatis üzərində fluent API ilə dinamik SQL sorğuları quran kitabxana")
        url.set("https://github.com/BaxtiyarMammadyarov/mybatis_wrapper")

        licenses {
            license {
                name.set("Apache License, Version 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
            }
        }
        developers {
            developer {
                id.set("BaxtiyarMammadyarov")
                name.set("Baxtiyar Mammadyarov")
                email.set("baxtiyar.mammadyarov@gmail.com")
            }
        }
        scm {
            connection.set("scm:git:git://github.com/BaxtiyarMammadyarov/mybatis_wrapper.git")
            developerConnection.set("scm:git:ssh://github.com/BaxtiyarMammadyarov/mybatis_wrapper.git")
            url.set("https://github.com/BaxtiyarMammadyarov/mybatis_wrapper")
        }
    }
}
