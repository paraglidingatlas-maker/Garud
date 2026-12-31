// Wave 8, 8.8: the part of Garud that an iPhone app can use as it is. Only pure Kotlin lives here: the flight
// model, the flying maths and the file formats. Nothing in commonMain may use Android or Java classes; the
// linuxX64 target is compiled in CI to prove that (iPhone targets build only on a Mac).
plugins {
    id("org.jetbrains.kotlin.multiplatform")
}

kotlin {
    jvm {          // what the Android app uses
        compilations.all { compileTaskProvider.configure { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    }
    linuxX64()     // the proof, on any build machine, that the code needs no Java
    iosArm64()     // iPhone
    iosSimulatorArm64()

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

tasks.withType<JavaCompile>().configureEach { sourceCompatibility = "17"; targetCompatibility = "17" }
