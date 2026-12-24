# Keep rules only for code that is reached by name. Room, Media3, AndroidX and
# kotlinx.serialization ship their own rules; the build keeps classes named in the manifest.

# Jump3r's LameEncoder uses the desktop sound API, which Android lacks. The app calls Main only.
-dontwarn javax.sound.**
-dontwarn java.awt.**

# PDFBox's decoder for JPEG 2000 pictures is an optional library. Books are read for their text only.
-dontwarn com.gemalto.jp2.**

# Page scripts call these methods by name through addJavascriptInterface (BrowserBridge).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Line numbers make the stack traces in Dev Logs readable with mapping.txt.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
