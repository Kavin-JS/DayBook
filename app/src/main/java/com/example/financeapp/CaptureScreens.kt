package com.example.financeapp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// ------------------------------------------------------------------------ flat toggle

/** A sliding switch with square ends. */
@Composable
internal fun FlatToggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    val t = LocalTokens.current
    Box(
        Modifier
            .size(width = 48.dp, height = 28.dp)
            .clip(Radius.control)
            .background(if (checked) t.action else MaterialTheme.colorScheme.outline)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(Modifier.size(22.dp).background(t.cream, Radius.control))
    }
}

@Composable
private fun ToggleRow(title: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (hint != null) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FlatToggle(checked, onChange)
    }
}

// ------------------------------------------------------------------- setup screen

@Composable
internal fun CaptureSetupScreen(
    granted: Boolean,
    enabled: Boolean,
    watched: Set<String>,
    autoAdd: Boolean,
    lastCapture: Long,
    onBack: () -> Unit,
    onEnable: () -> Unit,
    onDisable: () -> Unit,
    onWatchedChange: (id: String, on: Boolean) -> Unit,
    onAutoAddChange: (Boolean) -> Unit,
    onOpenBattery: () -> Unit,
    onOpenAppInfo: () -> Unit
) {
    val on = granted && enabled
    val appName = stringResource(R.string.app_name)
    val tip = remember { CaptureAccess.brandTip() }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ScreenHeader(stringResource(R.string.capture_title), onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Panel {
            // status
            Text(
                stringResource(
                    when {
                        on -> R.string.capture_state_on
                        enabled && !granted -> R.string.capture_state_needs_access
                        else -> R.string.capture_state_off
                    }
                ),
                style = MaterialTheme.typography.headlineSmall
            )
            if (on) {
                Text(
                    if (lastCapture > 0) stringResource(R.string.capture_last_heard, Labels.timeShort(lastCapture))
                    else stringResource(R.string.capture_none_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!on) {
                // prominent disclosure, shown before the phone's own screen
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.capture_disclosure_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.capture_disclosure_body, appName), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.capture_access_hint, appName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Button(onClick = onEnable, shape = Radius.control) {
                    Text(stringResource(if (enabled) R.string.capture_open_access_button else R.string.capture_enable_button))
                }
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    Text(
                        stringResource(R.string.capture_restricted_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = onOpenAppInfo,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                    ) { Text(stringResource(R.string.capture_open_app_info)) }
                }
            }

            }

            // what to watch
            Panel {
            Text(stringResource(R.string.capture_watch_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.capture_watch_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            CaptureSources.all.forEach { src ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ToggleRow(src.label, null, src.id in watched) { onWatchedChange(src.id, it) }
            }
            }

            // add automatically
            Panel {
            ToggleRow(
                stringResource(R.string.capture_auto_title),
                stringResource(R.string.capture_auto_hint),
                autoAdd, onAutoAddChange
            )

            }

            // keep running
            Panel {
            Text(stringResource(R.string.capture_keep_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.capture_keep_default), style = MaterialTheme.typography.bodyMedium)
            if (tip.isNotEmpty()) Text(tip, style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                onClick = onOpenBattery,
                shape = Radius.control,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
            ) { Text(stringResource(R.string.capture_battery_button)) }

            }

            // try a message
            Panel { TryMessage() }

            // turn off
            if (enabled) {
                Spacer(Modifier.height(18.dp))
                Text(
                    stringResource(R.string.capture_off_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onDisable,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.capture_off_button)) }
            }
        }
    }
}

/** Shows how any pasted message would be read. Nothing is saved, so it is safe to experiment. */
@Composable
private fun TryMessage() {
    var text by remember { mutableStateOf("") }
    val result = if (text.isBlank()) null else MessageParser.analyze(
        RawMessage("test", SourceKind.MESSAGES, "", text, System.currentTimeMillis())
    )

    Text(stringResource(R.string.capture_try_title), style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(R.string.capture_try_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    androidx.compose.material3.OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.fillMaxWidth(),
        shape = Radius.control,
        minLines = 3,
        placeholder = { Text(stringResource(R.string.capture_try_placeholder)) },
        colors = flatFieldColors()
    )
    if (result != null) {
        val p = result.parsed
        Text(
            if (p == null) {
                stringResource(R.string.capture_try_no, result.reason)
            } else {
                stringResource(
                    R.string.capture_try_ok,
                    stringResource(if (p.type == TransactionType.DEBIT) R.string.capture_try_out else R.string.capture_try_in),
                    money(p.amount, 2),
                    p.description,
                    p.confidence
                )
            },
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, Radius.control)
                .padding(12.dp)
        )
    }
}

// ----------------------------------------------------------------------- review

@Composable
internal fun ReviewScreen(
    pending: List<Captured>,
    onBack: () -> Unit,
    onAdd: (Captured) -> Unit,
    onIgnore: (Captured) -> Unit,
    onAddAll: () -> Unit
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ScreenHeader(stringResource(R.string.review_title), onBack)
        if (pending.isEmpty()) {
            Text(
                stringResource(R.string.review_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp)
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)) {
                item(key = "intro") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.review_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onAddAll,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                        ) { Text(stringResource(R.string.review_add_all)) }
                    }
                }
                items(pending, key = { it.id }) { c ->
                    val credit = c.type == TransactionType.CREDIT
                    Panel(Modifier.padding(bottom = 12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(c.description, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    stringResource(if (credit) R.string.review_money_in else R.string.review_money_out) +
                                        ", " + c.source + ", " + Labels.timeShort(c.timeMillis),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                (if (credit) "+" else "") + moneyExact(c.amount),
                                style = amountStyle(),
                                color = if (credit) MoneyColors.income() else MoneyColors.expense(),
                                maxLines = 1
                            )
                        }
                        Row {
                            TextButton(
                                onClick = { onAdd(c) },
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                            ) { Text(stringResource(R.string.review_add), fontWeight = FontWeight.SemiBold) }
                            TextButton(
                                onClick = { onIgnore(c) },
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                            ) { Text(stringResource(R.string.review_ignore)) }
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------- home banner

/** The strip at the top of Home: asks to set up auto-capture, or says how many payments need a look. */
@Composable
internal fun CaptureBanner(
    captureOn: Boolean,
    pendingCount: Int,
    onSetUp: () -> Unit,
    onReview: () -> Unit
) {
    if (AUTO_CAPTURE && !captureOn) {
        BannerStrip(
            title = stringResource(R.string.banner_enable_title),
            body = stringResource(R.string.banner_enable_body),
            button = stringResource(R.string.banner_enable_button),
            onClick = onSetUp
        )
    } else if (pendingCount > 0) {
        BannerStrip(
            title = if (pendingCount == 1) stringResource(R.string.banner_review_one)
            else stringResource(R.string.banner_review_many, pendingCount),
            body = null,
            button = stringResource(R.string.banner_review_button),
            onClick = onReview
        )
    }
}

@Composable
private fun BannerStrip(title: String, body: String?, button: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (body != null) Caption(body)
            }
            WordAction(button, onClick = onClick)
        }
        RowDivider()
    }
}
