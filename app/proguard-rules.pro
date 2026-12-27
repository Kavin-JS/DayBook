# PDFBox-Android loads some classes reflectively and references optional JP2 codecs
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**

# Room entities and DAOs are generated and referenced by name
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Notification service is bound by the system by class name
-keep class * extends android.service.notification.NotificationListenerService

# Keep readable stack traces in the on-device crash report
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
