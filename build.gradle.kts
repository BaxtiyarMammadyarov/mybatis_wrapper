plugins {
    java
    `java-library`
}

group = "az.mbm"
version = "1.0.0"
description = "MyBatis SQL Generate - Fluent Query Builder"

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

repositories {
    mavenCentral()
}

dependencies {
    // MyBatis Core
    implementation("org.mybatis:mybatis:3.5.13")

    // Logging
    implementation("org.slf4j:slf4j-api:2.0.9")
    testImplementation("org.slf4j:slf4j-simple:2.0.9")

    // Testing
    testImplementation("junit:junit:4.13.2")

    // H2 Database for testing
    testImplementation("com.h2database:h2:2.2.224")
}

tasks.test {
    useJUnit()
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.register("printClasspath") {
    doLast {
        println("Classpath: ${sourceSets.main.get().compileClasspath.asPath}")
    }
}
