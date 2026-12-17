# Keep JNI bridge classes & fields accessed by libapexamp_native.so
-keep class com.labib.apexamp.nativebridge.** { *; }

# Keep Room 3 generated implementations, entities, and DAOs
-keep class com.labib.apexamp.library.db.** { *; }
-keep class * extends androidx.room3.RoomDatabase { *; }

# Keep Kotlin serialization & Media3 session classes
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
