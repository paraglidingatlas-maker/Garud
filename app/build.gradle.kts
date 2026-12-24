plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// OpenAIP airspace key: from the CI secret OPENAIP_API_KEY, or openaip.key in local.properties
// (not committed; the repository is public). Empty means airspace is off until the pilot enters a key in settings.
val openAipKey: String = System.getenv("OPENAIP_API_KEY")?.takeIf { it.isNotBlank() }
    ?: rootProject.file("local.properties").takeIf { it.exists() }?.readLines()
        ?.firstOrNull { it.startsWith("openaip.key=") }?.substringAfter("=")?.trim()
    ?: ""

// Live service (Wave 3, D1): Supabase project URL and publishable key. Both are public by design (they ship in the
// app and the web viewer), so they live in gradle.properties. Empty means the live features stay off.
val supabaseUrl: String = (findProperty("garud.supabaseUrl") as String?)?.trim() ?: ""
val supabaseKey: String = (findProperty("garud.supabaseKey") as String?)?.trim() ?: ""

android {
    namespace = "com.paraglidingatlas.garud"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.paraglidingatlas.garud"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        buildConfigField("String", "OPENAIP_API_KEY", "\"$openAipKey\"")
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_KEY", "\"$supabaseKey\"")
    }

    signingConfigs {
        // A shared test key, kept in the repo so every test build (local or CI)
        // carries the same signature and installs over the previous one.
        // It is NOT the key for a Play Store release.
        getByName("debug") {
            storeFile = rootProject.file("keys/test.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // Map page: OpenTopoMap tiles drawn by osmdroid, cached on the phone for flying without signal.
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    // Wave 4, I4-task: reading XCTrack task QR codes (Apache 2.0, no Play Services).
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    testImplementation("junit:junit:4.13.2")
    // The real org.json for unit tests (Android's copy is only a stub on the JVM).
    testImplementation("org.json:json:20240303")
}
