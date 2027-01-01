package com.example.financeapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

/** A titled block with an optional action written beside the title. */
@Composable
internal fun Section(
    title: String,
    caption: String? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    content: @Composable () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(title, actionLabel, onAction)
        if (caption != null) Caption(caption, Modifier.padding(bottom = 6.dp))
        content()
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = LocalTokens.current.muted)
}

// ----------------------------------------------------------------- spending by category

@Composable
internal fun CategorySection(categories: List<CategoryTotal>, total: Double, selected: String?, onSelect: (String) -> Unit) {
    val t = LocalTokens.current
    Section("Where it went", "Tap a category to see its payments") {
        categories.take(8).forEach { c ->
            val fraction = if (total > 0) (c.amount / total).toFloat().coerceIn(0f, 1f) else 0f
            Row(
                Modifier.fillMaxWidth().clickable { onSelect(c.category) }.padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SignBoard(c.category)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            c.category,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (c.category == selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Caption("${(fraction * 100).roundToInt()}%", Modifier.padding(horizontal = 12.dp))
                        Text(money(c.amount), style = amountStyle(), maxLines = 1)
                    }
                    PaintBar(fraction, t.bar, Modifier.padding(top = 2.dp), height = 8.dp)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------ budgets

@Composable
internal fun BudgetSection(state: HomeState, onSet: () -> Unit, onEdit: (BudgetStatus) -> Unit) {
    val now = state.budgetMonth == YearMonth.now()
    val caption = state.budgetMonth?.takeIf { state.budgets.isNotEmpty() }?.let {
        if (now) "The upright line marks today" else "For ${Labels.monthLong(it)}"
    }
    Section("Budgets", caption, "Set budget", onSet) {
        if (state.budgets.isEmpty()) {
            Empty("No budgets yet. Set a monthly limit for a category and it is tracked here.")
        } else {
            val marker = if (now) DayBook.monthProgress(LocalDate.now()) else null
            state.budgets.forEach { b -> BudgetRow(b, marker) { onEdit(b) } }
        }
    }
}

@Composable
private fun BudgetRow(b: BudgetStatus, marker: Float?, onClick: () -> Unit) {
    val t = LocalTokens.current
    val over = b.spent > b.limit
    val close = !over && b.fraction >= 0.8
    val rest = money(abs(b.limit - b.spent))
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        OfRow(b.category, money(b.spent), money(b.limit))
        PaintBar(b.fraction.toFloat(), if (over) t.brick else if (close) t.ochre else t.bar, marker = marker)
        Caption(
            if (over) "$rest over" else if (close) "Only $rest left" else "$rest left",
            Modifier.padding(top = 2.dp),
            if (over) t.over else t.muted
        )
    }
}

/** "Transport   ₹1,640 of ₹1,500" */
@Composable
private fun OfRow(name: String, amount: String, limit: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        Text(
            name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Text(amount, style = amountStyle(), maxLines = 1)
        Caption(" of $limit", Modifier.padding(start = 4.dp))
    }
}

// ------------------------------------------------------------------------------- charts

private val AXIS_LINE = 16.dp

/** Fixed width for the rupee labels, so the captions under a chart line up with the bars above them. */
private val AXIS_WIDTH = 48.dp

/** Rupee labels on the left, quiet gridlines behind, and [draw] on top. The y function maps a value to pixels. */
@Composable
private fun ChartFrame(ticks: List<Double>, height: Dp, modifier: Modifier = Modifier, draw: DrawScope.(y: (Double) -> Float) -> Unit) {
    val t = LocalTokens.current
    val top = ticks.last()
    Row(modifier.fillMaxWidth().height(height).clearAndSetSemantics {}) {
        Column(Modifier.width(AXIS_WIDTH).fillMaxHeight().padding(end = 8.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
            ticks.reversed().forEach { Text(moneyCompact(it), style = MaterialTheme.typography.labelSmall, color = t.muted, maxLines = 1) }
        }
        Canvas(Modifier.weight(1f).fillMaxHeight().padding(vertical = AXIS_LINE / 2)) {
            val y = { v: Double -> size.height * (1f - (v / top).toFloat()) }
            ticks.forEach { v -> drawRect(t.rule, Offset(0f, y(v)), Size(size.width, 1.dp.toPx())) }
            draw(y)
        }
    }
}

/** A bar standing on the baseline. */
private fun DrawScope.capBar(color: Color, x: Float, top: Float, w: Float) {
    val h = size.height - top
    if (h <= 0f) return
    drawRect(color, Offset(x, top), Size(w, h))
}

@Composable
private fun Swatch(color: Color, label: String, dashed: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dashed) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(2) { Box(Modifier.width(6.dp).height(3.dp).background(color)) }
            }
        } else {
            Box(Modifier.size(12.dp).background(color))
        }
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = LocalTokens.current.muted)
    }
}

