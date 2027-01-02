package com.example.financeapp

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlin.math.abs

enum class AppTab(val label: String, val icon: Int) {
    HOME("Today", R.drawable.ph_calendar_dots),
    PAYMENTS("Payments", R.drawable.ph_receipt),
    PLAN("Plan", R.drawable.ph_target),
    INSIGHTS("Insights", R.drawable.ph_chart_bar),
    SETTINGS("Settings", R.drawable.ph_gear_six)
}

// -------------------------------------------------------------------------- frame

@Composable
internal fun TabBar(selected: AppTab, onSelect: (AppTab) -> Unit) {
    val t = LocalTokens.current
    Column(Modifier.fillMaxWidth().background(t.paper)) {
        RowDivider()
        Row(Modifier.fillMaxWidth()) {
            AppTab.values().forEach { tab ->
                val on = tab == selected
                Column(
                    Modifier.weight(1f)
                        .selectable(selected = on, role = Role.Tab, onClick = { onSelect(tab) })
                        .padding(top = 9.dp, bottom = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val pill by animateColorAsState(if (on) t.actionText.copy(alpha = 0.14f) else Color.Transparent, label = "pill")
                    Box(Modifier.clip(CircleShape).background(pill).padding(horizontal = 18.dp, vertical = 3.dp)) {
                        Glyph(tab.icon, 24.dp, if (on) t.actionText else t.muted)
                    }
                    Text(
                        tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (on) t.actionText else t.muted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun MainShell(
    state: HomeState,
    vm: FinanceViewModel,
    tab: AppTab,
    onTab: (AppTab) -> Unit,
    lockEnabled: Boolean,
    hideAmounts: Boolean,
    captureOn: Boolean,
    onMenu: (MenuAction) -> Unit,
    onImport: () -> Unit,
    onAdd: (LocalDate) -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    onSetBudget: () -> Unit,
    onEditBudget: (BudgetStatus) -> Unit,
    onAddGoal: () -> Unit,
    onEditGoal: (GoalRow) -> Unit,
    onContribute: (GoalRow) -> Unit,
    onSetUpCapture: () -> Unit,
    onReview: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        if (state.importing) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant
            )
        }
        Box(Modifier.weight(1f)) {
            Crossfade(tab, animationSpec = tween(220), label = "tab") { shown -> when (shown) {
                AppTab.HOME -> HomeTab(
                    state = state,
                    captureOn = captureOn,
                    onAdd = onAdd,
                    onImport = onImport,
                    onSetUpCapture = onSetUpCapture,
                    onReview = onReview,
                    onSeeAll = { onTab(AppTab.PAYMENTS) },
                    onGoPlan = { onTab(AppTab.PLAN) },
                    onToggleHide = { onMenu(MenuAction.HIDE) },
                    onCategory = { month, category ->
                        vm.selectMonth(month)
                        vm.setCategoryFilter(category)
                        onTab(AppTab.PAYMENTS)
                    },
                    onTransactionClick = onTransactionClick
                )
                AppTab.PAYMENTS -> PaymentsTab(state, vm, { onAdd(LocalDate.now()) }, onImport, onTransactionClick)
                AppTab.PLAN -> PlanTab(state, onSetBudget, onEditBudget, onAddGoal, onEditGoal, onContribute)
                AppTab.INSIGHTS -> InsightsTab(state, vm, onShowPayments = { onTab(AppTab.PAYMENTS) })
                AppTab.SETTINGS -> SettingsTab(state, lockEnabled, hideAmounts, captureOn, onImport, onMenu)
            } }
        }
        TabBar(tab, onTab)
    }
}

// --------------------------------------------------------------------------- Today

@Composable
private fun HomeTab(
    state: HomeState,
    captureOn: Boolean,
    onAdd: (LocalDate) -> Unit,
    onImport: () -> Unit,
    onSetUpCapture: () -> Unit,
    onReview: () -> Unit,
    onSeeAll: () -> Unit,
    onGoPlan: () -> Unit,
    onToggleHide: () -> Unit,
    onCategory: (YearMonth, String) -> Unit,
    onTransactionClick: (Transaction) -> Unit
) {
    if (!state.loaded) {
        SkeletonScreen()
        return
    }
    val today = LocalDate.now()
    if (!state.hasAny) {
        EmptyState(onImport, onSetUpCapture, !state.importing)
        return
    }

    val current = YearMonth.from(today)
    var pickedMonth by remember { mutableStateOf<YearMonth?>(null) }
    var pickedDay by remember { mutableStateOf<LocalDate?>(null) }
    var showMonths by remember { mutableStateOf(false) }

    // Opens on this month. If the newest payments are older (a statement was just imported), opens there instead.
    val month = pickedMonth ?: if (current in state.months) current else (state.months.firstOrNull() ?: current)
    val day = pickedDay ?: DayBook.startDay(month, today, state.days.keys)
    val rows = state.days[day]?.payments.orEmpty()

    val toToday = { pickedMonth = current; pickedDay = today }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            item(key = "street") {
                StreetHero(
                    day, today, month, state, onToggleHide,
                    onRoom = onGoPlan, onToday = toToday, onShop = { onCategory(month, it) }
                )
            }
            if ((AUTO_CAPTURE && !captureOn) || state.pending.isNotEmpty()) {
                item(key = "capture") {
                    Box(Modifier.padding(horizontal = GUTTER)) { CaptureBanner(captureOn, state.pending.size, onSetUpCapture, onReview) }
                }
            }
            item(key = "payments") {
                Column(Modifier.padding(start = GUTTER, end = GUTTER, top = 8.dp)) {
                    Section(dayTitle(day, today), actionLabel = "See all", onAction = onSeeAll) {
                        if (rows.isEmpty()) {
                            Caption(if (day == today) "Nothing recorded yet today." else "No payments on this day.")
                        }
                        PaymentRows(rows, onTransactionClick)
                    }
                    val yesterday = state.days[day.minusDays(1)]?.payments.orEmpty()
                    if (day == today && yesterday.isNotEmpty()) {
                        Section("Yesterday") { PaymentRows(yesterday, onTransactionClick) }
                    }
                }
            }
            item(key = "month") {
                Column(Modifier.padding(start = GUTTER, end = GUTTER, top = 16.dp)) {
                    Section(Labels.monthLong(month), actionLabel = "Change month", onAction = { showMonths = true }) {
                        MonthWords(day, month, state)
                        Spacer(Modifier.height(14.dp))
                        MonthCalendar(month, today, day, state.days) { pickedDay = it }
                    }
                }
            }
        }
        Button(
            onClick = { onAdd(day) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).heightIn(min = 52.dp),
            shape = Radius.control,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        ) { Text(if (day == today) "Add a payment" else "Add on " + Labels.dayMonth(day)) }
    }

    if (showMonths) {
        val choices = (listOf(current) + state.months).distinct().sortedDescending()
        AlertDialog(
            onDismissRequest = { showMonths = false },
            title = { Text("Choose a month") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    choices.forEach { m ->
                        OptionRow(Labels.monthLong(m), m == month) {
                            pickedMonth = m
                            pickedDay = null
                            showMonths = false
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMonths = false }) { Text("Close") } }
        )
    }
}

/** Space on both sides of everything that sits on the paper. */
internal val GUTTER = 20.dp

private fun dayTitle(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> Labels.weekday(day) + " " + Labels.dayMonth(day)
}

/** "Food & Dining" is too long for a shop's name on the road, so the first word stands for it. */
private fun shopName(category: String): String = category.substringBefore(" ")

@Composable
internal fun SolidButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = Radius.control,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) { Text(label) }
}

