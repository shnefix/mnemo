# kotlinx.serialization (navigation routes, backups, deck settings)
-keepattributes *Annotation*, InnerClasses, Signature
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.mnemo.**$$serializer { *; }
-keepclassmembers class app.mnemo.** { *** Companion; }
-dontwarn org.slf4j.**
# Credential Manager loads the Play Services provider by reflection.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }

# Anthropic Java SDK (Photo to cards): Jackson builds its request/response models by reflection.
# Only what Photo to cards uses (the SDK jar is ~40 MB; the beta/agents models are left to R8).
-keep class com.anthropic.core.** { *; }
-keep class com.anthropic.client.** { *; }
-keep class com.anthropic.errors.** { *; }
-keep class com.anthropic.models.messages.** { *; }
-keep class com.anthropic.models.ErrorObject** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, EnclosingMethod
-dontwarn com.anthropic.**
-dontwarn com.fasterxml.jackson.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn kotlin.reflect.jvm.internal.**
-dontwarn java.beans.**
# Schema generation from classes (unused: the app passes its own schema) needs Java 8 reflection types.
-dontwarn java.lang.reflect.AnnotatedType
-dontwarn java.lang.reflect.AnnotatedParameterizedType
-dontwarn com.github.victools.**
