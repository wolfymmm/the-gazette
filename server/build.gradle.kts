import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.2.20"
    kotlin("plugin.serialization") version "2.2.20"
    application
}

group = "com.example.thegazette"
version = "1.0.0"

val ktorVersion = "3.1.3"

dependencies {
    // HTTP-сервер Ktor
    implementation("io.ktor:ktor-server-core:$ktorVersion")
    implementation("io.ktor:ktor-server-netty:$ktorVersion")
    implementation("io.ktor:ktor-server-content-negotiation:$ktorVersion")
    implementation("io.ktor:ktor-server-status-pages:$ktorVersion")
    implementation("io.ktor:ktor-server-call-logging:$ktorVersion")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")

    // База даних SQLite (JDBC)
    implementation("org.xerial:sqlite-jdbc:3.46.1.0")

    // Розбір RSS/HTML
    implementation("org.jsoup:jsoup:1.18.1")

    // Логування
    implementation("ch.qos.logback:logback-classic:1.5.12")

    // Тести
    testImplementation(kotlin("test"))
    testImplementation("io.ktor:ktor-server-test-host:$ktorVersion")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

application {
    mainClass.set("com.example.thegazette.server.ApplicationKt")
}

tasks.named<JavaExec>("run") {
    // База даних створюється в папці server/
    workingDir = projectDir
}

tasks.test {
    useJUnitPlatform()
}
