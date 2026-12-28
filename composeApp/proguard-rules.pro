# Vincent release R8 / ProGuard keep rules.
# Enable via composeApp/build.gradle.kts release { isMinifyEnabled = true }.

-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

# --- Kotlin / coroutines / serialization ---
-dontwarn kotlin.**
-dontwarn kotlinx.coroutines.**
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# kotlinx.serialization: keep generated serializers and @Serializable models.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keep,includedescriptorclasses class fr.geoking.vincent.**$$serializer { *; }
-keepclassmembers class fr.geoking.vincent.** {
    *** Companion;
}
-keepclasseswithmembers class fr.geoking.vincent.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# --- AndroidX / Compose / Room ---
-dontwarn androidx.compose.**
-keep class androidx.compose.runtime.** { *; }

# Room entities / DAOs (reflection + generated _Impl).
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keep class fr.geoking.vincent.db.** { *; }
-dontwarn androidx.room.paging.**

# --- Firebase / Play services / credentials ---
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class androidx.credentials.** { *; }

# --- ML Kit barcode + OCR ---
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-dontwarn com.google.mlkit.**

# --- MediaPipe / Gemma (on-device LLM, reflection-heavy) ---
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**

# --- ARCore / SceneView / Filament / BoofCV ---
-keep class com.google.ar.** { *; }
-keep class io.github.sceneview.** { *; }
-keep class com.google.android.filament.** { *; }
-keep class boofcv.** { *; }
-dontwarn com.google.ar.**
-dontwarn io.github.sceneview.**
-dontwarn com.google.android.filament.**
-dontwarn boofcv.**

# --- Coil / OkHttp pulled transitively ---
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn coil.**

# --- osmdroid ---
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# --- Encrypted SharedPreferences (Tink) ---
-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**

# --- RevenueCat / Play Billing ---
# RevenueCat maps JSON onto enum constant names reflectively; a renamed constant
# silently falls back to a default value.
-keepclassmembers enum com.revenuecat.purchases.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers class com.revenuecat.purchases.** implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator CREATOR;
}
-dontwarn com.revenuecat.purchases.**
-dontwarn com.android.billingclient.**

# --- App entry / BuildConfig ---
-keep class fr.geoking.vincent.MainActivity { *; }
-keep class fr.geoking.vincent.BuildConfig { *; }

# Keep enum names used as Room / Firestore string keys.
-keepclassmembers enum fr.geoking.vincent.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    **[] $VALUES;
}

# --- SnakeYAML (pulled transitively; java.beans is not on Android) ---
-dontwarn org.yaml.snakeyaml.**
-dontwarn java.beans.BeanInfo
-dontwarn java.beans.FeatureDescriptor
-dontwarn java.beans.IntrospectionException
-dontwarn java.beans.Introspector
-dontwarn java.beans.PropertyDescriptor
