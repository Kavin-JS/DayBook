package com.example.financeapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun ScreenHeader(title: String, onBack: () -> Unit) = HeaderBand(title, onBack)

// -------------------------------------------------------------------------- payee rules

@Composable
internal fun RulesScreen(
    rules: List<RuleRow>,
    options: List<String>,
    onBack: () -> Unit,
    onChange: (RuleRow, String) -> Unit,
    onRemove: (RuleRow) -> Unit
) {
    var editing by remember { mutableStateOf<RuleRow?>(null) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ScreenHeader("Payee rules", onBack)
        if (rules.isEmpty()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("No payee rules yet", style = MaterialTheme.typography.titleMedium)
                Text(
                    "When you change a category and choose all payments to that payee, the rule is saved here " +
                        "and used on every future import.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                item(key = "hint") {
                    Text(
                        "Tap a rule to change its category or remove it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                items(rules, key = { it.key }) { r ->
                    Column {
                        Row(
                            Modifier.fillMaxWidth().clickable { editing = r }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(r.key, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${r.count} payments",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(r.category, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }

    editing?.let { r ->
        RuleDialog(
            rule = r,
            options = options,
            onPick = { onChange(r, it); editing = null },
            onRemove = { onRemove(r); editing = null },
            onDismiss = { editing = null }
        )
    }
}

// ------------------------------------------------------------------ privacy and terms

@Composable
internal fun AboutScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ScreenHeader("Privacy and terms", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Privacy policy", style = MaterialTheme.typography.titleMedium)
            AboutLine("Your transactions, notes, payee rules, budgets, categories and savings goals are stored in a database on this phone and nowhere else.")
            AboutLine("The app does not have internet access. The permission is removed in the app itself, so it cannot send your data anywhere. Insights, forecasts and goals are all worked out on this phone.")
            AboutLine("There are no accounts, ads, analytics or tracking.")
            if (AUTO_CAPTURE) {
                AboutLine("Auto-capture is optional. When you turn it on, the app reads notifications from only the apps you choose, such as Google Pay and your messages app. It looks for payments, saves only the amount, the name and the date, and ignores everything else without saving it. It never reads other apps, and all of it stays on this phone.")
                AboutLine("You can turn auto-capture off in the app at any time, and remove the access completely in your phone's notification access settings.")
            } else {
                AboutLine("This version of the app cannot read notifications. Payments come in only when you add them or import a statement.")
            }
            AboutLine("A statement file is read once when you choose it. The app does not keep a copy of the file.")
            AboutLine("A PDF password you type is used for that import only and is not saved.")
            AboutLine("If the app ever crashes, a short error report is saved on this phone and shown at the next launch. It leaves the phone only if you copy it yourself.")
            AboutLine("A backup or CSV file is created only when you choose Back up data or Export as CSV, and it is saved where you choose. A backup can be protected with a password; without one, and for CSV files, nothing is encrypted, so keep them somewhere private. If you save a file into a folder that a cloud app syncs, that app, not this one, handles the upload.")
            AboutLine("App lock uses your phone's fingerprint, face or screen lock. The app stores only whether it is on. While it is on, screenshots and the recent apps preview are blocked.")
            AboutLine("Your colour theme, app icon and hide amounts choices are stored on this phone too.")
            AboutLine("Clear all data removes every transaction, payee rule, budget and custom category. Uninstalling the app removes everything as well.")
            Spacer(Modifier.height(14.dp))
            Text("Terms of use", style = MaterialTheme.typography.titleMedium)
            AboutLine("This app is provided as is, without warranty of any kind.")
            AboutLine("Totals, categories, forecasts and recurring payment detection are automatic estimates and can be wrong. Check them against your bank statement before relying on them.")
            AboutLine("Nothing in this app is financial, tax or investment advice.")
            AboutLine("You are responsible for the statements you import, the backups and exports you create and for keeping your phone secure. A forgotten backup password cannot be recovered.")
        }
    }
}

@Composable
private fun AboutLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge)
}
