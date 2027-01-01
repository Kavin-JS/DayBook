package com.example.financeapp

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Screen { HOME, ABOUT, RULES, APPEARANCE, CATEGORIES, CAPTURE, REVIEW }

internal enum class MenuAction { CAPTURE, APPEARANCE, CATEGORIES, RULES, RECATEGORIZE, BACKUP, EXPORT_CSV, EXPORT_XLSX, RESTORE, HIDE, LOCK, ABOUT, CLEAR }

@Composable
fun HomeScreen(
    vm: FinanceViewModel = viewModel(),
    lockEnabled: Boolean = false,
    onLockChanged: (Boolean) -> Unit = {},
    appearance: Appearance = Appearance(),
    onAppearanceChanged: (Appearance) -> Unit = {},
    hideAmounts: Boolean = false,
    onHideAmountsChanged: (Boolean) -> Unit = {},
    startAction: String? = null,
    onStartActionHandled: () -> Unit = {}
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val prompt by vm.passwordPrompt.collectAsStateWithLifecycle()
    val restorePrompt by vm.restorePrompt.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val activity = LocalContext.current as FragmentActivity

    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var tab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var message by remember { mutableStateOf<UiEvent?>(null) }
    var editing by remember { mutableStateOf<Transaction?>(null) }
    var editingDetails by remember { mutableStateOf<Transaction?>(null) }
    var backupPassword by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmRecategorize by remember { mutableStateOf(false) }
    var confirmBackup by remember { mutableStateOf(false) }
    var addDate by remember { mutableStateOf<LocalDate?>(null) }
    var showReport by remember { mutableStateOf(false) }
    var budgetDialog by remember { mutableStateOf(false) }
    var budgetEditing by remember { mutableStateOf<BudgetStatus?>(null) }
    var goalDialog by remember { mutableStateOf(false) }
    var goalEditing by remember { mutableStateOf<Goal?>(null) }
    var contributing by remember { mutableStateOf<Goal?>(null) }
    var captureGranted by remember { mutableStateOf(CaptureAccess.isGranted(activity)) }
    var captureEnabled by remember { mutableStateOf(Prefs.captureEnabled(activity)) }
    var watched by remember { mutableStateOf(Prefs.watchedSources(activity)) }
    var autoAdd by remember { mutableStateOf(Prefs.autoAdd(activity)) }
    var lastCapture by remember { mutableStateOf(Prefs.lastCapture(activity)) }

    // coming back from the phone's settings screen, check whether notification access was switched on
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        captureGranted = CaptureAccess.isGranted(activity)
        lastCapture = Prefs.lastCapture(activity)
    }

    LaunchedEffect(vm) { vm.events.collect { message = it } }
    LaunchedEffect(message) {
        val m = message
        if (m != null) {
            delay(if (m.action != null) 7000L else 4000L)
            if (message === m) message = null
        }
    }
    BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importStatement(uri)
    }
    // A failed picker launch shows a message instead of closing the app.
    val launchSafely: (() -> Unit) -> Unit = { block ->
        try {
            block()
        } catch (e: Exception) {
            message = UiEvent("Could not open the file picker (${e.localizedMessage ?: e.javaClass.simpleName})")
        }
    }
    val openImport: () -> Unit = { launchSafely { importPicker.launch(StatementParser.PICKER_MIME_TYPES) } }

    // Launcher shortcuts: long press the app icon for "Add payment" or "Import statement".
    LaunchedEffect(startAction) {
        when (startAction) {
            Actions.ADD_PAYMENT -> { screen = Screen.HOME; addDate = LocalDate.now() }
            Actions.IMPORT -> { screen = Screen.HOME; openImport() }
        }
        if (startAction != null) onStartActionHandled()
    }

    val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportTo(uri)
    }
    val encryptedSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) vm.exportTo(uri, backupPassword)
        backupPassword = ""
    }
    val csvSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri)
    }
    val xlsxSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) vm.exportXlsx(uri)
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restoreFrom(uri)
    }

    val toggleLock: () -> Unit = {
        if (lockEnabled) {
            AppLock.authenticate(activity, "Turn off app lock", onSuccess = {
                onLockChanged(false)
                message = UiEvent("App lock is off")
            })
        } else if (!AppLock.available(activity)) {
            message = UiEvent("Set a screen lock or fingerprint in your phone settings first")
        } else {
            AppLock.authenticate(activity, "Turn on app lock", onSuccess = {
                onLockChanged(true)
                message = UiEvent("App lock is on")
            })
        }
    }

    val onMenu: (MenuAction) -> Unit = { action ->
        when (action) {
            MenuAction.APPEARANCE -> screen = Screen.APPEARANCE
            MenuAction.CATEGORIES -> screen = Screen.CATEGORIES
            MenuAction.RULES -> screen = Screen.RULES
            MenuAction.RECATEGORIZE -> confirmRecategorize = true
            MenuAction.BACKUP -> confirmBackup = true
            MenuAction.EXPORT_XLSX -> launchSafely { xlsxSaver.launch("finance-payments-${LocalDate.now()}.xlsx") }
            MenuAction.EXPORT_CSV -> launchSafely { csvSaver.launch("finance-payments-${LocalDate.now()}.csv") }
            MenuAction.RESTORE -> launchSafely { restorePicker.launch(arrayOf("*/*")) }
            MenuAction.HIDE -> onHideAmountsChanged(!hideAmounts)
            MenuAction.LOCK -> toggleLock()
            MenuAction.CAPTURE -> screen = Screen.CAPTURE
            MenuAction.ABOUT -> screen = Screen.ABOUT
            MenuAction.CLEAR -> confirmClear = true
        }
    }

    // The header colour runs up behind the clock and battery.
    // wrapContentHeight: the Surface forces full height, which would centre this strip mid-screen.
    Box(Modifier.wrapContentHeight(Alignment.Top).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(LocalTokens.current.sky))
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        when (screen) {
            Screen.CAPTURE -> CaptureSetupScreen(
                granted = captureGranted,
                enabled = captureEnabled,
                watched = watched,
                autoAdd = autoAdd,
                lastCapture = lastCapture,
                onBack = { screen = Screen.HOME },
                onEnable = {
                    // the explanation was shown on this screen, so the choice is made here
                    Prefs.setCaptureEnabled(activity, true)
                    captureEnabled = true
                    CaptureAccess.openAccessSettings(activity)
                },
                onDisable = {
                    Prefs.setCaptureEnabled(activity, false)
                    captureEnabled = false
                },
                onWatchedChange = { id, on ->
                    val next = if (on) watched + id else watched - id
                    watched = next
                    Prefs.setWatchedSources(activity, next)
                },
                onAutoAddChange = { autoAdd = it; Prefs.setAutoAdd(activity, it) },
                onOpenBattery = { CaptureAccess.openBatterySettings(activity) },
                onOpenAppInfo = { CaptureAccess.openAppInfo(activity) }
            )
            Screen.REVIEW -> ReviewScreen(
                pending = state.pending,
                onBack = { screen = Screen.HOME },
                onAdd = vm::approveCapture,
                onIgnore = vm::dismissCapture,
                onAddAll = { vm.approveAllCaptures(state.pending) }
            )
            Screen.ABOUT -> AboutScreen(onBack = { screen = Screen.HOME })
            Screen.APPEARANCE -> AppearanceScreen(
                appearance = appearance,
                onChange = onAppearanceChanged,
                onBack = { screen = Screen.HOME }
            )
            Screen.CATEGORIES -> CategoriesScreen(
                infos = state.categoryInfos,
                removed = state.removedCategories,
                onBack = { screen = Screen.HOME },
                onAdd = { name, keywords, sortExisting -> vm.addCategory(name, keywords, sortExisting) },
                onRemove = { vm.removeCategory(it) },
                onRestore = { vm.restoreCategory(it) }
            )
            Screen.RULES -> RulesScreen(
                rules = state.rules,
                options = state.categoryOptions,
                onBack = { screen = Screen.HOME },
                onChange = { r, c -> vm.changeRule(r.key, c) },
                onRemove = { r -> vm.removeRule(r.key) }
            )
            Screen.HOME -> MainShell(
                state = state,
                vm = vm,
                tab = tab,
                onTab = { tab = it },
                lockEnabled = lockEnabled,
                hideAmounts = hideAmounts,
                captureOn = captureGranted && captureEnabled,
                onMenu = onMenu,
                onImport = openImport,
                onAdd = { addDate = it },
                onTransactionClick = { editing = it },
                onSetBudget = { budgetEditing = null; budgetDialog = true },
                onEditBudget = { budgetEditing = it; budgetDialog = true },
                onAddGoal = { goalEditing = null; goalDialog = true },
                onEditGoal = { goalEditing = it.goal; goalDialog = true },
                onContribute = { contributing = it.goal },
                onSetUpCapture = { screen = Screen.CAPTURE },
                onReview = { screen = Screen.REVIEW }
            )
        }

        message?.let { m ->
            val above = if (screen != Screen.HOME) 0.dp else if (tab == AppTab.HOME) 140.dp else 68.dp
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = above)) {
                Banner(
                    event = m,
                    onAction = { a ->
                        when (a) {
                            UiAction.UNDO_DELETE -> vm.undoDelete()
                            UiAction.REVIEW_DUPLICATES -> showReport = true
                        }
                    },
                    onDismiss = { message = null }
                )
            }
        }
    }

    // ---- dialogs ----

    editing?.let { t ->
        CategoryDialog(
            transaction = t,
            options = state.categoryOptions,
            onPick = { category, all -> vm.updateCategory(t, category, all); editing = null },
            onEdit = { editingDetails = t; editing = null },
            onDelete = { vm.delete(t); editing = null },
            onDismiss = { editing = null }
        )
    }

    editingDetails?.let { t ->
        EditPaymentDialog(
            transaction = t,
            onSave = { date, description, amount, type, note ->
                vm.updateDetails(t, date, description, amount, type, note)
                editingDetails = null
            },
            onDismiss = { editingDetails = null }
        )
    }

    addDate?.let { day ->
        AddPaymentDialog(
            initialDate = day,
            options = state.categoryOptions,
            onSave = { date, description, amount, type, category, note ->
                vm.addManual(date, description, amount, type, category, note)
                addDate = null
            },
            onDismiss = { addDate = null }
        )
    }

    if (goalDialog) {
        val g = goalEditing
        GoalDialog(
            existing = g,
            onSave = { name, target, deadline ->
                vm.saveGoal(g, name, target, deadline)
                goalDialog = false
            },
            onDelete = if (g != null) ({ vm.deleteGoal(g); goalDialog = false }) else null,
            onDismiss = { goalDialog = false }
        )
    }

    contributing?.let { g ->
        ContributeDialog(
            goal = g,
            onApply = { delta -> vm.contribute(g, delta); contributing = null },
            onDismiss = { contributing = null }
        )
    }

    if (budgetDialog) {
        BudgetDialog(
            existing = budgetEditing,
            options = state.expenseOptions,
            takenCategories = state.budgets.map { it.category }.toSet(),
            onSave = { c, limit -> vm.setBudget(c, limit); budgetDialog = false },
            onRemove = { c -> vm.removeBudget(c); budgetDialog = false },
            onDismiss = { budgetDialog = false }
        )
    }

    val currentReport = report
    LaunchedEffect(currentReport) { if (currentReport == null) showReport = false }
    if (showReport && currentReport != null) {
        DuplicatesDialog(
            report = currentReport,
            onAddAnyway = { vm.addAnyway(it) },
            onDismiss = { showReport = false }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all data?") },
            text = { Text("This removes every transaction, payee rule and budget from this phone. It cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { vm.clearAll(); confirmClear = false }) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }

    if (confirmRecategorize) {
        AlertDialog(
            onDismissRequest = { confirmRecategorize = false },
            title = { Text("Re-apply categories?") },
            text = {
                Text(
                    "Every transaction is sorted again using your saved payee rules first, then the built-in keywords. " +
                        "Payments you changed one at a time, without choosing all payments to that payee, go back to automatic."
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.recategorizeAll(); confirmRecategorize = false }) { Text("Re-apply") }
            },
            dismissButton = { TextButton(onClick = { confirmRecategorize = false }) { Text("Cancel") } }
        )
    }

    if (confirmBackup) {
        BackupDialog(
            onChoose = { password ->
                confirmBackup = false
                if (password.isEmpty()) {
                    launchSafely { backupSaver.launch("finance-backup-${LocalDate.now()}.json") }
                } else {
                    backupPassword = password
                    launchSafely { encryptedSaver.launch("finance-backup-${LocalDate.now()}.fbak") }
                }
            },
            onDismiss = { confirmBackup = false }
        )
    }

    restorePrompt?.let { p ->
        PasswordDialog(
            wrong = p.wrong,
            onSubmit = { vm.restoreFrom(p.uri, it) },
            onDismiss = vm::dismissRestorePrompt,
            title = "This backup is encrypted",
            confirmLabel = "Restore"
        )
    }

    prompt?.let { p ->
        PasswordDialog(
            wrong = p.wrong,
            onSubmit = { vm.importStatement(p.uri, it) },
            onDismiss = vm::dismissPasswordPrompt
        )
    }
}

// ---------------------------------------------------------------------- payment rows

/** One day in the payments list: its name and spending, then the payments. */
@Composable
internal fun DayBlock(date: LocalDate, list: List<Transaction>, onClick: (Transaction) -> Unit) {
    val today = LocalDate.now()
    val spent = list.filter { it.type == TransactionType.DEBIT && !it.isInvestment }.sumOf { it.amount }
    Column(Modifier.padding(top = 18.dp)) {
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() }, verticalAlignment = Alignment.Bottom) {
            Text(
                when (date) {
                    today -> "Today"
                    today.minusDays(1) -> "Yesterday"
                    else -> Labels.weekday(date) + " " + Labels.dayMonth(date) + if (date.year != today.year) " ${date.year}" else ""
                },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if (spent > 0) Caption(money(spent))
        }
        PaymentRows(list, onClick)
    }
}

@Composable
internal fun PaymentRows(list: List<Transaction>, onClick: (Transaction) -> Unit) {
    list.forEach { p ->
        LedgerItem(
            title = Payee.name(p.description),
            detail = p.category,
            amount = moneyExact(p.amount),
            income = p.type == TransactionType.CREDIT,
            note = p.note
        ) { onClick(p) }
    }
}
