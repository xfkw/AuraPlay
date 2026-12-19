# AuraPlay ProGuard / R8 Rules
# Preserves reflection, serialization, Room, Firestore, SMBJ, and Media3 runtime contracts.

-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Keep @Keep annotated classes and members (including Firestore document models)
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Keep Kotlinx Serialization generated serializers & Navigation routes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Firebase Firestore models in com.example.firebase
-keep class com.example.firebase.** { *; }

# Keep SMBJ & BouncyCastle crypto/protocol classes and suppress desktop JVM references
-keep class com.hierynomus.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn com.hierynomus.**
-dontwarn org.bouncycastle.**
-dontwarn org.slf4j.**
-dontwarn javax.naming.**
-dontwarn javax.security.auth.**
-dontwarn javax.management.**
-dontwarn java.lang.management.**
-dontwarn org.ietf.jgss.**
-dontwarn net.engio.mbassy.**

# Keep Jump3r MP3 encoder and suppress javax.sound desktop references
-keep class de.sciss.jump3r.** { *; }
-dontwarn de.sciss.jump3r.**
-dontwarn javax.sound.**

# OkHttp / Okio / Conscrypt / Kotlin Coroutines
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn java.lang.invoke.StringConcatFactory

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Room entities and DAOs
-keep class com.example.data.local.** { *; }