/**
 * The top of the Today tab: the day's spending in the sky, above a street where every shop is a category
 * and stands taller the more was spent there this month. The road carries each shop's name and total.
 */
@Composable
private fun StreetHero(
    day: LocalDate,
    today: LocalDate,
    month: YearMonth,
    state: HomeState,
    onToggleHide: () -> Unit,
    onRoom: () -> Unit,
    onToday: () -> Unit,
    onShop: (String) -> Unit
) {
    val t = LocalTokens.current
    val isToday = day == today
    val room = state.roomToday
    val categories = state.monthTotals[month]?.byCategory.orEmpty()

    Column(Modifier.fillMaxWidth().background(t.sky)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = GUTTER, end = if (isToday) GUTTER else 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                Labels.dayMonth(day), style = MaterialTheme.typography.titleSmall, color = t.cream,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            if (isToday) Text(Labels.weekday(day), style = MaterialTheme.typography.titleSmall, color = t.cream)
            else WordAction("Back to today", onSky = true, onClick = onToday)
        }
        val amount = money(state.days[day]?.spent ?: 0.0)
        Figure(
            amount, t.cream, 104,
            Modifier.padding(horizontal = GUTTER)
                .clickable(onClickLabel = "Hide or show amounts", role = Role.Button, onClick = onToggleHide)
        )
        Text(
            when {
                !isToday -> "spent on " + Labels.weekday(day)
                room == null -> "spent today. Set a budget to see what is left"
                room >= 1.0 -> "spent today, " + money(room) + " still free"
                else -> "spent today, " + money(maxOf(1.0, -room)) + " over today's share"
            },
            style = MaterialTheme.typography.titleSmall,
            color = t.cream,
            modifier = Modifier.fillMaxWidth()
                .clickable(enabled = isToday, role = Role.Button, onClick = onRoom)
                .padding(horizontal = GUTTER, vertical = 4.dp)
        )
        StreetScene(month, categories, onShop)
    }
}

