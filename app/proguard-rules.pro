# Core Java / Kotlin reflection attributes for Retrofit & Kotlinx Serialization
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# Keep all VSMOV network DTOs, custom KSerializers, and Retrofit service interface
-keep class com.busmovie.app.core.network.** { *; }
-keep class com.busmovie.app.core.model.** { *; }

# Keep Room database & entities
-keep class com.busmovie.app.core.data.local.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }

# Kotlinx Serialization
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class com.busmovie.app.**$$serializer { *; }
-keepclassmembers class com.busmovie.app.** {
    *** Companion;
}
-keepclassmembers class com.busmovie.app.**$Companion {
    *** serializer(...);
}
-dontwarn kotlinx.serialization.**

# Retrofit & OkHttp
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
