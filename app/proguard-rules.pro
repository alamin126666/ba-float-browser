# ==============================================================================
# BA Float Browser - R8 Optimization, Obfuscation & Protection Rules
# ==============================================================================

# Obfuscate package names into a flat root package and hide original source filenames
-repackageclasses 'o'
-allowaccessmodification
-renamesourcefileattribute SourceFile
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*,InnerClasses,EnclosingMethod

# Remove verbose/debug logging calls in Release APK
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int i(...);
    public static int d(...);
    public static int w(...);
}

# Android Application, Activity, Services, and FileProvider entry points
-keep public class com.example.FloatBrowserApplication
-keep public class com.example.MainActivity
-keep public class com.example.services.FloatingWindowService
-keep public class com.example.services.MediaPlaybackService
-keep class androidx.core.content.FileProvider { *; }

# Keep @Serializable Navigation routes & Kotlin Serialization generated serializers
-keepattributes RuntimeVisibleAnnotations,RuntimeInvisibleAnnotations
-keepclassmembers class com.example.core.navigation.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.core.navigation.**$$serializer { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class kotlinx.serialization.** { *; }

# Keep Room Database, Entities, DAOs, and generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep class com.example.core.database.** { *; }
-keep class com.example.data.models.** { *; }
-dontwarn androidx.room.paging.**

# Keep WebView Clients and custom views used in FloatingWindowService
-keepclassmembers class * extends android.webkit.WebViewClient {
    <methods>;
}
-keepclassmembers class * extends android.webkit.WebChromeClient {
    <methods>;
}
-keepclassmembers class com.example.services.FloatingWindowService$* {
    <methods>;
}

# Keep Biometric, Media3, DataStore, and Lifecycle reflection targets
-keep class androidx.biometric.** { *; }
-keep class androidx.media3.** { *; }
-keep class androidx.datastore.** { *; }
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# Keep Kotlin Coroutines Main dispatcher & Flow infrastructure
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
