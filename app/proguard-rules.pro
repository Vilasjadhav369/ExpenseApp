# RupeeLedger ProGuard / R8 Keep Rules

# Preserve line numbers for readable crash diagnostics without exposing source paths
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlin Serialization (BackupPayload, EncryptedBackupEnvelope, Navigation routes)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.backup.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.data.db.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room Database & Generated Implementations
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class com.example.data.db.** { *; }
-keep @androidx.room.Dao interface com.example.data.db.** { *; }
-dontwarn androidx.room.paging.**

# WorkManager CoroutineWorkers (instantiated via reflection)
-keep class com.example.backup.** extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# AndroidX Security Crypto & Google Tink (EncryptedSharedPreferences)
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite {
    <fields>;
}
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# AndroidX Biometric
-keep class androidx.biometric.** { *; }

# Vico Charts
-dontwarn com.patrykandpatrick.vico.**
