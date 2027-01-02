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

// Wave 6, 6.6: PureTrack insert key, issued by PureTrack for the app. Never committed: pass -Pgarud.puretrackKey=...
// (or the ORG_GRADLE_PROJECT_garud.puretrackKey environment variable in CI). Empty means "not set up in this build".
val puretrackKey: String = (findProperty("garud.puretrackKey") as String?)?.trim() ?: ""

android {
    namespace = "com.paraglidingatlas.garud"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.paraglidingatlas.garud"
        minSdk = 26
        targetSdk = 36 // Android 16 (release work, 1 Jan 2027)
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        buildConfigField("String", "OPENAIP_API_KEY", "\"$openAipKey\"")
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_KEY", "\"$supabaseKey\"")
        buildConfigField("String", "PURETRACK_KEY", "\"$puretrackKey\"") // Wave 6, 6.6
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" // tests on a virtual phone (src/androidTest)
        // Step 29: the map engine is native code, about 13 MB for each kind of processor. 32-bit x86 (old virtual
        // phones only) is left out.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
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
    // Wave 8, 8.8: the flight model, the flying maths and the IGC code, shared with a future iPhone app.
    implementation(project(":shared"))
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
    // Step 29: the new map engine, proved on the debrief map first. Draws the map on the phone from height data
    // (BSD licence, no Play Services, no key).
    implementation("org.maplibre.gl:android-sdk:13.9.0")
    // Wave 4, I4-task: reading XCTrack task QR codes (Apache 2.0, no Play Services).
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    // Wave 6, 6.7: Health Connect (AndroidX, not Play Services): sleep, overnight variability and resting pulse.
    implementation("androidx.health.connect:connect-client:1.1.0")
    // Step 12: the background look at watched sites.
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    testImplementation(project(":shared"))
    testImplementation("junit:junit:4.13.2")
    // Tests on a virtual phone: run by .github/workflows/phone.yml, never needed for the app file.
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test:core:1.6.1")
    // The real org.json for unit tests (Android's copy is only a stub on the JVM).
    testImplementation("org.json:json:20240303")
}