@Composable
internal fun TrendSection(state: HomeState, onCategory: (String?) -> Unit) {
    if (state.trend.size < 2) return
    val t = LocalTokens.current
    val category = state.trendCategory
    val tabs: List<Pair<String?, String>> =
        listOf<Pair<String?, String>>(null to "Everything") + state.trendChoices.map { it to it }
    Section("Month by month") {
        TextTabs(tabs, category, onCategory, scroll = true)
        Row(Modifier.padding(top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            if (category == null) Swatch(t.ochre, "Came in")
            Swatch(t.bar, if (category == null) "Went out" else category)
        }
        TrendChart(state.trend, category)
    }
}

@Composable
private fun TrendChart(points: List<TrendPoint>, category: String?) {
    val t = LocalTokens.current
    val ticks = DayBook.ticks(points.maxOf { if (category == null) maxOf(it.income, it.expenses) else it.category })
    ChartFrame(ticks, 176.dp) { y ->
        val slot = size.width / points.size
        val w = minOf(slot * 0.32f, 20.dp.toPx())
        val gap = 0f
        points.forEachIndexed { i, p ->
            val mid = slot * (i + 0.5f)
            if (category == null) {
                capBar(t.ochre, mid - w - gap / 2, y(p.income), w)
                capBar(t.bar, mid + gap / 2, y(p.expenses), w)
            } else {
                capBar(t.bar, mid - w / 2, y(p.category), w)
            }
        }
    }
    // Months and their spending, as a small table under the chart.
    Row(Modifier.fillMaxWidth().padding(start = AXIS_WIDTH, top = 4.dp)) {
        points.forEach { p ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Labels.monthShort(p.month), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                Text(
                    moneyCompact(if (category == null) p.expenses else p.category),
                    style = MaterialTheme.typography.labelSmall, color = t.muted, maxLines = 1
                )
            }
        }
    }
}

// ------------------------------------------------------------------------- recurring

@Composable
internal fun RecurringSection(items: List<RecurringPayment>) {
    if (items.isEmpty()) return
    val monthly = items.sumOf { it.monthlyAmount }
    Section("Recurring payments", "About ${money(monthly)} a month, ${money(monthly * 12)} a year. Cancel what you do not use under AutoPay in your UPI app.") {
        items.take(8).forEach { r ->
            LedgerItem(
                Payee.name(r.label),
                "${r.every}, about ${money(r.typicalAmount)}, last paid ${Labels.dayShort(r.lastDate)}",
                money(r.monthlyAmount) + "/mo"
            )
        }
        if (items.size > 8) Empty("and ${items.size - 8} more")
    }
}

// ----------------------------------------------------------------------------- forecast

@Composable
internal fun ForecastSection(f: Forecast?, days: Map<LocalDate, DayTotal>, limit: Double) {
    if (f == null) return
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        // a few days cannot say where a month is going: rent on the 1st would be multiplied by 31
        val early = f.month.lengthOfMonth() - f.daysLeft < 7
        if (early) BigFigure("${Labels.monthName(f.month)} so far", money(f.spent))
        else BigFigure("${Labels.monthName(f.month)} is heading for", money(f.projected))
        val left = f.budgetLeft
        val perDay = f.budgetPerDay
        Text(
            when {
                left != null && left < 0 -> "You are ${money(-left)} over your budgets."
                left != null && perDay != null ->
                    "${money(left)} left in your budgets. That is ${money(perDay)} a day for ${f.daysLeft} more days."
                left != null -> "${money(left)} left in your budgets."
                else -> "${money(f.spent)} spent so far, about ${money(f.dailyAverage)} a day."
            },
            style = MaterialTheme.typography.bodyLarge
        )
        if (!early) {
            Spacer(Modifier.height(14.dp))
            PaceChart(f, days, limit)
        }
    }
}

/** The month as a painted hill: solid for what is spent, dashed for where it is heading, and a level line for the budget. */
@Composable
private fun PaceChart(f: Forecast, days: Map<LocalDate, DayTotal>, limit: Double) {
    val t = LocalTokens.current
    val length = f.month.lengthOfMonth()
    val soFar = length - f.daysLeft
    val totals = remember(f, days) { DayBook.runningTotals(f.month, soFar) { days[it]?.spent ?: 0.0 } }
    val ticks = DayBook.ticks(maxOf(f.projected, limit, totals.last()))

    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Swatch(t.bar, "Spent")
        Swatch(t.ink, "Heading for", dashed = true)
        if (limit > 0) Swatch(t.over, "Budget ${moneyCompact(limit)}", dashed = true)
    }
    Spacer(Modifier.height(12.dp))
    ChartFrame(ticks, 176.dp) { y ->
        fun x(day: Int) = size.width * day / length
        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)
        val hill = Path()
        hill.moveTo(0f, size.height)
        totals.forEachIndexed { i, v -> hill.lineTo(x(i + 1), y(v)) }
        hill.lineTo(x(soFar), size.height)
        hill.close()
        drawPath(hill, t.bar)
        if (soFar < length) {
            drawLine(t.ink, Offset(x(soFar), y(totals.last())), Offset(size.width, y(f.projected)), 2.dp.toPx(), pathEffect = dash)
        }
        if (limit > 0) {
            drawLine(t.over, Offset(0f, y(limit)), Offset(size.width, y(limit)), 2.dp.toPx(), pathEffect = dash)
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = AXIS_WIDTH, top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(1, length / 2, length).forEach {
            Text("$it ${Labels.monthShort(f.month)}", style = MaterialTheme.typography.labelSmall, color = t.muted)
        }
    }
}

