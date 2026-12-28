# ProGuard / R8 rules for FARU AI release APK builds

# Preserve line numbers for readable crash stack traces
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Preserve @Keep annotated classes and members (including Firestore POJO models)
-keep @androidx.annotation.Keep class * { *; }
-keepclasseswithmembers class * {
    @androidx.annotation.Keep <methods>;
}
-keepclasseswithmembers class * {
    @androidx.annotation.Keep <fields>;
}

# Preserve Firestore data model classes used for toObject() deserialization
-keep class com.example.data.** { *; }

# Keep Firebase, Google Play Services, Credential Manager, and App Check annotations
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-dontwarn androidx.credentials.**
-dontwarn com.google.android.libraries.identity.googleid.**

# Keep Google Identity / Credential Manager reflection targets
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
