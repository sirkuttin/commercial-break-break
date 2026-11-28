plugins {
    id("com.android.application") version "9.5.3" apply false
    // Overrides the Kotlin compiler built into AGP: GeckoView's kotlin-stdlib needs 2.4.
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
}
