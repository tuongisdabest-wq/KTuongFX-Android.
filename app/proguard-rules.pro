-keepattributes *Annotation*, InnerClasses, Signature, Exceptions, EnclosingMethod
-dontnote kotlinx.serialization.**

# kotlinx.serialization
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.ktuongfx.app.**$$serializer { *; }
-keepclassmembers class com.ktuongfx.app.** { *** Companion; }
-keepclasseswithmembers class com.ktuongfx.app.** { kotlinx.serialization.KSerializer serializer(...); }
-keep class com.ktuongfx.app.data.** { *; }

# OkHttp / Okio / Tink (security-crypto)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.crypto.tink.**

# Cronet
-dontwarn org.chromium.net.**
-keep class org.chromium.net.** { *; }
-keep class com.google.android.gms.net.** { *; }
