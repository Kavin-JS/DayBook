package com.example.financeapp

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** False in the lite build, which has no notification listener. */
val AUTO_CAPTURE = BuildConfig.BUILD_TYPE != "lite"

/** Everything about turning notification access on, kept in one place so setup stays simple. */
object CaptureAccess {
    fun isGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /** Opens this app's own switch directly when the phone allows it, otherwise the general list. */
    fun openAccessSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= 30) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    PaymentListenerService.component(context).flattenToString()
                )
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
        if (!tryStart(context, intent)) tryStart(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    /** Android 13+ greys out notification access for apps installed outside Google Play until allowed here. */
    fun openAppInfo(context: Context) {
        tryStart(
            context,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(android.net.Uri.parse("package:" + context.packageName))
        )
    }

    fun openBatterySettings(context: Context) {
        if (!tryStart(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) {
            tryStart(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(android.net.Uri.parse("package:" + context.packageName)))
        }
    }

    private fun tryStart(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }

    /** Menus differ between phone versions, so this is guidance rather than exact steps. */
    fun brandTip(): String = when (Build.MANUFACTURER.lowercase()) {
        "vivo", "iqoo" ->
            "On vivo and iQOO phones, open Settings, then Battery, then Background power consumption (the name can differ), and allow this app to run in the background. Locking the app in Recent apps also helps."
        "xiaomi", "redmi", "poco" ->
            "On Xiaomi, Redmi and Poco phones, open Settings, then Apps, find this app, switch on Autostart and set Battery saver to No restrictions."
        "samsung" ->
            "On Samsung phones, open Settings, then Battery, then Background usage limits, and add this app to Never sleeping apps."
        "oppo", "realme", "oneplus" ->
            "On Oppo, Realme and OnePlus phones, open Settings, then Battery, and allow background activity and auto launch for this app."
        else -> ""
    }
}
