# Keep MediaExtractor / MediaMuxer related classes
-keep class android.media.** { *; }

# Keep data classes used with Intent extras / serialization
-keepclassmembers class com.videosplitter.pro.splitter.NamingConfig { *; }
-keepclassmembers class com.videosplitter.pro.splitter.SplitProgress { *; }
-keepclassmembers class com.videosplitter.pro.splitter.SplitResult { *; }
-keepclassmembers class com.videosplitter.pro.util.VideoInfo { *; }

# Kotlin
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**
-keepclassmembers class **$WhenMappings { *; }

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

-dontwarn androidx.compose.**

# Remove debug logging in release
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
