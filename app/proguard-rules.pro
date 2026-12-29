# Reglas de ofuscación para FINANZAS IGLESIA

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.finanzasiglesia.data.entities.**$$serializer { *; }
-keepclassmembers class com.finanzasiglesia.data.entities.** {
    *** Companion;
}
-keepclasseswithmembers class com.finanzasiglesia.data.entities.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.finanzasiglesia.data.**$$serializer { *; }
-keepclassmembers class com.finanzasiglesia.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.finanzasiglesia.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Hilt
-keep class dagger.hilt.** { *; }

# PDF / exportación
-keep class com.finanzasiglesia.data.export.** { *; }
