# AdBerry keeps no reflective entry points of its own.
-dontwarn org.chromium.**

# ---------------------------------------------------------------- media engine
# youtubedl-android starts a bundled Python process and parses its JSON with
# Jackson. Keep the wrapper and its reflection targets intact.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keepclassmembers class * {
    @com.fasterxml.jackson.annotation.* <fields>;
}
-keep class kotlin.** { *; }
-keep class kotlin.jvm.functions.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions

-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.io.**
-dontwarn org.apache.commons.lang3.**
-dontwarn org.slf4j.**
-dontwarn java.beans.**
-dontwarn javax.xml.**
-dontwarn org.w3c.dom.**
-dontwarn org.xml.sax.**
