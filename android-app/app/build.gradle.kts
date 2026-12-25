plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.pulsehmi.app"
    compileSdk = 34
    buildToolsVersion = "36.0.0"   // the only build-tools version installed in this SDK

    defaultConfig {
        applicationId = "com.pulsehmi.app"
        minSdk = 29          // Ola head units run Android 10–13
        targetSdk = 34
        versionCode = 23
        versionName = "0.23"
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

// Plain-framework app (android.webkit.WebView) — no AndroidX, to keep the build tiny.
dependencies {
}
