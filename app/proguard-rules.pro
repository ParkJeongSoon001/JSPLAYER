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
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Media3 (ExoPlayer) Dynamic Factory & FFmpeg reflection keep rules
# (HLS/DASH/RTSP factories are already kept by androidx.media3:media3-exoplayer consumer rules)
-keep class androidx.media3.exoplayer.source.ProgressiveMediaSource$Factory { *; }
-keep class androidx.media3.exoplayer.source.DefaultMediaSourceFactory { *; }
-keep class androidx.media3.decoder.ffmpeg.FfmpegLibrary {
    static androidx.media3.common.util.LibraryLoader LOADER;
    public static boolean isAvailable();
    public static boolean supportsFormat(java.lang.String);
    private static boolean ffmpegHasDecoder(java.lang.String);
}
-keep class androidx.media3.decoder.ffmpeg.ExperimentalFfmpegVideoRenderer { *; }
-keepclassmembers class androidx.media3.common.util.LibraryLoader {
    private boolean isLoaded;
    private boolean failed;
}

# JUPnP DLNA & Jetty keep rules
# (org.jupnp.** is already covered by org.jupnp:org.jupnp.android consumer rules)
-keep class org.eclipse.jetty.util.log.** { *; }
-keep class * implements org.eclipse.jetty.http.HttpFieldPreEncoder { *; }

# LibVLC keep rules (JNI callbacks)
-keep class org.videolan.libvlc.** { *; }

# NanoHTTPD keep rules
-keep class fi.iki.elonen.** { *; }

# SMB (jCIFS-NG) keep rules
# (WebDAV/Sardine is already covered by sardine-android consumer rules)
-keep class jcifs.** { *; }

# SSHJ & BouncyCastle keep rules
-keep class com.hierynomus.** { *; }
-keep class net.schmizz.** { *; }
# BouncyCastleProvider loads JCA/JCE algorithm providers via Class.forName;
# allow R8 to shrink/optimize/obfuscate unused packages (e.g., pqc, oer, cms, crypto, asn1, math).
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.jcajce.provider.** { *; }

# MSAL (OneDrive) is already covered by com.microsoft.identity.client:msal consumer rules.

# Google Drive API uses reflection to instantiate JSON error and response models.
# Keep the error model (including nested details classes) and generated Drive models
# intact so R8 cannot remove/rename their no-arg constructors or @Key-backed fields.
-keep class com.google.api.client.googleapis.json.GoogleJsonError { *; }
-keep class com.google.api.client.googleapis.json.GoogleJsonError$* { *; }
-keep class com.google.api.services.drive.model.** { *; }
-keepclassmembers class * {
    @com.google.api.client.util.Key <fields>;
}

# OkHttp & Coroutines dontwarn rules
# (OkHttp 4.12.0 ships its own official okhttp3.pro consumer rules)
-dontwarn okhttp3.**
-dontwarn org.xmlpull.v1.**
-dontwarn com.sun.net.httpserver.**
-dontwarn edu.umd.cs.findbugs.**
-dontwarn java.awt.**
-dontwarn java.beans.**
-dontwarn java.lang.management.**
-dontwarn javax.imageio.**
-dontwarn javax.naming.**
-dontwarn javax.security.auth.**
-dontwarn org.eclipse.jetty.jmx.**
-dontwarn org.ietf.jgss.**
-dontwarn org.osgi.**
-dontwarn sun.security.x509.**
-dontwarn com.google.auto.value.AutoValue
-dontwarn com.microsoft.device.display.**

-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
