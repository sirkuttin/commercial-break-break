import java.util.Properties

plugins {
    id("com.android.application")
}

val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

/** A release signing setting: cb2.<name> in local.properties, else the CB2_<NAME> environment variable. */
fun releaseSigning(name: String): String? =
    localProperties.getProperty("cb2.$name")
        ?: System.getenv("CB2_" + name.replace(Regex("([A-Z])"), "_$1").uppercase())
android {
    namespace = "com.commercialbreakbreak.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.commercialbreakbreak.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "0.5"
        // No ABI filter or per-ABI split: without GeckoView the app has no native code, so one APK
        // runs on every TV, 64-bit (Shield) and 32-bit ARM (onn 4K Pro) alike.
    }

    // Release signing: the keystore and its passwords come from local.properties (cb2.storeFile,
    // cb2.storePassword, cb2.keyAlias, cb2.keyPassword) or the environment (CB2_STORE_FILE, ...),
    // never from the repo. Every release so far is signed with this one key: Android only installs
    // an update signed with the same key, so it must never change (see README, Build).
    signingConfigs {
        create("release") {
            val storeFile = releaseSigning("storeFile")?.let { file(it) }
            if (storeFile != null && storeFile.exists()) {
                this.storeFile = storeFile
                storePassword = releaseSigning("storePassword")
                keyAlias = releaseSigning("keyAlias")
                keyPassword = releaseSigning("keyPassword")
            } else {
                // Lets anyone build: such an APK can't update an installed release (another key).
                logger.warn("WARNING: no release keystore (cb2.storeFile in local.properties or CB2_STORE_FILE); " +
                    "release builds are signed with the debug keystore instead.")
                initWith(getByName("debug"))
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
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
    // Debug builds only: the native-player feasibility test (src/debug, NativePlayerSpike.kt).
    // Release builds don't include Media3.
    debugImplementation("androidx.media3:media3-exoplayer:1.11.1")
    debugImplementation("androidx.media3:media3-exoplayer-dash:1.11.1")
    debugImplementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    debugImplementation("androidx.media3:media3-ui:1.11.1")
    testImplementation("junit:junit:4.13.2")
}
