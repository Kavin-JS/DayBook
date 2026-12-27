package com.example.financeapp

import android.content.Context

/** Tiny settings store. Only holds whether app lock is on. */
object Prefs {
    private fun sp(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun lockEnabled(context: Context): Boolean = sp(context).getBoolean("app_lock", false)

    fun setLockEnabled(context: Context, on: Boolean) {
        sp(context).edit().putBoolean("app_lock", on).apply()
    }

    // ---- auto-capture ----

    fun captureEnabled(context: Context): Boolean = sp(context).getBoolean("capture_enabled", false)

    fun setCaptureEnabled(context: Context, on: Boolean) {
        sp(context).edit().putBoolean("capture_enabled", on).apply()
    }

    /** Source ids from [CaptureSources]. Everything is watched until the user switches one off. */
    fun watchedSources(context: Context): Set<String> =
        sp(context).getStringSet("capture_sources", null) ?: CaptureSources.all.map { it.id }.toSet()

    fun setWatchedSources(context: Context, ids: Set<String>) {
        sp(context).edit().putStringSet("capture_sources", ids).apply()
    }

    /** When true, confident payments are added at once; otherwise every one waits in Review. */
    fun autoAdd(context: Context): Boolean = sp(context).getBoolean("capture_auto_add", true)

    fun setAutoAdd(context: Context, on: Boolean) {
        sp(context).edit().putBoolean("capture_auto_add", on).apply()
    }

    fun lastHeard(context: Context): Long = sp(context).getLong("capture_last_heard", 0L)

    fun setLastHeard(context: Context, millis: Long) {
        sp(context).edit().putLong("capture_last_heard", millis).apply()
    }

    fun lastCapture(context: Context): Long = sp(context).getLong("capture_last_capture", 0L)

    fun setLastCapture(context: Context, millis: Long) {
        sp(context).edit().putLong("capture_last_capture", millis).apply()
    }

    fun hideAmounts(context: Context): Boolean = sp(context).getBoolean("hide_amounts", false)

    fun setHideAmounts(context: Context, on: Boolean) {
        sp(context).edit().putBoolean("hide_amounts", on).apply()
    }

    fun appearance(context: Context): Appearance {
        val prefs = sp(context)
        return Appearance(
            palette = Palette.fromName(prefs.getString("palette", null)),
            mode = ThemeMode.fromName(prefs.getString("theme_mode", null)),
            icon = AppIcon.fromName(prefs.getString("app_icon", null))
        )
    }

    fun setAppearance(context: Context, value: Appearance) {
        sp(context).edit()
            .putString("palette", value.palette.name)
            .putString("theme_mode", value.mode.name)
            .putString("app_icon", value.icon.name)
            .apply()
    }
}
