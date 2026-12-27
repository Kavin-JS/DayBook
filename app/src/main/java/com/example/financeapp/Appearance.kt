package com.example.financeapp

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color

enum class Palette(val label: String, val blurb: String) {
    PAPER("Teal", "Teal walls with brick buttons"),
    HARBOUR("Leaf", "Green walls with brick buttons"),
    CLAY("Brick", "Brick walls with teal buttons"),
    OCHRE("Ink blue", "Dark blue walls with brick buttons");

    companion object {
        fun fromName(name: String?): Palette = values().firstOrNull { it.name == name } ?: PAPER
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("Match phone"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromName(name: String?): ThemeMode = values().firstOrNull { it.name == name } ?: SYSTEM
    }
}

/** Each icon is an alias of the main activity in the manifest. Only one is enabled at a time. */
enum class AppIcon(
    val label: String,
    val blurb: String,
    val alias: String,
    val foreground: Int,
    val background: Color
) {
    LEDGER("Calendar", "Calendar squares on teal", "IconLedger", R.drawable.ic_fg_ledger, Color(0xFF2B6777)),
    RUPEE("Rupee", "Rupee sign on navy", "IconRupee", R.drawable.ic_fg_rupee, Color(0xFF1D3F5E)),
    RING("Ring", "Split ring on rust", "IconRing", R.drawable.ic_fg_ring, Color(0xFF8A3B1E)),
    RULED("Ruled", "Ledger paper lines", "IconRuled", R.drawable.ic_fg_ruled, Color(0xFFF2EEE4)),
    MONOGRAM("Monogram", "Letter F on charcoal", "IconMonogram", R.drawable.ic_fg_monogram, Color(0xFF2B2A27));

    companion object {
        fun fromName(name: String?): AppIcon = values().firstOrNull { it.name == name } ?: LEDGER
    }
}

data class Appearance(
    val palette: Palette = Palette.PAPER,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val icon: AppIcon = AppIcon.LEDGER
)

object AppIcons {
    private fun component(context: Context, icon: AppIcon) =
        ComponentName(context.packageName, "com.example.financeapp.${icon.alias}")

    /** Enables the chosen launcher alias and disables the rest. The app keeps running. */
    fun apply(context: Context, icon: AppIcon): Boolean = try {
        val pm = context.packageManager
        pm.setComponentEnabledSetting(
            component(context, icon),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        AppIcon.values().filter { it != icon }.forEach {
            pm.setComponentEnabledSetting(
                component(context, it),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        true
    } catch (e: Exception) {
        false
    }
}
