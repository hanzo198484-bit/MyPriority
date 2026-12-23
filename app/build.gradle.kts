plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val telegramApiId = providers.environmentVariable("TELEGRAM_API_ID")
    .orNull?.toIntOrNull()?.coerceAtLeast(0) ?: 0
val telegramApiHash = providers.environmentVariable("TELEGRAM_API_HASH").orNull.orEmpty().trim()
require(telegramApiHash.isEmpty() || telegramApiHash.matches(Regex("[0-9a-fA-F]{32}"))) {
    "TELEGRAM_API_HASH must be a 32-character hexadecimal Telegram API hash"
}

android {
    namespace = "com.mypriority.app"
    compileSdk = 35
    buildFeatures { buildConfig = true }
    defaultConfig {
        applicationId = "com.mypriority.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 3
        versionName = "0.2.1"
        buildConfigField("int", "TELEGRAM_API_ID", telegramApiId.toString())
        buildConfigField("String", "TELEGRAM_API_HASH", "\"$telegramApiHash\"")
        // The current target device is ARM64; avoid bundling unused native TDLib binaries.
        ndk { abiFilters += "arm64-v8a" }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-debug" }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("io.github.tdlib-android:core:0.1.6")
    implementation("io.github.tdlib-android:ktx:0.1.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    testImplementation("junit:junit:4.13.2")
}
