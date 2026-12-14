# Room Database & Entities
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep @androidx.room.Entity class * { *; }

# Kotlinx Serialization (LumeSettings, Backup models, JSON serializers)
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keep,includedescriptorclasses class com.joao.lume.data.settings.**$$serializer { *; }
-keep,includedescriptorclasses class com.joao.lume.data.backup.**$$serializer { *; }
-keepclassmembers class com.joao.lume.data.settings.** {
    *** Companion;
}
-keepclassmembers class com.joao.lume.data.backup.** {
    *** Companion;
}
-keepclasseswithmembers class com.joao.lume.data.settings.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.joao.lume.data.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontnote kotlinx.serialization.AnnotationsKt

# Media3 / ExoPlayer / OkHttp optional platform annotations
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
