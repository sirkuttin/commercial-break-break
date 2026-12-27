# R8 rules for release builds (see build.gradle.kts).
#
# The app needs none of its own yet: its activities are kept through AndroidManifest.xml and it
# uses no reflection.

# Readable stack traces in crash reports (line numbers kept; the source file name is renamed).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
