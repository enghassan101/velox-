# The old web app hands its trips over through this bridge
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
