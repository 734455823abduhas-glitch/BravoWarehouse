# Keep kotlinx.serialization routes and serializers for Navigation Compose type-safe routing
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.bravo.warehouse.ui.navigation.** {
    *;
}
-keep,includedescriptorclasses class com.bravo.warehouse.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.bravo.warehouse.ui.navigation.**$Companion {
    *** serializer(...);
}

# Keep Room entities, DAOs, database implementation, and query result tuples
-keep class com.bravo.warehouse.data.AppDatabase { *; }
-keep class com.bravo.warehouse.data.AppDatabase_Impl { *; }
-keep class com.bravo.warehouse.data.entity.** { *; }
-keep class com.bravo.warehouse.data.dao.** { *; }
-keep class com.bravo.warehouse.data.model.** { *; }
-keep class com.bravo.warehouse.util.ReportExportUtils$DocumentVoucher* { *; }

# Keep Parcelable classes if generated/used by AndroidX
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Strip verbose debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}
