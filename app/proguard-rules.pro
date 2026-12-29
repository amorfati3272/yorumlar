# R8 / ProGuard optimization rules for Yorumlar release builds
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*
-renamesourcefileattribute SourceFile

# Room entities, DAOs, and generated database classes
-keep class com.example.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-dontwarn androidx.room.paging.**

# ViewModels instantiated via reflection
-keep class com.example.ui.viewmodel.YorumlarViewModel {
    public <init>(android.app.Application);
}
-keep class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}

# WorkManager workers instantiated via reflection
-keep class com.example.worker.CommentMonitorWorker { *; }
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Firebase AI Logic & App Check
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.recaptcha.**

# Kotlin Serialization (used internally by Firebase AI Logic / Ktor)
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class **$Companion {
    *** serializer(...);
}
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-dontwarn kotlinx.serialization.**

# OkHttp / Jsoup / Coil
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.jsoup.**
-keepclassmembers class org.jsoup.nodes.** { *; }

# Keep enum values() / valueOf() for rememberSaveable enums
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Strip debug Log.d / Log.v calls in release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
