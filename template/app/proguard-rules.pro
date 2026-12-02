# Preserves basic components (Manifest classes)
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Application
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider

# GSON / JSON
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.braziliancorps.xit.** { <fields>; }

# OkHttp / Retrofit (if used)
-dontwarn okhttp3.**
-dontwarn okio.**

# Coroutines
-dontwarn kotlinx.coroutines.**

# Strip verbose/debug/info Log statements, keep errors
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int i(...);
    public static int d(...);
}

# Strip System.out and System.err
-assumenosideeffects class java.io.PrintStream {
    public void print(...);
    public void println(...);
}

# General Obfuscation improvements
-repackageclasses ''
-allowaccessmodification
-overloadaggressively
# Ignore warnings from OkHttp/Retrofit
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

# Aggressive Flattening
-flattenpackagehierarchy ''
