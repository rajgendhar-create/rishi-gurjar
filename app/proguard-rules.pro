# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Preserve Firestore @IgnoreExtraProperties document models for reflection deserialization
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*
-keep class com.example.data.cloud.** { *; }
-keepclassmembers class com.example.data.cloud.** { *; }

# Preserve Room entities, DAOs, and TypeConverters
-keep class com.example.data.local.** { *; }
-keepclassmembers class com.example.data.local.** { *; }

# Preserve domain and AI booking models
-keep class com.example.model.** { *; }
-keep class com.example.viewmodel.VoiceBookingExtraction { *; }
-keep class com.example.viewmodel.LiveBookingContextSnapshot { *; }
-keep class com.example.viewmodel.LiveFleetCarContext { *; }
-keep class com.example.viewmodel.VerifiedChatBookingProposal { *; }

# Preserve Firebase AI Logic & App Check serialization
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }

# Preserve Credential Manager & Google Identity Services
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.credentials.**

# Preserve Room Runtime & SQLite generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class *

# Preserve Moshi, Retrofit & OkHttp
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-keep @com.squareup.moshi.JsonClass class * { *; }
-keepclassmembers class * {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

# Preserve Coroutines & Kotlin Serialization metadata
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# Preserve line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable

