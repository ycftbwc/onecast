-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# kotlinx.serialization (all app packages: DTOs + models)
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.onecast.app.**$$serializer { *; }
-keepclassmembers class com.onecast.app.** {
    *** Companion;
}
-keep @kotlinx.serialization.Serializable class com.onecast.app.** { *; }

# Room entities & DB
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Media3 & OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-keep class androidx.media3.** { *; }