@Composable
private fun StreetScene(month: YearMonth, categories: List<CategoryTotal>, onShop: (String) -> Unit) {
    if (categories.isEmpty()) {
        Spacer(Modifier.height(16.dp))
        return
    }
    val t = LocalTokens.current
    val hidden = LocalHideAmounts.current
    val shown = remember(categories) { Street.arrange(categories.take(5)) }
    val biggest = categories.first().amount
    val shops = shown.map { Shop(it.category, if (hidden) 0.5f else (it.amount / biggest).toFloat()) }
    val night = remember { LocalTime.now().hour.let { it >= 18 || it < 6 } }

    // The floors rise once when the month opens.
    var up by rememberSaveable(month) { mutableStateOf(false) }
    LaunchedEffect(month) { up = true }
    val grow by animateFloatAsState(if (up) 1f else 0f, tween(if (up) 700 else 0), label = "street")

    Canvas(
        Modifier.fillMaxWidth().height(Street.HEIGHT.dp).clipToBounds().pointerInput(shown) {
            detectTapGestures { at ->
                Street.hit(at.x / density, size.width / density, shown.size)?.let { onShop(shown[it].category) }
            }
        }
    ) {
        drawMarks(Street.build(size.width / density, shops, night, grow), density) { t.street(it) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().background(t.road)) {
        val shopWidth = Street.shopWidth(maxWidth.value, shown.size).dp
        Row(Modifier.padding(start = Street.EDGE.dp, bottom = 8.dp)) {
            shown.forEach { c ->
                Column(
                    Modifier.width(shopWidth).heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClickLabel = "See payments") { onShop(c.category) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        shopName(c.category), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                        color = t.cream, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(money(c.amount), style = MaterialTheme.typography.labelSmall, color = t.cream, maxLines = 1)
                }
            }
        }
    }
}

/** The month and the last few days, said in two sentences. */
@Composable
private fun MonthWords(day: LocalDate, month: YearMonth, state: HomeState) {
    val total = state.monthTotals[month]
    val spent = money(total?.spent ?: 0.0)
    val left = state.budgetLimit - (total?.inBudgets ?: 0.0)
    val monday = day.minusDays((day.dayOfWeek.value - 1).toLong())
    val week = remember(day, state.days) { (0..6).sumOf { state.days[monday.plusDays(it.toLong())]?.spent ?: 0.0 } }
    val usual = remember(day, state.days) { (1..30).sumOf { state.days[day.minusDays(it.toLong())]?.spent ?: 0.0 } / 30 }
    Text(
        when {
            state.budgetLimit <= 0 -> "$spent spent."
            left >= 0 -> "$spent spent, ${money(left)} left of your ${money(state.budgetLimit)} budget."
            else -> "$spent spent, ${money(-left)} over your ${money(state.budgetLimit)} budget."
        } + " ${money(week)} went this week, and a usual day is ${money(usual)}.",
        style = MaterialTheme.typography.bodyLarge
    )
}

private val WEEK = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** The month as a wall calendar, with what was spent written under each date. */
@Composable
private fun MonthCalendar(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    days: Map<LocalDate, DayTotal>,
    onPick: (LocalDate) -> Unit
) {
    val t = LocalTokens.current
    val hidden = LocalHideAmounts.current
    val cells = remember(month) { DayBook.cells(month) }

    Column {
        Row(Modifier.padding(bottom = 4.dp)) {
            WEEK.forEach { name ->
                Text(
                    name, style = MaterialTheme.typography.labelSmall, color = t.muted, maxLines = 1,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f).clearAndSetSemantics {}
                )
            }
        }
        cells.chunked(7).forEach { week ->
            RowDivider()
            Row {
                week.forEach { number ->
                    if (number == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val date = month.atDay(number)
                        val picked = date == selected
                        val future = date.isAfter(today)
                        val spent = days[date]?.spent ?: 0.0
                        val spoken = Labels.dayMonth(date) + ", " + money(spent) + " spent"
                        val color = if (picked) t.cream else if (future) t.muted else t.ink
                        Column(
                            Modifier
                                .weight(1f)
                                .height(54.dp)
                                .background(if (picked) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .selectable(selected = picked, enabled = !future, role = Role.Button) { onPick(date) }
                                .clearAndSetSemantics {
                                    contentDescription = spoken
                                    this.selected = picked
                                    if (!future) onClick { onPick(date); true }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                number.toString(),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (date == today) FontWeight.Bold else FontWeight.Medium,
                                color = if (date == today && !picked) t.actionText else color,
                                maxLines = 1
                            )
                            Text(
                                if (spent > 0 && !hidden) Money.compact(spent).drop(1) else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (picked) t.cream else t.muted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        RowDivider()
    }
}

@Composable
internal fun EmptyState(onImport: () -> Unit, onSetUpCapture: () -> Unit, enabled: Boolean) {
    val t = LocalTokens.current
    val shops = remember {
        Street.arrange(listOf("Food & Dining", "Transport", "Shopping", "Education", "Bills & Utilities"))
            .mapIndexed { i, c -> Shop(c, listOf(0.9f, 0.3f, 0.6f, 0.2f, 0.75f)[i]) }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(t.sky)) {
            Text(
                stringResource(R.string.empty_title), style = MaterialTheme.typography.headlineSmall, color = t.cream,
                modifier = Modifier.padding(start = GUTTER, end = GUTTER, top = 20.dp).semantics { heading() }
            )
            Canvas(Modifier.fillMaxWidth().height(Street.HEIGHT.dp).clipToBounds()) {
                drawMarks(Street.build(size.width / density, shops, false, 1f), density) { t.street(it) }
            }
        }
        Column(Modifier.padding(GUTTER)) {
            Text(stringResource(R.string.empty_body), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(20.dp))
            if (AUTO_CAPTURE) {
                SolidButton(stringResource(R.string.empty_capture_button), onClick = onSetUpCapture)
                Spacer(Modifier.height(10.dp))
            }
            OutlinedButton(
                onClick = onImport,
                enabled = enabled,
                shape = Radius.control,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            ) { Text(stringResource(R.string.empty_import_button)) }
            Spacer(Modifier.height(16.dp))
            Caption(stringResource(R.string.empty_note))
        }
    }
}

// ------------------------------------------------------------------------ Payments

@Composable
private fun NothingYet(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(GUTTER))
}

@Composable
private fun PaymentsTab(
    state: HomeState,
    vm: FinanceViewModel,
    onAdd: () -> Unit,
    onImport: () -> Unit,
    onTransactionClick: (Transaction) -> Unit
) {
    val t = LocalTokens.current
    val monthTabs: List<Pair<YearMonth?, String>> = remember(state.months) {
        listOf<Pair<YearMonth?, String>>(null to "All time") + state.months.map { it to Labels.month(it) }
    }
    val filterTabs = remember {
        listOf(TypeFilter.ALL to "All", TypeFilter.EXPENSES to "Expenses", TypeFilter.INCOME to "Income")
    }

    Column(Modifier.fillMaxSize()) {
        HeaderBand("Payments") {
            WordAction("Import", onSky = true) { onImport() }
            WordAction("Add", onSky = true) { onAdd() }
        }
        if (!state.hasAny) {
            NothingYet(if (AUTO_CAPTURE) "No payments yet. Turn on auto-capture, or import a bank statement." else "No payments yet. Add one, or import a bank statement.")
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(start = GUTTER, end = GUTTER, top = 16.dp, bottom = 24.dp)) {
            item(key = "filters") {
                Column {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = vm::setQuery,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = Radius.control,
                        placeholder = { Text("Search name, category or amount", color = t.muted, maxLines = 1) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) TextButton(onClick = { vm.setQuery("") }) { Text("Clear") }
                        },
                        colors = flatFieldColors()
                    )
                    TextTabs(filterTabs, state.filter, vm::setFilter, scroll = false)
                    TextTabs(monthTabs, state.selectedMonth, vm::selectMonth, scroll = true)
                    val shown = state.categoryFilter ?: state.payeeFilter?.let { Insights.label(it) }
                    if (shown != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Only $shown", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            WordAction("Show all") { vm.clearDrillDown() }
                        }
                    }
                }
            }

            if (state.grouped.isEmpty()) {
                item(key = "none") { Caption("No payments match these filters.", Modifier.padding(vertical = 24.dp)) }
            }
            state.grouped.forEach { (date, list) ->
                item(key = "day-$date") { DayBlock(date, list, onTransactionClick) }
            }
        }
    }
}

// --------------------------------------------------------------------------- Plan

@Composable
private fun PlanTab(
    state: HomeState,
    onSetBudget: () -> Unit,
    onEditBudget: (BudgetStatus) -> Unit,
    onAddGoal: () -> Unit,
    onEditGoal: (GoalRow) -> Unit,
    onContribute: (GoalRow) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        HeaderBand("Plan")
        LazyColumn(
            contentPadding = PaddingValues(start = GUTTER, end = GUTTER, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (state.forecast != null) item(key = "forecast") { ForecastSection(state.forecast, state.days, state.budgetLimit) }
            item(key = "budgets") { BudgetSection(state, onSetBudget, onEditBudget) }
            item(key = "goals") { GoalsSection(state.goals, onAddGoal, onContribute, onEditGoal) }
            if (state.recurring.isNotEmpty()) item(key = "recurring") { RecurringSection(state.recurring) }
        }
    }
}

// ----------------------------------------------------------------------- Insights

@Composable
private fun InsightsTab(state: HomeState, vm: FinanceViewModel, onShowPayments: () -> Unit) {
    val monthTabs: List<Pair<YearMonth?, String>> = remember(state.months) {
        listOf<Pair<YearMonth?, String>>(null to "All time") + state.months.map { it to Labels.month(it) }
    }
    Column(Modifier.fillMaxSize()) {
        HeaderBand("Insights")
        if (!state.hasAny) {
            NothingYet("Insights appear once you have some payments.")
            return@Column
        }
        LazyColumn(
            contentPadding = PaddingValues(start = GUTTER, end = GUTTER, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item(key = "months") { TextTabs(monthTabs, state.selectedMonth, vm::selectMonth, scroll = true) }
            item(key = "net") { SummaryCard(state) }
            if (state.categories.isNotEmpty()) {
                item(key = "categories") {
                    CategorySection(state.categories, state.summary.expenses, state.categoryFilter) { picked ->
                        vm.setCategoryFilter(picked)
                        onShowPayments()
                    }
                }
            }
            if (state.trend.size >= 2) item(key = "trend") { TrendSection(state, vm::setTrendCategory) }
            item(key = "insights") {
                InsightsSection(state.insights) { payee ->
                    vm.setPayeeFilter(payee)
                    onShowPayments()
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(state: HomeState) {
    val t = LocalTokens.current
    val s = state.summary
    Column {
        BigFigure(if (s.net >= 0) "You kept" else "You overspent by", money(abs(s.net)), if (s.net >= 0) t.income else t.over)
        val change = state.spendingChange
        Text(
            money(s.income) + " came in and " + money(s.expenses) + " went out." +
                if (change == null) "" else {
                    val than = Labels.monthName(change.previous)
                    when {
                        change.percent == 0 -> " You spent the same as in $than."
                        change.percent < 0 -> " You spent " + abs(change.percent) + "% less than in $than."
                        else -> " You spent " + change.percent + "% more than in $than."
                    }
                },
            style = MaterialTheme.typography.bodyLarge
        )
        FlowBar(s.income, s.expenses, state.categories)
        if (s.invested > 0 || s.redeemed > 0) {
            Spacer(Modifier.height(8.dp))
            RowDivider()
            if (s.invested > 0) LedgerRow("Invested", money(s.invested), t.ink)
            if (s.redeemed > 0) LedgerRow("Redeemed", money(s.redeemed), t.income)
        }
    }
}

// ---------------------------------------------------------------------- Settings

@Composable
private fun SettingsGroup(title: String, rows: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.padding(start = GUTTER, end = GUTTER, top = 18.dp)) { SectionHeader(title) }
    Column(content = rows)
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String? = null,
    danger: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val t = LocalTokens.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = GUTTER, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = if (danger) t.over else t.ink)
            if (subtitle != null) Caption(subtitle)
        }
        if (trailing != null) trailing()
    }
}

@Composable
private fun SettingsTab(
    state: HomeState,
    lockEnabled: Boolean,
    hideAmounts: Boolean,
    captureOn: Boolean,
    onImport: () -> Unit,
    onMenu: (MenuAction) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        HeaderBand("Settings")
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SettingsGroup("Getting payments in") {
            if (AUTO_CAPTURE) SettingsRow(
                title = "Auto-capture",
                subtitle = if (captureOn) "On. New payments are read from notifications." else "Off. Turn it on to add payments by themselves."
            ) { onMenu(MenuAction.CAPTURE) }
            SettingsRow(title = "Import a statement", subtitle = "PDF, Excel, CSV or Word from your bank") { onImport() }
            }

            SettingsGroup("Sorting") {
            SettingsRow(title = "Categories", subtitle = "Add your own or remove ones you do not use") { onMenu(MenuAction.CATEGORIES) }
            SettingsRow(title = "Payee rules", subtitle = "Where payments to a person or shop are sorted") { onMenu(MenuAction.RULES) }
            if (state.hasAny) {
                SettingsRow(title = "Re-apply categories", subtitle = "Sort everything again with your rules") { onMenu(MenuAction.RECATEGORIZE) }
            }
            }

            SettingsGroup("Your data") {
            if (state.hasAny) {
                SettingsRow(title = "Back up data", subtitle = "Save a file, with an optional password") { onMenu(MenuAction.BACKUP) }
                SettingsRow(title = "Export as Excel", subtitle = "Two sheets: every payment, and totals by category") { onMenu(MenuAction.EXPORT_XLSX) }
                SettingsRow(title = "Export as CSV", subtitle = "A plain file for any spreadsheet app") { onMenu(MenuAction.EXPORT_CSV) }
            }
            SettingsRow(title = "Restore from backup") { onMenu(MenuAction.RESTORE) }
            }

            SettingsGroup("Look and privacy") {
            SettingsRow(title = "Appearance", subtitle = "Colours, light or dark, app icon") { onMenu(MenuAction.APPEARANCE) }
            SettingsRow(
                title = "Hide amounts",
                subtitle = "Mask every figure on screen",
                trailing = { FlatToggle(hideAmounts) { onMenu(MenuAction.HIDE) } }
            ) { onMenu(MenuAction.HIDE) }
            SettingsRow(
                title = "App lock",
                subtitle = "Ask for your fingerprint or screen lock",
                trailing = { FlatToggle(lockEnabled) { onMenu(MenuAction.LOCK) } }
            ) { onMenu(MenuAction.LOCK) }
            SettingsRow(title = "Privacy and terms") { onMenu(MenuAction.ABOUT) }
            }

            if (state.hasAny) {
                SettingsGroup("Start over") {
                SettingsRow(title = "Clear all data", subtitle = "Removes everything from this phone", danger = true) { onMenu(MenuAction.CLEAR) }
                }
            }
        }
    }
}
