# The JavaScript bridge is reached by name from the injected scripts, so its
# annotated methods must keep their names through R8.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.zahidiubat.zbook.web.Bridge { *; }

# WebView subclasses are instantiated by the framework from XML/reflection paths.
-keep class * extends android.webkit.WebView { *; }
-keep class * extends android.webkit.WebViewClient { *; }
-keep class * extends android.webkit.WebChromeClient { *; }

# Keep line numbers so a crash stack trace stays readable in the release log.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
