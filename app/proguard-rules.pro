# Keep Crashlytics stack trace line numbers and obfuscated source attribute.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# App navigation routes and remote Supabase DTOs (@Serializable).
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class kotlinx.serialization.json.** { *; }

-keep,includedescriptorclasses class com.devvardhan.sawal.data.remote.dto.** { *; }
-keep,includedescriptorclasses class com.devvardhan.sawal.navigation.** { *; }

# kotlinx.serialization generated serializers and Companion accessors.
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers,allowobfuscation,allowshrinking class * {
    @kotlinx.serialization.Serializable <methods>;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclasseswithmembers class <1>$serializer { *; }

# supabase-kt & Ktor client engine reflection / ServiceLoader hooks.
-keep class io.github.jan.supabase.** { *; }
-dontwarn io.github.jan.supabase.**
-keep class io.ktor.** { *; }
-keepclassmembers class io.ktor.** { *; }
-dontwarn io.ktor.**
-dontwarn kotlinx.atomicfu.**
-dontwarn org.slf4j.**

# Hilt / Dagger generated components and EntryPoints.
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-dontwarn dagger.hilt.**

# Room database & DAOs.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *

# AndroidX Credential Manager & Google Identity.
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.credentials.**
-dontwarn com.google.android.libraries.identity.googleid.**

# PdfBox-Android & bundled BouncyCastle dependencies.
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# ML Kit bundled text recognition & Play Services tasks.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.tasks.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# Coroutines debugging & JVM platform checks.
-dontwarn kotlinx.coroutines.debug.**
