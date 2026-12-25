# NotificationListenerService is constructed by the system: keep the entry point and
# its manifest-declared name even when R8 is enabled for release builds.
-keep class com.ledgerlite.app.service.PaymentNotificationListener { *; }
-keep class com.ledgerlite.app.service.ListenerGuardService { *; }
-keep class com.ledgerlite.app.service.BootReceiver { *; }
-keepclassmembers class * extends android.service.notification.NotificationListenerService {
    <init>();
}

# Room generated implementations are referenced reflectively by the generated database.
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
