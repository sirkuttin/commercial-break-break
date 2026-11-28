import java.net.URI

plugins {
    id("com.android.application")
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
        versionCode = 1
        versionName = "0.1"
    }

    // One APK per CPU type rather than one with every ABI: GeckoView's native libraries are ~80 MB
    // per ABI. 64-bit ARM covers the Shield; many cheaper TV boxes (e.g. onn 4K Pro) are 32-bit only.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    androidResources {
        // The default patterns also drop asset folders starting with "_", which removes
        // uBlock Origin's _locales folder and stops it loading. Same list without "<dir>_*".
        ignoreAssetsPatterns.clear()
        ignoreAssetsPatterns += listOf("!.svn", "!.git", "!.ds_store", "!*.scc", ".*", "!CVS", "!thumbs.db", "!picasa.ini", "!*~")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("org.mozilla.geckoview:geckoview:161.0.20261118180411")
}

// uBlock Origin (GPL-3.0, https://github.com/gorhill/uBlock) is bundled as a built-in extension.
// It is fetched from addons.mozilla.org at build time rather than committed; bump the version here.
val uBlockOriginVersion = "1.77.4"
val uBlockOriginUrl = "https://addons.mozilla.org/firefox/downloads/file/5316374/ublock_origin-$uBlockOriginVersion.xpi"

abstract class UnpackExtension : DefaultTask() {
    @get:Input abstract val url: Property<String>
    @get:Input abstract val extensionName: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty
    @get:Inject abstract val archives: ArchiveOperations
    @get:Inject abstract val files: FileSystemOperations

    @TaskAction
    fun unpack() {
        val xpi = temporaryDir.resolve("extension.xpi")
        URI(url.get()).toURL().openStream().use { input -> xpi.outputStream().use { input.copyTo(it) } }
        files.sync {
            from(archives.zipTree(xpi))
            into(outputDir.dir("extensions/${extensionName.get()}"))
        }
    }
}

val unpackUBlockOrigin = tasks.register<UnpackExtension>("unpackUBlockOrigin") {
    url = uBlockOriginUrl
    extensionName = "ublock"
    outputDir = layout.buildDirectory.dir("generated/ublock")
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(unpackUBlockOrigin, UnpackExtension::outputDir)
    }
}
