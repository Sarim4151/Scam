# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
-renamesourcefileattribute SourceFile

-repackageclasses

# Keep JNI used classes
-keep class com.hinnka.mycamera.raw.DngRawData {
    <init>(...);
    *;
}

# Keep native methods and their classes
-keepclasseswithmembernames class * {
    native <methods>;
}

# Suppress R8 warnings for compile-time-only annotation processor classes (AutoValue / JavaPoet)
-dontwarn javax.lang.model.**
-dontwarn com.google.auto.value.processor.**
-dontwarn autovalue.shaded.**

# Keep ML / native runtime libraries safe under R8 minification
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn com.google.ai.edge.litert.**
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.hinnka.mycamera.raw.SpectralFilmTuning { *; }
-keep enum com.hinnka.mycamera.raw.SpectralDyeOrder { *; }

# Keep Gson generic signatures, annotations, and @SerializedName fields safe under R8
-keepattributes Signature
-keepattributes *Annotation*
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.tencent.bugly.** { *; }
-dontwarn com.tencent.bugly.**

