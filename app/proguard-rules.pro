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

# Keep Filament & SceneView JNI bindings
-keep class com.google.android.filament.** { *; }
-dontwarn com.google.android.filament.**
-keep class io.github.sceneview.** { *; }

# Keep WebRTC VAD JNI bindings
-keep class com.konovalov.vad.webrtc.** { *; }

# Keep ONNX Runtime JNI bindings and native interfaces
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Keep TensorFlow Lite and Task Library models & JNI
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**

# Preserve enum names persisted via SharedPreferences (AudioProfile.valueOf)
-keepclassmembers enum com.rohit.voicepause.audio.AudioProfile { *; }

# Uncomment this to preserve the line number information for
# debugging stack traces.
-keepattributes SourceFile,LineNumberTable