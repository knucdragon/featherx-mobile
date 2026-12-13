# 깃털 배터리 R8 규칙
-dontobfuscate
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

-keep class com.feather.battery.** { *; }

# 무선 디버깅(ADB) 라이브러리와 TLS(Conscrypt), 숨은 API 접근 — 리플렉션·JNI를 써서 통째로 유지
-keep class io.github.muntashirakon.** { *; }
-keep class org.conscrypt.** { *; }
-keep class org.lsposed.hiddenapibypass.** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.** { *; }

-dontwarn **
-ignorewarnings
