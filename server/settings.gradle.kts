// Серверна частина The Gazette — окрема збірка (included build).
// Запуск з кореня проєкту:  gradlew :server:run      тести:  gradlew :server:test
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "server"
