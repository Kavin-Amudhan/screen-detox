# Keep Room entities & Kotlinx Serialization models
-keep class com.bepresent.local.data.backup.** { *; }
-keep class com.bepresent.local.data.db.** { *; }
-keepclassmembers class * implements android.app.admin.DeviceAdminReceiver {
    public <init>();
}
-keepclassmembers class * extends android.accessibilityservice.AccessibilityService {
    public <init>();
}
