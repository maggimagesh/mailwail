import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin logic shared by the Android app: no Android, no network, no I/O.
// It builds and tests on any JVM, so the rules that decide when MailWail rings
// can be checked without a phone.
plugins {
    kotlin("jvm") version "2.0.21"
}

group = "app.mailwail"
version = "1.0"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    testImplementation(kotlin("test-junit"))
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    testLogging {
        events("passed", "failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
