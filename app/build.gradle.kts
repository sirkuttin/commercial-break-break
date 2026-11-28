plugins {
    id("com.android.application")
}

android {
    namespace = "com.commercialbreakbreak.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // The WebView build installs beside the GeckoView app (com.commercialbreakbreak.app) for comparison.
        applicationId = "com.commercialbreakbreak.webview"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
        // No ABI filter or per-ABI split: without GeckoView the app has no native code, so one APK
        // runs on every TV, 64-bit (Shield) and 32-bit ARM (onn 4K Pro) alike.
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Document-start page scripts (WebViewCompat.addDocumentStartJavaScript).
    implementation("androidx.webkit:webkit:1.18.0")
}