// -------------------------------------------------------------------------- summary bar

/** One thick bar for the period, and a table naming every part with its share and amount. */
@Composable
internal fun FlowBar(income: Double, spent: Double, categories: List<CategoryTotal>) {
    val whole = maxOf(income, spent)
    if (whole <= 0 || LocalHideAmounts.current) return
    val t = LocalTokens.current
    val first = categories.getOrNull(0)
    val second = categories.getOrNull(1)
    val rest = (spent - (first?.amount ?: 0.0) - (second?.amount ?: 0.0)).coerceAtLeast(0.0)
    val parts = listOfNotNull(
        first?.let { Triple(it.category, it.amount, t.bar) },
        second?.let { Triple(it.category, it.amount, t.brick) },
        Triple("Everything else", rest, t.muted),
        Triple("Kept", (income - spent).coerceAtLeast(0.0), t.ochre)
    ).filter { it.second > 0 }
    Column(Modifier.padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(36.dp)) {
            parts.forEach { (_, amount, color) ->
                Box(Modifier.weight((amount / whole).toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(color))
            }
        }
        Spacer(Modifier.height(8.dp))
        parts.forEach { (label, amount, color) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).background(color))
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 10.dp))
                Caption("${(amount / whole * 100).roundToInt()}%", Modifier.padding(end = 14.dp))
                Text(money(amount), style = amountStyle(), maxLines = 1)
            }
        }
    }
}

// ----------------------------------------------------------------------------- insights

private val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@Composable
internal fun InsightsSection(data: InsightsData, onPayee: (String) -> Unit) {
    if (data.topSpending.isEmpty() && data.topIncome.isEmpty()) return
    val t = LocalTokens.current
    var tab by remember { mutableStateOf(0) }
    val list = if (tab == 0) data.topSpending else data.topIncome

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Section("Top payees", "Tap one to see its payments") {
            TextTabs(listOf(0 to "Spending", 1 to "Income"), tab, { tab = it }, scroll = false)
            if (list.isEmpty()) Empty("Nothing here for this period.")
            list.forEach { p ->
                LedgerItem(
                    p.label, if (p.count == 1) "1 payment" else "${p.count} payments",
                    money(p.total), income = tab == 1
                ) { onPayee(p.key) }
            }
        }

        if (data.biggest.isNotEmpty()) {
            Section("Biggest payments") {
                data.biggest.forEach { b -> LedgerItem(Payee.name(b.description), Labels.dayMonth(b.date), money(b.amount)) }
            }
        }

        data.weekday?.let { w ->
            Section("Spending by weekday", "Average spent on each day of the week") {
                Spacer(Modifier.height(8.dp))
                ChartFrame(DayBook.ticks(w.maxOrNull() ?: 0.0), 144.dp) { y ->
                    val slot = size.width / 7
                    val bw = slot * 0.62f
                    w.forEachIndexed { i, v -> capBar(t.bar, slot * (i + 0.5f) - bw / 2, y(v), bw) }
                }
                Row(Modifier.fillMaxWidth().padding(start = AXIS_WIDTH, top = 4.dp)) {
                    w.forEachIndexed { i, v ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(WEEKDAYS[i], style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                            Text(moneyCompact(v), style = MaterialTheme.typography.labelSmall, color = t.muted, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------- goals

@Composable
internal fun GoalsSection(
    goals: List<GoalRow>,
    onAdd: () -> Unit,
    onContribute: (GoalRow) -> Unit,
    onEdit: (GoalRow) -> Unit
) {
    val t = LocalTokens.current
    Section("Saving for", null, "Add goal", onAdd) {
        if (goals.isEmpty()) {
            Empty(
                "Set a goal, like a laptop or a trip, and add money to it as you save. " +
                    "Goals are tracked by hand and stay on this phone."
            )
        }
        goals.forEach { g ->
            Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                OfRow(g.goal.name, money(g.goal.saved), money(g.goal.target))
                PaintBar(g.fraction.toFloat(), t.ochre)
                val deadline = g.goal.deadline
                Caption(
                    when {
                        g.done -> "Fully funded"
                        g.monthlyNeed != null && deadline != null ->
                            "${money(g.monthlyNeed)} a month gets you there by ${Labels.dayShort(deadline)}"
                        else -> "${money(g.goal.target - g.goal.saved)} to go"
                    },
                    Modifier.padding(top = 2.dp)
                )
                Row(Modifier.offset(x = (-12).dp)) {
                    WordAction("Add money") { onContribute(g) }
                    WordAction("Edit") { onEdit(g) }
                }
            }
        }
    }
}
