import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// ---- Signing -------------------------------------------------------------------------------
// With the four secrets set, every build (CI or local) uses the same key, so a new APK installs
// over the old one and the downloaded voice stays. Without them, Gradle's per-machine debug key
// is used: stable on one computer, different on every CI runner.
fun env(name: String): String? = System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }

val signingNames = listOf("KEYSTORE_BASE64", "KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")
val presentSigning = signingNames.filter { env(it) != null }
if (presentSigning.isNotEmpty() && presentSigning.size != signingNames.size) {
    throw GradleException("Signing is only partly configured. Missing: ${signingNames - presentSigning.toSet()}")
}
val sharedKeystore: File? = if (presentSigning.isEmpty()) null else {
    // Kept under .gradle/ (ignored by git) so that `clean` cannot delete it mid-build.
    rootProject.file(".gradle/signing/shared.jks").apply {
        parentFile.mkdirs()
        writeBytes(Base64.getMimeDecoder().decode(env("KEYSTORE_BASE64")))
    }
}

android {
    namespace = "com.ttsreader.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ttsreader.app"
        minSdk = 26
        targetSdk = 35
        // Android refuses to install a lower versionCode over a higher one, so CI counts upwards.
        versionCode = env("GITHUB_RUN_NUMBER")?.toIntOrNull()?.plus(1000) ?: 1
        versionName = "1.0"
        buildConfigField("boolean", "SHARED_SIGNING_KEY", (sharedKeystore != null).toString())
        ndk { abiFilters += "arm64-v8a" } // one ABI keeps the APK small
    }

    signingConfigs {
        if (sharedKeystore != null) {
            create("shared") {
                storeFile = sharedKeystore
                storePassword = env("KEYSTORE_PASSWORD")
                keyAlias = env("KEY_ALIAS")
                keyPassword = env("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        val key = signingConfigs.findByName("shared") ?: signingConfigs.getByName("debug")
        debug { signingConfig = key }
        release {
            signingConfig = key
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    // Not in git. CI downloads it; for a local build see README.md.
    implementation(files("libs/sherpa-onnx.aar"))

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    testImplementation("junit:junit:4.13.2")
}
