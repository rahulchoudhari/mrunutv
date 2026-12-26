// Release signing comes from environment variables (GitHub Actions secrets) or from
// ~/.gradle/gradle.properties on your own computer. Nothing secret is kept in the project.
fun secret(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() } ?: (findProperty(name) as String?)?.takeIf { it.isNotBlank() }

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.mrunutv.player"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mrunutv.player"
        minSdk = 22
        targetSdk = 36
        // The release workflow passes the tag (v23.0 -> 23.0) and a build number that always grows.
        versionCode = secret("MRUNUTV_VERSION_CODE")?.toIntOrNull() ?: 30
        versionName = secret("MRUNUTV_VERSION_NAME") ?: "23.0"
    }

    val releaseKeystore = secret("MRUNUTV_KEYSTORE")
    signingConfigs {
        create("release") {
            if (releaseKeystore != null) {
                storeFile = file(releaseKeystore)
                storePassword = secret("MRUNUTV_KEYSTORE_PASSWORD")
                keyAlias = secret("MRUNUTV_KEY_ALIAS")
                keyPassword = secret("MRUNUTV_KEY_PASSWORD") ?: secret("MRUNUTV_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Without a release key (a quick local build), fall back to the debug key so the APK
            // still installs. GitHub Actions always signs with the release key.
            signingConfig = if (releaseKeystore != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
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
}

dependencies {
    val media3Version = "1.4.1"
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")

    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Media3 / ExoPlayer (1.4.1 supports minSdk 22)
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-datasource-okhttp:$media3Version")

    // Networking & JSON
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")
    // Draws the Venmo QR code on the Support screen (pure Java, no Google Play services).
    implementation("com.google.zxing:core:3.5.3")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
}
