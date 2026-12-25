# Keep kotlinx.serialization classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.eurekatv.app.model.**$$serializer { *; }
-keepclassmembers class com.eurekatv.app.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.eurekatv.app.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
