package com.example.financeapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// --------------------------------------------------------------------- change category

@Composable
internal fun CategoryDialog(
    transaction: Transaction,
    options: List<String>,
    onPick: (category: String, applyToAll: Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val key = remember(transaction.id) { Categorizer.merchantKey(transaction.description) }
    var all by remember(transaction.id) { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Category") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    transaction.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(
                    onClick = onEdit,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) { Text("Edit details") }
                if (key.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    OptionRow("All payments to \"$key\"", all) { all = true }
                    OptionRow("Only this payment", !all) { all = false }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                options.forEach { c ->
                    OptionRow(c, c == transaction.category) { onPick(c, key.isNotEmpty() && all) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            TextButton(onClick = onDelete) { Text("Delete payment", color = MaterialTheme.colorScheme.error) }
        }
    )
}

// ------------------------------------------------------------------------ add payment

@Composable
internal fun AddPaymentDialog(
    initialDate: LocalDate,
    options: List<String>,
    onSave: (date: Long, description: String, amount: Double, type: TransactionType, category: String?, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }
    var note by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TransactionType.DEBIT) }
    var amount by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(initialDate.format(dateFormat)) }
    var category by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    val date = StatementParsing.parseDate(dateText)
    val value = StatementParsing.parseAmount(amount)?.value
    val valid = date != null && value != null && value > 0 && description.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a payment") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextTabs(
                    listOf(TransactionType.DEBIT to "Expense", TransactionType.CREDIT to "Income"),
                    type, { type = it }, scroll = false
                )
                Spacer(Modifier.height(2.dp))
                FlatField(amount, { amount = it }, "Amount in rupees", keyboardType = KeyboardType.Decimal)
                FlatField(description, { description = it }, "What it was for")
                FlatField(
                    dateText, { dateText = it }, "Date (dd/mm/yyyy)",
                    isError = date == null,
                    supporting = if (date == null) "Use day/month/year" else null
                )
                FlatField(note, { note = it }, "Note (optional)")
                Box {
                    TextButton(
                        onClick = { menuOpen = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                    ) { Text("Category: ${category ?: "Automatic"}") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Automatic") }, onClick = { category = null; menuOpen = false })
                        options.forEach { c ->
                            DropdownMenuItem(text = { Text(c) }, onClick = { category = c; menuOpen = false })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { if (date != null && value != null) onSave(date, description, value, type, category, note) }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ---------------------------------------------------------------------------- budget

/** [existing] is the budget being edited, or null when creating one. */
@Composable
internal fun BudgetDialog(
    existing: BudgetStatus?,
    options: List<String>,
    takenCategories: Set<String>,
    onSave: (category: String, limit: Double) -> Unit,
    onRemove: (category: String) -> Unit,
    onDismiss: () -> Unit
) {
    val choices = remember(takenCategories, options) { options.filter { it !in takenCategories } }
    var category by remember { mutableStateOf(existing?.category ?: choices.firstOrNull()) }
    var amount by remember { mutableStateOf(existing?.limit?.let { it.toLong().toString() } ?: "") }
    var menuOpen by remember { mutableStateOf(false) }

    val limit = StatementParsing.parseAmount(amount)?.value
    val valid = category != null && limit != null && limit > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Set a budget" else "Edit budget") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (existing != null) {
                    Text(existing.category, style = MaterialTheme.typography.titleSmall)
                } else if (choices.isEmpty()) {
                    Text("Every spending category already has a budget.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Box {
                        TextButton(
                            onClick = { menuOpen = true },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                        ) { Text("Category: ${category ?: "Choose"}") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            choices.forEach { c ->
                                DropdownMenuItem(text = { Text(c) }, onClick = { category = c; menuOpen = false })
                            }
                        }
                    }
                }
                FlatField(amount, { amount = it }, "Monthly limit in rupees", keyboardType = KeyboardType.Number)
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { val c = category; if (c != null && limit != null) onSave(c, limit) }
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (existing != null) {
                    TextButton(onClick = { onRemove(existing.category) }) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

// -------------------------------------------------------------------------- duplicates

@Composable
internal fun DuplicatesDialog(report: ImportReport, onAddAnyway: (Transaction) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Skipped duplicates") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "These rows match payments you already have, so they were left out. " +
                        "If one is a real repeat, such as two identical purchases on the same day, add it back.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                report.skipped.forEach { t ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(t.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${Labels.dayShort(t.date)}, ${money(t.amount, 2)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onAddAnyway(t) }) { Text("Add") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

// --------------------------------------------------------------------------- password

@Composable
internal fun PasswordDialog(
    wrong: Boolean,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "This PDF has a password",
    confirmLabel: String = "Unlock"
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                singleLine = true,
                shape = Radius.control,
                label = { Text("Password") },
                isError = wrong,
                supportingText = { if (wrong) Text("That password did not work. Try again.") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = flatFieldColors()
            )
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(password) }, enabled = password.isNotEmpty()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ------------------------------------------------------------------------ payee rule

@Composable
internal fun RuleDialog(rule: RuleRow, options: List<String>, onPick: (String) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(rule.key) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Choose where every payment to this payee goes. ${rule.count} payments are affected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                options.forEach { c ->
                    OptionRow(c, c == rule.category) { onPick(c) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            TextButton(onClick = onRemove) { Text("Remove rule", color = MaterialTheme.colorScheme.error) }
        }
    )
}

// ------------------------------------------------------------------- edit a payment

private fun plainAmount(v: Double): String =
    if (v % 1.0 == 0.0) v.toLong().toString() else String.format(java.util.Locale.ENGLISH, "%.2f", v)

@Composable
internal fun EditPaymentDialog(
    transaction: Transaction,
    onSave: (date: Long, description: String, amount: Double, type: TransactionType, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }
    var note by remember(transaction.id) { mutableStateOf(transaction.note) }
    var type by remember(transaction.id) { mutableStateOf(transaction.type) }
    var amount by remember(transaction.id) { mutableStateOf(plainAmount(transaction.amount)) }
    var description by remember(transaction.id) { mutableStateOf(transaction.description) }
    var dateText by remember(transaction.id) {
        mutableStateOf(
            java.time.Instant.ofEpochMilli(transaction.date).atZone(java.time.ZoneId.systemDefault())
                .toLocalDate().format(dateFormat)
        )
    }

    val date = StatementParsing.parseDate(dateText)
    val value = StatementParsing.parseAmount(amount)?.value
    val valid = date != null && value != null && value > 0 && description.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit payment") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextTabs(
                    listOf(TransactionType.DEBIT to "Expense", TransactionType.CREDIT to "Income"),
                    type, { type = it }, scroll = false
                )
                Spacer(Modifier.height(2.dp))
                FlatField(amount, { amount = it }, "Amount in rupees", keyboardType = KeyboardType.Decimal)
                FlatField(description, { description = it }, "Description")
                FlatField(
                    dateText, { dateText = it }, "Date (dd/mm/yyyy)",
                    isError = date == null,
                    supporting = if (date == null) "Use day/month/year" else null
                )
                FlatField(note, { note = it }, "Note (optional)")
                if (type != transaction.type) {
                    Text(
                        "Switching between expense and income picks a new category automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { if (date != null && value != null) onSave(date, description, value, type, note) }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ------------------------------------------------------------------------- backup

@Composable
internal fun BackupDialog(onChoose: (password: String) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val protectedBackup = password.isNotEmpty()
    val tooShort = protectedBackup && password.length < 6
    val mismatch = protectedBackup && repeat != password
    val valid = !protectedBackup || (!tooShort && !mismatch)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Back up your data") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "The file holds all your transactions, payee rules, budgets and categories. " +
                        "Add a password to encrypt it, or leave it empty and keep the file somewhere private.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlatField(
                    password, { password = it }, "Password (optional)",
                    secret = true,
                    isError = tooShort,
                    supporting = if (tooShort) "Use at least 6 characters" else null
                )
                if (protectedBackup) {
                    FlatField(
                        repeat, { repeat = it }, "Repeat password",
                        secret = true,
                        isError = mismatch && repeat.isNotEmpty(),
                        supporting = if (mismatch && repeat.isNotEmpty()) "The passwords do not match" else null
                    )
                    Text(
                        "There is no way to recover an encrypted backup if you forget the password.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onChoose(password) }) { Text("Choose location") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ------------------------------------------------------------------------------ goals

@Composable
internal fun GoalDialog(
    existing: Goal?,
    onSave: (name: String, target: Double, deadline: Long?) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var target by remember(existing?.id) { mutableStateOf(existing?.target?.let { plainAmount(it) } ?: "") }
    var dateText by remember(existing?.id) {
        mutableStateOf(
            existing?.deadline?.let {
                java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(dateFormat)
            } ?: ""
        )
    }

    val value = StatementParsing.parseAmount(target)?.value
    val deadline = if (dateText.isBlank()) null else StatementParsing.parseDate(dateText)
    val dateBad = dateText.isNotBlank() && deadline == null
    val valid = name.isNotBlank() && value != null && value > 0 && !dateBad

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New savings goal" else "Edit goal") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlatField(name, { name = it }, "What are you saving for")
                FlatField(target, { target = it }, "Target amount in rupees", keyboardType = KeyboardType.Decimal)
                FlatField(
                    dateText, { dateText = it }, "Target date (dd/mm/yyyy, optional)",
                    isError = dateBad,
                    supporting = if (dateBad) "Use day/month/year" else "With a date, the app works out the monthly amount"
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { if (value != null) onSave(name, value, deadline) }
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete goal", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
internal fun ContributeDialog(goal: Goal, onApply: (Double) -> Unit, onDismiss: () -> Unit) {
    var adding by remember(goal.id) { mutableStateOf(true) }
    var amount by remember(goal.id) { mutableStateOf("") }
    val value = StatementParsing.parseAmount(amount)?.value
    val valid = value != null && value > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(goal.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextTabs(listOf(true to "Add money", false to "Take out"), adding, { adding = it }, scroll = false)
                Spacer(Modifier.height(2.dp))
                FlatField(amount, { amount = it }, "Amount in rupees", keyboardType = KeyboardType.Decimal)
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { if (value != null) onApply(if (adding) value else -value) }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ------------------------------------------------------------------------ crash report

@Composable
internal fun CrashDialog(report: String, onDismiss: () -> Unit) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("The app closed unexpectedly") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Details of the error are saved on this phone only. Copy them if you want help fixing it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    report,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 11.sp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(report))
                copied = true
            }) { Text(if (copied) "Copied" else "Copy details") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Dismiss") } }
    )
}
