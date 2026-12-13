import java.net.Inet4Address
import java.net.NetworkInterface

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Адреса сервера The Gazette.
// За замовчуванням — IP цього комп'ютера в локальній (Wi-Fi) мережі, визначений під час збірки:
// так до сервера дістається і реальний телефон у тій самій мережі, і емулятор.
// Щоб вказати адресу вручну, додайте в gradle.properties: gazette.serverUrl=http://192.168.0.10:8095/
abstract class LanIpValueSource : ValueSource<String, ValueSourceParameters.None> {
    override fun obtain(): String {
        val skip = listOf("vmware", "virtualbox", "vbox", "vethernet", "hyper-v", "docker", "wsl", "loopback", "bluetooth")
        val addresses = NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .filterNot { nic: NetworkInterface -> skip.any { (nic.displayName ?: "").lowercase().contains(it) || nic.name.lowercase().contains(it) } }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .filter { it.isSiteLocalAddress }
            .mapNotNull { it.hostAddress }
        return addresses.firstOrNull { it.startsWith("192.168.") } ?: addresses.firstOrNull() ?: "10.0.2.2"
    }
}

val lanIp: String = providers.of(LanIpValueSource::class.java) {}.get()
val gazetteServerUrl: String = providers.gradleProperty("gazette.serverUrl").getOrElse("http://$lanIp:8095/")
println("The Gazette server URL: $gazetteServerUrl")

android {
    namespace = "com.example.thegazette"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.thegazette"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SERVER_URL", "\"$gazetteServerUrl\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    // --- Compose & Core ---
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // --- Local DB (Room) ---
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // --- Налаштування (тема, мова, профіль) ---
    implementation(libs.androidx.datastore.preferences)

    // --- Фонова перевірка новин ---
    implementation(libs.androidx.work.runtime.ktx)

    // --- Network (Retrofit & OkHttp) ---
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp.logging)

    // --- Завантаження зображень ---
    implementation(libs.coil.compose)

    // --- Testing & Debug ---
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
