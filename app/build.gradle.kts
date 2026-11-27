import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.ezfinance.app"
    // Temporary: compileSdk 34 is installed locally. Locked decision (§12d) is 35+,
    // installed manually by the user. Upgrade when that platform is available.
    compileSdk = 34

    defaultConfig {
        applicationId = "com.ezfinance.app"
        minSdk = 31
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
    }
}

// Task 1 is a dependency-free scaffold so it compiles against the locally installed
// android-34. The locked 2026 libraries (supabase-kt 3.9.0, Compose BOM 2026.11,
// Backdrop 2.0.0) require compileSdk 36-37 and AGP 9.1+. All of their versions are
// pinned in gradle/libs.versions.toml; wire them in only after the user installs the
// newer SDK platform and the Android Gradle Plugin is upgraded.
dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
