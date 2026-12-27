# Keep kotlinx.serialization classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.magpie.mobile.data.**$$serializer { *; }
-keepclassmembers class com.magpie.mobile.data.** { *** Companion; }
-keepclasseswithmembers class com.magpie.mobile.data.** { kotlinx.serialization.KSerializer serializer(...); }
