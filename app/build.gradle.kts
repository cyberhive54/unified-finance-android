import org.gradle.api.tasks.testing.Test
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Secrets stay in gitignored local.properties. Anon/publishable key is public by design;
// no service-role key is ever exposed to the app.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

// Fixed signing keystore so local builds and GitHub Actions builds share one signature:
// updates install over each other without uninstalling. Resolution order per value:
// environment (CI secrets) > local.properties (signing.*) > stock debug defaults.
val signingStoreFile = System.getenv("DEBUG_KEYSTORE_FILE")
    ?: localProperties.getProperty("signing.storeFile")
    ?: "${System.getProperty("user.home")}/.android/debug.keystore"
val signingStorePassword = System.getenv("DEBUG_KEYSTORE_PASSWORD")
    ?: localProperties.getProperty("signing.storePassword", "android")
val signingKeyAlias = System.getenv("DEBUG_KEY_ALIAS")
    ?: localProperties.getProperty("signing.keyAlias", "androiddebugkey")
val signingKeyPassword = System.getenv("DEBUG_KEY_PASSWORD")
    ?: localProperties.getProperty("signing.keyPassword", signingStorePassword)
fun buildConfigString(value: String) = "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

android {
    namespace = "com.ezfinance.app"
    // AGP 9.5 supports API 37; locked 2026 libraries require compileSdk 36-37.
    compileSdk = 37
    // Compose 1.13 AARs declare minCompileMinorSdk=1 (SDK 37.1).
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.ezfinance.app"
        minSdk = 31
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField(
            "String",
            "SUPABASE_URL",
            buildConfigString(localProperties.getProperty("supabase.url", System.getenv("SUPABASE_URL") ?: "")),
        )
        buildConfigField(
            "String",
            "SUPABASE_ANON_KEY",
            buildConfigString(localProperties.getProperty("supabase.anonKey", System.getenv("SUPABASE_ANON_KEY") ?: "")),
        )
        // Non-secret base URL of the deployed web app that signs Cloudinary uploads.
        buildConfigField(
            "String",
            "ATTACHMENTS_SIGNER_URL",
            buildConfigString(localProperties.getProperty("attachments.signerUrl", System.getenv("ATTACHMENTS_SIGNER_URL") ?: "")),
        )
        // Non-secret comma-separated host allowlist; the session token is only sent to these hosts.
        buildConfigField(
            "String",
            "ATTACHMENTS_SIGNER_HOSTS",
            buildConfigString(localProperties.getProperty("attachments.signerHosts", System.getenv("ATTACHMENTS_SIGNER_HOSTS") ?: "")),
        )
    }

    signingConfigs {
        create("fixed") {
            storeFile = rootProject.file(signingStoreFile)
            storePassword = signingStorePassword
            keyAlias = signingKeyAlias
            keyPassword = signingKeyPassword
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("fixed")
        }
        release {
            // Audit M9: shrink + obfuscate release builds (serialization keep rules
            // in proguard-rules.pro). Debug remains unshrunk for fast iteration.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("fixed")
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
        buildConfig = true
    }
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "512m"
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.material.icons.core)

    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth.kt)
    implementation(libs.supabase.postgrest.kt)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.kyant.backdrop)
    implementation(libs.kyant.shapes)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.androidx.glance)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
