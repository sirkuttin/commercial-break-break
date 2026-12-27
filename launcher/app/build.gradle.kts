import java.util.Properties

plugins {
    id("com.android.application")
}

val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

/** A release signing setting: launcher.<name> in local.properties, else the LAUNCHER_<NAME> environment variable. */
fun releaseSigning(name: String): String? =
    localProperties.getProperty("launcher.$name")
        ?: System.getenv("LAUNCHER_" + name.replace(Regex("([A-Z])"), "_$1").uppercase())

android {
    namespace = "com.commercialbreakbreak.launcher"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.commercialbreakbreak.launcher"
        // 25 (Android 7.1) so Fire OS 6 boxes (Fire TV Stick 4K, 1st generation) can run it.
        minSdk = 25
        targetSdk = 36
        versionCode = 3
        versionName = "0.9.1"
        // Testing the launcher's own update (docs/development.md): -PtestVersion=0.9.1 -PtestVersionCode=99
        // builds this same app as another version. Never used for a release (tools/release.ps1 reads the lines above).
        (findProperty("testVersion") as String?)?.let { versionName = it }
        (findProperty("testVersionCode") as String?)?.let { versionCode = it.toInt() }
        // No native code, so one APK runs on every TV, 64-bit and 32-bit ARM alike.

        // What the TV's accessibility settings say about the Home button's service.
        resValue("string", "home_button_description",
            "Opens Commercial Break Launcher when you press Home. It never reads what is on your screen.")
    }

    buildFeatures {
        resValues = true
    }

    // Unit tests run off a device: Android's own classes answer with nothing instead of throwing.
    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // Release signing: the keystore and its passwords come from local.properties
    // (launcher.storeFile, launcher.storePassword, launcher.keyAlias, launcher.keyPassword) or the
    // environment (LAUNCHER_STORE_FILE, ...), never from the repo, as in Commercial Break². Android
    // only installs an update signed with the same key, so once a release is out the key must
    // never change, and it needs a backup of its own (see docs/development.md, Signing).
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
                logger.warn("WARNING: no release keystore (launcher.storeFile in local.properties or " +
                    "LAUNCHER_STORE_FILE); release builds are signed with the debug keystore instead.")
                initWith(getByName("debug"))
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // Android has org.json built in; off a device the tests need a real one.
    testImplementation("org.json:json:20250517")
}
