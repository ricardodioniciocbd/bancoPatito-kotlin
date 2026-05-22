# ╔══════════════════════════════════════════════════════════════════╗
# ║  ProGuard / R8 rules — Banco Patito                              ║
# ║  OWASP MASWE — Protección contra ingeniería inversa (MASTG-0210) ║
# ╚══════════════════════════════════════════════════════════════════╝
#
# R8 renombra clases, métodos y campos para que JADX/APKTool muestren
# nombres como a.b.c en vez de com.cbd.bancopatitov1.security.SessionManager
# Esto NO es seguridad por oscuridad, es defensa en profundidad.

# Conservar línea de stacktraces (útil para Crashlytics / debug remoto)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ─────────────────────────────────────────────────────────────────────
# Retrofit + OkHttp
# ─────────────────────────────────────────────────────────────────────
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepattributes AnnotationDefault

-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*

-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>

# Mantener anotaciones de OkHttp
-keepattributes *Annotation*
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**

# ─────────────────────────────────────────────────────────────────────
# Gson — los modelos se serializan/deserializan por reflexión, NO pueden ofuscarse
# ─────────────────────────────────────────────────────────────────────
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Mantener los DTO/Models intactos (Gson los lee por reflexión)
-keep class com.cbd.bancopatitov1.data.model.** { *; }

# ─────────────────────────────────────────────────────────────────────
# Kotlin coroutines
# ─────────────────────────────────────────────────────────────────────
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# ─────────────────────────────────────────────────────────────────────
# AndroidX Security (EncryptedSharedPreferences usa Tink internamente)
# ─────────────────────────────────────────────────────────────────────
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**

# ─────────────────────────────────────────────────────────────────────
# RootBeer
# ─────────────────────────────────────────────────────────────────────
-keep class com.scottyab.rootbeer.** { *; }

# ─────────────────────────────────────────────────────────────────────
# Compose / Material — no tocar
# ─────────────────────────────────────────────────────────────────────
-dontwarn androidx.compose.**
