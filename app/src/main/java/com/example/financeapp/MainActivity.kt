package com.example.financeapp

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.fragment.app.FragmentActivity

class MainActivity : FragmentActivity() {
    /** Set by a launcher shortcut; HomeScreen acts on it once and clears it. */
    private var pendingAction by mutableStateOf<String?>(null)

    private fun readAction(intent: Intent?): String? =
        intent?.action?.takeIf { it == Actions.ADD_PAYMENT || it == Actions.IMPORT }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingAction = readAction(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReporter.install(this)
        enableEdgeToEdge()
        PdfParser.init(this)
        pendingAction = readAction(intent)
        // Paint the window in the chosen theme straight away so there is no flash of another colour.
        val prefs = Prefs.appearance(this)
        val systemDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        paintWindow(prefs.palette, resolveDark(prefs.mode, systemDark))

        // Hide the app from screenshots and the recent apps preview as early as possible.
        if (Prefs.lockEnabled(this)) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        setContent {
            var appearance by remember { mutableStateOf(Prefs.appearance(this@MainActivity)) }
            var lockEnabled by remember { mutableStateOf(Prefs.lockEnabled(this@MainActivity)) }
            var hideAmounts by remember { mutableStateOf(Prefs.hideAmounts(this@MainActivity)) }
            var crashReport by remember { mutableStateOf(CrashReporter.read(this@MainActivity)) }

            // Status and navigation bar icons must follow the app's own light or dark choice.
            val dark = resolveDark(appearance.mode, isSystemInDarkTheme())
            SideEffect {
                paintWindow(appearance.palette, dark)
                val clear = android.graphics.Color.TRANSPARENT
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.dark(clear),
                    navigationBarStyle = SystemBarStyle.auto(clear, clear) { dark }
                )
            }
            LaunchedEffect(lockEnabled) {
                if (lockEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            FinanceTheme(palette = appearance.palette, mode = appearance.mode) {
                crashReport?.let { report ->
                    CrashDialog(report) {
                        CrashReporter.clear(this@MainActivity)
                        crashReport = null
                    }
                }
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    CompositionLocalProvider(LocalHideAmounts provides hideAmounts) {
                    AppLockGate(lockEnabled) {
                        HomeScreen(
                            lockEnabled = lockEnabled,
                            onLockChanged = { on ->
                                Prefs.setLockEnabled(this@MainActivity, on)
                                lockEnabled = on
                            },
                            appearance = appearance,
                            onAppearanceChanged = { next ->
                                if (next.icon != appearance.icon) AppIcons.apply(this@MainActivity, next.icon)
                                Prefs.setAppearance(this@MainActivity, next)
                                appearance = next
                            },
                            hideAmounts = hideAmounts,
                            onHideAmountsChanged = { on ->
                                Prefs.setHideAmounts(this@MainActivity, on)
                                hideAmounts = on
                            },
                            startAction = pendingAction,
                            onStartActionHandled = { pendingAction = null }
                        )
                    }
                    }
                }
            }
        }
    }

    private fun paintWindow(palette: Palette, dark: Boolean) {
        val bg = paletteSwatches(palette, dark).first
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bg.toArgb()))
    }
}
