# Add project specific ProGuard rules here.
# Keep Kotlinx Serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.knotit.app.**$$serializer { *; }
-keepclassmembers class com.knotit.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.knotit.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
