plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val coreVersion = rootProject.file("third_party/tsubasa/tools/release/LAST").readText().trim()
val releaseKeystore = System.getenv("TSUBASA_KEYSTORE")
val releaseKeystorePassword = System.getenv("TSUBASA_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("TSUBASA_KEY_ALIAS")
val releaseKeyPassword = System.getenv("TSUBASA_KEY_PASSWORD")
val hasReleaseKey = !releaseKeystore.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()
if (!releaseKeystore.isNullOrBlank() && !hasReleaseKey) {
    throw GradleException("TSUBASA_KEYSTORE is set but TSUBASA_KEYSTORE_PASSWORD/TSUBASA_KEY_ALIAS/TSUBASA_KEY_PASSWORD is missing")
}

android {
    namespace = "com.tsubasa.android"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.tsubasa.android"
        minSdk = 26
        targetSdk = 37
        versionCode = 31044
        versionName = "1.0.15"
        buildConfigField("String", "CORE_VERSION", "\"$coreVersion\"")

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(releaseKeystore!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // With TSUBASA_KEYSTORE* supplied (CI or a release build), use that
            // fixed key. Local builds without them fall back to the existing
            // debug certificate so current installs can still update in place.
            signingConfig = if (hasReleaseKey) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(files("libs/tsubasa-engine.aar"))
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
