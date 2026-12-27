# Keep kotlinx.serialization DTOs
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.bakil309275.alaisai.core.network.model.**$$serializer { *; }
-keepclassmembers class io.github.bakil309275.alaisai.core.network.model.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.bakil309275.alaisai.core.network.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Retrofit & OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Signature, Exceptions
