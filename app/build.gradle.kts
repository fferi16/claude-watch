import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// A Claude OAuth kliens-azonosító NINCS a repóban: local.properties → claude.clientId=...
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "hu.feri.claudeora"
    compileSdk = 34

    defaultConfig {
        applicationId = "hu.feri.claudeora"
        minSdk = 30
        targetSdk = 34
        versionCode = 3
        versionName = "1.0.0"
        buildConfigField("String", "CLAUDE_CLIENT_ID", "\"${localProps.getProperty("claude.clientId", "")}\"")
    }

    buildTypes {
        // A debug build kell: így `run-as`-szal át tudjuk tenni a belépési kulcsot az órára.
        getByName("debug") { isMinifyEnabled = false }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.wear.watchface:watchface-complications-data-source:1.2.1")
    implementation("com.google.zxing:core:3.5.3")
}
