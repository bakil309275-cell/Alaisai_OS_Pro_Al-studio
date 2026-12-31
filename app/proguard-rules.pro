# ==============================================================================
# Alaisai OS Pro Native — R8 / ProGuard Rules
# ==============================================================================

# --- Attributes required by Retrofit, kotlinx.serialization, Room, and Tink ---
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature, Exceptions

# --- kotlinx.serialization (all app, core, and feature modules) ---
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.bakil309275.alaisai.**$$serializer { *; }
-keepclassmembers class io.github.bakil309275.alaisai.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.bakil309275.alaisai.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# --- Retrofit & OkHttp ---
-keep interface io.github.bakil309275.alaisai.core.network.api.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**

# --- Room Database & generated implementations ---
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep @androidx.room.Entity class io.github.bakil309275.alaisai.** { *; }
-keep class io.github.bakil309275.alaisai.core.database.**_Impl { *; }

# --- Google Tink & shaded protobuf-lite (AES256_GCM keyset serialization) ---
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite {
    <fields>;
}
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# --- Hilt / Dagger entry points & Firebase Messaging Service ---
-keep class io.github.bakil309275.alaisai.fcm.AlaisaiFirebaseMessagingService { *; }

# --- WebView JavaScript bridge methods ---
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# --- Coroutines / Robolectric / optional compile-only annotations ---
-dontwarn org.jetbrains.annotations.**
-dontwarn kotlinx.coroutines.debug.**
