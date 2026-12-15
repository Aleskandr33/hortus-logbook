# Gardez les informations de ligne pour le débogage des stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Règles générales (limitées aux attributs réellement nécessaires)
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes Exceptions

# Règles pour Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-dontwarn androidx.room.paging.**

# Règles pour Kotlin Serialization
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.hortusapp.hortuslogbook.**$$serializer { *; }
-keepclassmembers class com.hortusapp.hortuslogbook.** {
    *** Companion;
}
-keepclasseswithmembers class com.hortusapp.hortuslogbook.** {
    kotlinx.serialization.KSerializer serializer(...);
}
# Conserver les classes @Serializable pour que la sérialisation fonctionne
-keepclassmembers @kotlinx.serialization.Serializable class com.hortusapp.hortuslogbook.** {
    static com.hortusapp.hortuslogbook.$$serializer INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# Règles pour Firebase (ciblées)
-keep class com.google.firebase.crashlytics.** { *; }
-keep class com.google.firebase.analytics.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-dontwarn com.google.firebase.**

# Règles pour iText
-keep class com.itextpdf.text.pdf.** { *; }
-keep class com.itextpdf.text.Document { *; }
-keep class com.itextpdf.text.Paragraph { *; }
-keep class com.itextpdf.text.Font { *; }
-keep class com.itextpdf.text.Element { *; }
-dontwarn com.itextpdf.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# Règles pour Glide
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule {
    <init>(...);
}
-keep public enum com.bumptech.glide.load.ImageHeaderParser$** {
    **[] $VALUES;
    public *;
}
-dontwarn com.bumptech.glide.load.resource.bitmap.VideoDecoder

# Règles pour MPAndroidChart
-keep class com.github.mikephil.charting.** { *; }
-dontwarn com.github.mikephil.charting.**

# Règles pour Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    @kotlin.jvm.Volatile <fields>;
}

# Logs de débogage retirés de la version publiée (les avertissements et erreurs restent)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
