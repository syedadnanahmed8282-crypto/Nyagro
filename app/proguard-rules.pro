# BouncyCastle lightweight API is used directly; nothing is loaded reflectively.
-dontwarn org.bouncycastle.**
# TDLib is called through JNI by class and field name.
-keep class org.drinkless.tdlib.** { *; }
