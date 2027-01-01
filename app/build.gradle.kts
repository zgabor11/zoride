import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "hu.zg.edzes"
    compileSdk = 35

    defaultConfig {
        applicationId = "hu.zg.edzes"
        minSdk = 29
        targetSdk = 34
        // A kódszám minden fordításnál nő, így az újabb APK mindig frissítésnek számít.
        versionCode = (System.currentTimeMillis() / 60_000).toInt()
        versionName = "2.4"
    }

    // A kiadási aláírókulcs a tárolón kívül van; nélküle a release aláírás nélkül készül.
    val keys = File(System.getProperty("user.home"), "Android/zoride-release/keystore.properties")
    if (keys.exists()) {
        val p = Properties().apply { keys.inputStream().use { load(it) } }
        signingConfigs.create("release") {
            storeFile = File(p.getProperty("storeFile"))
            storePassword = p.getProperty("storePassword")
            keyAlias = p.getProperty("keyAlias")
            keyPassword = p.getProperty("keyPassword")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }

    buildFeatures { compose = true }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("roborazzi.test.record", "true") }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.health.connect:connect-client:1.1.0-alpha11")
    implementation("com.garmin.connectiq:ciq-companion-app-sdk:2.2.0@aar")
    implementation("com.garmin:fit:21.223.0")
    // Claude API (hivatalos Java SDK) az AI összegzéshez.
    implementation("com.anthropic:anthropic-java:3.24.0")
    val compose = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(compose)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation(compose)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.36.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.36.0")
    testImplementation("junit:junit:4.13.2")
}
