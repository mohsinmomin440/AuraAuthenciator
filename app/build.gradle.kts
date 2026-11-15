plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.mohsinmomin440.auraauth"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mohsinmomin440.auraauth"
        minSdk = 29          // Android 10
        targetSdk = 35       // Android 15
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            // Minification is left OFF on purpose: R8 shrinking must never be able to
            // touch the crypto paths. All code paths below are kept explicit instead.
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
    }
    packaging {
        resources {
            // BouncyCastle ships module-info / license metadata that the Android packager ignores.
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }
}

dependencies {
    // --- Compose UI (BOM pins versions) ---
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // --- Core / lifecycle / navigation ---
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // --- SECURITY: EncryptedSharedPreferences / EncryptedFile (AES256-GCM MasterKey) ---
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // --- BiometricPrompt with CryptoObject ---
    implementation("androidx.biometric:biometric:1.1.0")

    // --- CameraX + ML Kit (fully on-device QR scanning, no network model download) ---
    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")

    // --- Argon2id (pure-JVM implementation, used for the PIN hash) ---
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
}
