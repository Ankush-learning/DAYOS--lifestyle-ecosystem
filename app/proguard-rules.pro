# DAYOS ProGuard rules
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Kotlinx Serialization
-keepattributes Signature, InnerClasses, EnclosingMethod
-keep,includedescriptorclasses class com.dayos.**$$serializer { *; }
-keepclassmembers class com.dayos.** {
    *** Companion;
}
-keepclasseswithmembers class com.dayos.** {
    kotlinx.serialization.KSerializer serializer(...);
}
