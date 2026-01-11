# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Uncomment this to preserve the line number information for
# debugging stack traces.
-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
-renamesourcefileattribute SourceFile

# Keep Kotlin classes and methods
-keep class kotlin.** { *; }
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**
-keepclassmembers class **$WhenMappings {
    <fields>;
}
-keepclassmembers class kotlin.Metadata {
    public <methods>;
}
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    static void checkParameterIsNotNull(java.lang.Object, java.lang.String);
    static void checkNotNull(java.lang.Object);
    static void checkNotNull(java.lang.Object, java.lang.String);
}

# Keep Kotlin coroutines
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# Keep Room database classes
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class *
-keep class * extends androidx.room.RoomDatabase {
    <init>();
    <fields>;
}
-keep class androidx.room.** { *; }
-dontwarn androidx.room.**

# Keep Gson classes
-keep class com.google.gson.** { *; }
-keep class com.google.gson.examples.android.model.** { <fields>; }
-keep @com.google.gson.annotations.SerializedName class * { <fields>; }
-dontwarn com.google.gson.**

# Keep annotation classes
-keep class * extends java.lang.annotation.Annotation { *; }
-keep @androidx.annotation.Keep class * { *; }
-keep @kotlinx.parcelize.Parcelize class * { *; }

# Keep data classes
-keepclassmembers class * extends kotlin.Unit {
    <fields>;
}
-keepclassmembers class **$Companion {
    <fields>;
    <methods>;
}

# Keep ViewModels and LiveData
-keep class * extends androidx.lifecycle.ViewModel { *; }
-keep class * extends androidx.lifecycle.AndroidViewModel { *; }
-keep class androidx.lifecycle.** { *; }
-dontwarn androidx.lifecycle.**

# Keep Navigation components
-keep class androidx.navigation.** { *; }
-dontwarn androidx.navigation.**

# Keep Material Design components
-keep class com.google.android.material.** { *; }
-dontwarn com.google.android.material.**

# Keep MPAndroidChart
-keep class com.github.mikephil.charting.** { *; }
-dontwarn com.github.mikephil.charting.**

# Keep DataStore
-keep class androidx.datastore.** { *; }
-dontwarn androidx.datastore.**

# Keep WorkManager
-keep class androidx.work.** { *; }
-dontwarn androidx.work.**

# Keep application class
-keep class alie.TrafficMonitorApplication { *; }

# Keep service classes
-keep class alie.services.** { *; }

# Keep utility classes
-keep class alie.utils.** { *; }

# Keep model classes
-keep class alie.data.model.** { *; }

# Keep UI classes (basic keep for fragments and activities)
-keep class alie.ui.** { *; }

# Keep Parcelable classes
-keep class * implements android.os.Parcelable {
  public static final android.os.Parcelable$Creator *;
}

# Keep Serializable classes
-keep class * implements java.io.Serializable { *; }

# Keep enum classes
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep native methods
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep custom Application class
-keep public class alie.TrafficMonitorApplication

# Keep all classes with @Keep annotation
-keep @androidx.annotation.Keep class *
-keep @androidx.annotation.Keep class * { *; }

# Keep all classes with @Parcelize annotation
-keep @kotlinx.parcelize.Parcelize class *
-keep @kotlinx.parcelize.Parcelize class * { *; }

# Missing rules from R8
-dontwarn javax.lang.model.element.Modifier