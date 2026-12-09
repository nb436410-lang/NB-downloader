# NB Downloader – ProGuard / R8 Keep Rules

# Keep Kotlin Serialization routes and models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.nb.downloader.**$$serializer { *; }
-keepclassmembers class com.nb.downloader.** {
    *** Companion;
}
-keepclasseswithmembers class com.nb.downloader.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room entities and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep WorkManager Workers
-keepclassmembers class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Media3 ExoPlayer HLS & track selection
-dontwarn androidx.media3.**
-keep class androidx.media3.exoplayer.hls.** { *; }

# Keep line numbers for crash debugging
-keepattributes SourceFile,LineNumberTable
