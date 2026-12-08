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

/**
 * The phone icons' shortcuts (res/xml/shortcuts_*.xml) for an app whose id isn't the classes'
 * package (the newUser build): a copy of each with android:targetPackage set to that id. Android
 * reads targetPackage as written (a string resource there stays "@2131492865"), so each such
 * build gets its own copies, which take the place of main's.
 */
abstract class ShortcutsForAppId : DefaultTask() {
    @get:InputFiles abstract val shortcuts: ConfigurableFileCollection
    @get:Input abstract val appId: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val xml = outputDir.get().dir("xml").asFile.apply { deleteRecursively(); mkdirs() }
        val classes = "android:targetPackage=\"com.commercialbreakbreak.app\""
        for (file in shortcuts.files) {
            val text = file.readText()
            check(classes in text) { "${file.name} has no $classes" }
            File(xml, file.name).writeText(text.replace(classes, "android:targetPackage=\"${appId.get()}\""))
        }
    }
}

android {
    namespace = "com.commercialbreakbreak.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.commercialbreakbreak.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 17
        versionName = "0.9.7"
        // No ABI filter or per-ABI split: without GeckoView the app has no native code, so one APK
        // runs on every TV, 64-bit (Shield) and 32-bit ARM (onn 4K Pro) alike.

        // The names the launcher shows (AndroidManifest.xml); newUser builds change them (see below).
        manifestPlaceholders["appLabel"] = "Commercial Break²"
        manifestPlaceholders["labelSuffix"] = ""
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
        // debug: as it always was, the same app (com.commercialbreakbreak.app), so `adb install -r`
        // puts it over the installed app and keeps its sign-ins (when signed with the same key).

        // newUser: a debug build as a separate app (com.commercialbreakbreak.app.test, "CB² test"),
        // installed next to the real one with nothing signed in, for testing what a new user sees
        // (first run, choosing services, linking, permissions). ./gradlew assembleNewUser.
        // Code that names the app's own components uses the classes' package
        // (com.commercialbreakbreak.app), never packageName (see Device.component).
        create("newUser") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".test"
            manifestPlaceholders["appLabel"] = "CB² test"
            manifestPlaceholders["labelSuffix"] = " test"
            // Libraries have no newUser variant: use their debug one.
            matchingFallbacks += "debug"
        }
        release {
            // R8 shrinks the release build (Media3 alone is about 3 MB unshrunk). The app uses no
            // reflection; Media3 and AndroidX bring their own keep rules; proguard-rules.pro has the
            // app's few (see there). Debug builds aren't shrunk.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Unit tests run the app's parsers off a device: android.util.Log calls in them (PlutoAds) do
    // nothing there instead of failing.
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

// The newUser build's own copies of the shortcuts, naming its app id (see ShortcutsForAppId).
androidComponents {
    onVariants(selector().withBuildType("newUser")) { variant ->
        val shortcuts = tasks.register<ShortcutsForAppId>("${variant.name}Shortcuts") {
            this.shortcuts.from(fileTree("src/main/res/xml") { include("shortcuts_*.xml") })
            appId.set(variant.applicationId)
        }
        variant.sources.res?.addGeneratedSourceDirectory(shortcuts, ShortcutsForAppId::outputDir)
    }
}

dependencies {
    // Document-start page scripts (WebViewCompat.addDocumentStartJavaScript).
    implementation("androidx.webkit:webkit:1.18.0")
    // Pluto TV's native HD player (PlutoPlayerActivity): Media3's player, DASH and Widevine, and its
    // video surface and subtitle view (the controls are the app's own).
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    // The app's player's media session (NativePlayerSession): the media notification, lock screen,
    // headset and Bluetooth controls, and background play on phones (NativePlaybackService).
    implementation("androidx.media3:media3-session:1.11.1")
    testImplementation("junit:junit:4.13.2")
    // The real org.json for unit tests (Android's is a stub off a device).
    testImplementation("org.json:json:20250517")
}
