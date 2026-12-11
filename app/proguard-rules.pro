# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.jotam.aura.** {
    *** Companion;
}
-keepclasseswithmembers class com.jotam.aura.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Coil
-dontwarn okhttp3.**
-dontwarn okio.**
