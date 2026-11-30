import org.springframework.boot.gradle.plugin.SpringBootPlugin

// Cucumber integration tests of the whole system: compose.yml started by Testcontainers, called from outside.
// Not part of "build" or "test": run them with ./gradlew integrationTest (needs Docker).
plugins {
    java
    // Only for its BOM (SpringBootPlugin.BOM_COORDINATES); this module builds no application.
    alias(libs.plugins.spring.boot) apply false
}

group = "io.gymcrm"
version = "1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform(SpringBootPlugin.BOM_COORDINATES))
    testImplementation(platform(libs.cucumber.bom))

    testImplementation(libs.cucumber.java)
    // Hands the same scenario state to every step class (no Spring here).
    testImplementation(libs.cucumber.picocontainer)
    testImplementation(libs.cucumber.junit.platform.engine)
    testImplementation(libs.junit.platform.suite)
    testImplementation(libs.assertj.core)
    // Starts compose.yml and stops / starts single containers for the failure scenarios.
    testImplementation(libs.testcontainers)
    // Reads the stored documents and the dead letter queue, and sends a broken message.
    testImplementation(libs.mongodb.driver.sync)
    testImplementation(libs.activemq.client)
    testImplementation(libs.jackson.databind)
    testRuntimeOnly(libs.logback.classic)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// Only tests here: no jar.
tasks.jar {
    enabled = false
}

// The default test task would run the suite on every build: off. integrationTest runs it on demand.
tasks.test {
    enabled = false
}

val integrationTest by tasks.registering(Test::class) {
    description = "Runs the Cucumber integration tests against the services started from compose.yml."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform()
    // compose.yml and its override are read from the repository root.
    systemProperty("gymcrm.root", rootDir.absolutePath)
    // Cucumber options from the command line, e.g. one feature:
    //   ./gradlew integrationTest -Dcucumber.features=classpath:features/outages.feature
    //   ./gradlew integrationTest -Dintegration.build=false   (reuse the images of the last run)
    System.getProperties().stringPropertyNames().filter { it.startsWith("cucumber.") || it.startsWith("integration.") }
        .forEach { systemProperty(it, System.getProperty(it)) }
    // Results are never up to date: the services' code may have changed without this module changing.
    outputs.upToDateWhen { false }
    testLogging {
        events("passed", "failed", "skipped")
        showStandardStreams = false
    }
}
