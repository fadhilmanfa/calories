# R8 keep rules for the libraries that reflect over their own classes.
# Compose, Room and Ktor ship consumer rules; these cover the gaps and the app's serialized models.

# kotlinx.serialization: generated serializers and their Companions.
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.muhammadfadhil0.calories.**$$serializer { *; }
-keepclassmembers class com.muhammadfadhil0.calories.** {
    *** Companion;
}
-keepclasseswithmembers class com.muhammadfadhil0.calories.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.jan.supabase.**$$serializer { *; }
-keepclassmembers class io.github.jan.supabase.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.jan.supabase.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room opens the generated database implementation by name.
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}

# Supabase auth providers are picked by class name.
-keep class io.github.jan.supabase.auth.providers.** { *; }

# Anthropic SDK ships its own rules; these keep the JSON models Jackson reflects over.
-keep class com.anthropic.models.** { *; }
-keepclassmembers class * {
    @com.fasterxml.jackson.annotation.JsonProperty <fields>;
}
-dontwarn com.fasterxml.jackson.**

# Compose ships its own consumer rules; silence optional desktop/artifacts references.
-dontwarn androidx.compose.**

# Ktor/OkHttp optional dependencies that are absent on Android.
-dontwarn org.slf4j.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Java 8 reflection types used by the Anthropic SDK's JSON schema generator; not on every minSdk.
-dontwarn java.lang.reflect.AnnotatedType
-dontwarn java.lang.reflect.AnnotatedParameterizedType

# ML Kit creates its registrars by reflection (no-arg constructor). R8 full mode strips that
# constructor because firebase-components' own rule keeps only the class, so the camera's
# ImageLabeling.getClient() crashed with a NullPointerException in release builds.
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}

# ML Kit creates its registrars by reflection (no-arg constructor). R8 full mode strips that
# constructor because firebase-components' own rule keeps only the class, so the camera's
# ImageLabeling.getClient() crashed with a NullPointerException in release builds.
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}
