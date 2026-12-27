package com.example.financeapp

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay

private const val RELOCK_AFTER_MS = 30_000L

/** Shows [content] only while unlocked. Locks again after the app has been in the background for 30 seconds. */
@Composable
fun AppLockGate(lockEnabled: Boolean, content: @Composable () -> Unit) {
    val activity = LocalContext.current as FragmentActivity
    var locked by rememberSaveable { mutableStateOf(lockEnabled) }
    var stoppedAt by remember { mutableLongStateOf(0L) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { stoppedAt = SystemClock.elapsedRealtime() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (lockEnabled && stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > RELOCK_AFTER_MS) {
            locked = true
        }
    }
    LaunchedEffect(lockEnabled) { if (!lockEnabled) locked = false }

    val showLock = lockEnabled && locked
    LaunchedEffect(showLock) {
        if (showLock) {
            delay(300) // let the activity finish starting before the system prompt appears
            AppLock.authenticate(activity, "Unlock Finance", onSuccess = { locked = false })
        }
    }

    val t = LocalTokens.current
    if (showLock) {
        Column(
            Modifier.fillMaxSize().background(t.sky).padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text("Finance is locked", style = MaterialTheme.typography.headlineSmall, color = t.cream)
            Spacer(Modifier.height(8.dp))
            Text(
                "Use your fingerprint, face or screen lock to continue.",
                style = MaterialTheme.typography.bodyLarge,
                color = t.cream
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { AppLock.authenticate(activity, "Unlock Finance", onSuccess = { locked = false }) },
                shape = Radius.control,
                colors = ButtonDefaults.buttonColors(containerColor = t.action, contentColor = t.cream)
            ) { Text("Unlock") }
        }
    } else {
        content()
    }
}
