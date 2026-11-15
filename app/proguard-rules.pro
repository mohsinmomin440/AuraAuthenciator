# Opra Authenticator - release is not minified (isMinifyEnabled=false), these rules
# exist so that a future enabled build can never break the crypto stack.

# BouncyCastle references optional JDK classes that are irrelevant on Android.
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**

# Keep everything we use from the platform Keystore / Tink (security-crypto).
-keep class com.google.errorprone.annotations.** { *; }
-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }

# ML Kit barcode model loaders are resolved reflectively.
-keep class com.google.mlkit.vision.barcode.** { *; }
