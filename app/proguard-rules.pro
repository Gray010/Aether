# Readable crash reports matter more here than hiding names.
-dontobfuscate

# Called from native code (mpv) or found by name at run time (SMB: crypto providers, message handlers).
-keep class dev.jdtech.mpv.** { *; }
-keep class com.hierynomus.** { *; }
-keep class org.bouncycastle.** { *; }
-keep class net.engio.** { *; }
-dontwarn javax.el.**
-dontwarn javax.naming.**
-dontwarn org.ietf.jgss.**
-dontwarn sun.security.x509.**
-dontwarn org.slf4j.impl.**
