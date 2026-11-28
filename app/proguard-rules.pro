# TrueDay Release R8 / ProGuard Rules

# Preserve source file & line numbers for clear crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.elisha.trueday.app.data.backup.**$$serializer { *; }
-keep,includedescriptorclasses class com.elisha.trueday.app.domain.model.**$$serializer { *; }
-keep,includedescriptorclasses class com.elisha.trueday.app.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.elisha.trueday.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.elisha.trueday.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room Database
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Dagger / Hilt
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * {
    @javax.inject.Inject <init>(...);
}

# WorkManager Workers (instantiated via reflection)
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.CoroutineWorker
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# AndroidX Biometric
-keep class androidx.biometric.** { *; }
