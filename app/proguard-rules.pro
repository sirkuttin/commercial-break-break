# R8 rules for release builds (see build.gradle.kts).
#
# The app needs few: its activities, service and aliases are kept through AndroidManifest.xml, it
# uses no reflection, and it talks to pages over WebView message listeners (WebViewCompat.
# addWebMessageListener), not @JavascriptInterface objects, so no method has to keep its name for
# JavaScript. Media3 and AndroidX ship their own consumer rules.

# Readable stack traces in crash reports (line numbers kept; the source file name is renamed).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kept should @JavascriptInterface ever be used: a renamed method would vanish from the page.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
