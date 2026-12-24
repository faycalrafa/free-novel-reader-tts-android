# JNA's native side looks up its own classes and fields by name.
-keep class com.sun.jna.** { *; }
# Our library interface, callback and structure are bound to C by their method and field names.
-keep class * implements com.sun.jna.** { *; }
# JNA refers to desktop AWT classes that Android does not have.
-dontwarn java.awt.**
# Keeps crash reports readable.
-keepattributes SourceFile,LineNumberTable
# jump3r refers to desktop sound classes that Android does not have.
-dontwarn javax.sound.**
