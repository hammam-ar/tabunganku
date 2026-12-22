# JNA (Wajib agar field seperti `peer` di com.sun.jna.Pointer tidak diacak/dihapus R8)
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keepclassmembers class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.Structure { *; }
-dontwarn com.sun.jna.**
-dontwarn java.awt.**

# UniFFI & class aplikasi (biar aman juga saat Worker jalan)
-keep class uniffi.** { *; }
-keep class com.tabungan.app.** { *; }
