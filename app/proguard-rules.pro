# Keep app classes used by Android framework (Manifest components, Workers)
-keep class com.kemyares.nafis.MainActivity { *; }
-keepclassmembers class com.kemyares.nafis.MainActivity$* {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.kemyares.nafis.ShareWebViewActivity { *; }
-keepclassmembers class com.kemyares.nafis.ShareWebViewActivity$* {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.kemyares.nafis.ShiftMonitorService { *; }
-keep class com.kemyares.nafis.NotificationActionReceiver { *; }
-keep class com.kemyares.nafis.NafisWidgetProvider { *; }
-keep class com.kemyares.nafis.NafisQuickActionsWidgetProvider { *; }
-keep class com.kemyares.nafis.NafisDetailedStatsWidgetProvider { *; }
-keep class com.kemyares.nafis.SyncWorker { *; }

# Keep OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**

# Keep Jsoup
-keeppackagenames org.jsoup.nodes
-dontwarn org.jsoup.**

# Keep ZXing
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
