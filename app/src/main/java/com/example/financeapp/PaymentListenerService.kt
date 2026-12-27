package com.example.financeapp

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Reads notifications from the apps the user chose, looks for payments and ignores the rest.
 * Only parsed payment details are saved, never the notification text, and nothing leaves the phone.
 */
class PaymentListenerService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        Prefs.setLastHeard(this, System.currentTimeMillis())
    }

    override fun onListenerDisconnected() {
        // ask the system to start listening again, some phones stop background helpers
        try {
            NotificationListenerService.requestRebind(ComponentName(this, PaymentListenerService::class.java))
        } catch (_: Exception) {
            // nothing more to do
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        try {
            if (sbn == null || !Prefs.captureEnabled(this)) return
            val source = CaptureSources.forPackage(sbn.packageName) ?: return
            if (source.id !in Prefs.watchedSources(this)) return

            val notification = sbn.notification ?: return
            if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
            val extras = notification.extras ?: return

            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            if (body.isBlank()) return

            val raw = RawMessage(source.id, source.kind, title, body, sbn.postTime)
            val appContext = applicationContext
            scope.launch {
                try {
                    if (CaptureProcessor.handle(appContext, raw, source.label)) {
                        Prefs.setLastCapture(appContext, System.currentTimeMillis())
                    }
                } catch (_: Exception) {
                    // a notification that cannot be read must never take the service down
                }
            }
        } catch (_: Exception) {
            // ignore
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun component(context: android.content.Context) = ComponentName(context, PaymentListenerService::class.java)
    }
}
