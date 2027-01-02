# Keep data models & generic signatures for Gson and Firestore under R8 full mode
-keep class io.github.karamegy.omda.data.Models { *; }
-keep class io.github.karamegy.omda.data.Models$** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

# Keep Gson TypeToken subclasses (used in LocalCache)
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep Glide & ZXing reflective components safely
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule {
    <init>(...);
}
-keep public enum com.bumptech.glide.load.ImageHeaderParser$** {
    **[] $VALUES;
    public *;
}
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
