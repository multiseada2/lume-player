# Keep Room & Serialization models
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
