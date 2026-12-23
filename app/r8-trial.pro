# The compact build (`-Pr8`): R8 leaves out the code that's never called in Aurix's own classes and in the libraries made
# for it (AndroidX, Kotlin, Coil, OkHttp, Guava), which bring their own rules for what must stay. The ordinary release
# stays whole until the owner says otherwise.
# Every other library stays exactly as it ships: NewPipe Extractor, Rhino, jsoup, ONNX Runtime, Haze, Kuromoji... are kept
# whole, since NewPipe Extractor and Rhino find their classes by reflection. Nothing is renamed (names are stored in
# settings and backups, and stack traces in crash logs stay readable).
-dontobfuscate
-keepattributes *
-keep class !com.aurix.**,!androidx.**,!kotlin.**,!kotlinx.**,!coil3.**,!okhttp3.**,!okio.**,!com.google.common.** { *; }
-keep interface !com.aurix.**,!androidx.**,!kotlin.**,!kotlinx.**,!coil3.**,!okhttp3.**,!okio.**,!com.google.common.** { *; }

# Aurix's settings keys are listed by reflection (SettingsRepository.allKeyNames, used by LookTest).
-keepclassmembers class com.aurix.studio.data.prefs.K { *; }

# Kept libraries refer to classes that aren't on Android (desktop Java, optional extras); they're never loaded.
-ignorewarnings
