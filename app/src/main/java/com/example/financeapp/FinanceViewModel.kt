package com.example.financeapp

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

enum class TypeFilter { ALL, EXPENSES, INCOME }

enum class UiAction { UNDO_DELETE, REVIEW_DUPLICATES }

/** A short message shown in the bottom strip, optionally with one action. */
data class UiEvent(val text: String, val action: UiAction? = null)

data class CategoryTotal(val category: String, val amount: Double)

data class Summary(
    val income: Double = 0.0,
    val expenses: Double = 0.0,
    val invested: Double = 0.0,
    val redeemed: Double = 0.0
) {
    val net: Double get() = income - expenses
    val savingsRate: Double? get() = if (income > 0) (net / income) else null
}

data class BudgetStatus(val category: String, val limit: Double, val spent: Double) {
    val fraction: Double get() = if (limit > 0) spent / limit else 0.0
}

data class TrendPoint(val month: YearMonth, val income: Double, val expenses: Double, val category: Double)

data class RuleRow(val key: String, val category: String, val count: Int)

/** Spending in [base] compared with [previous]. Positive percent means more spending. */
data class SpendingChange(val base: YearMonth, val previous: YearMonth, val percent: Int)

data class ImportReport(val added: Int, val skipped: List<Transaction>)

enum class CategoryKind { BUILT_IN, CUSTOM, REQUIRED }

data class CategoryInfo(val name: String, val kind: CategoryKind, val keywords: String, val count: Int)

data class HomeState(
    val loaded: Boolean = false,
    val hasAny: Boolean = false,
    val importing: Boolean = false,
    val months: List<YearMonth> = emptyList(),
    val selectedMonth: YearMonth? = null,
    val summary: Summary = Summary(),
    val categories: List<CategoryTotal> = emptyList(),
    val grouped: List<Pair<LocalDate, List<Transaction>>> = emptyList(),
    val query: String = "",
    val filter: TypeFilter = TypeFilter.ALL,
    val budgetMonth: YearMonth? = null,
    val budgets: List<BudgetStatus> = emptyList(),
    val trend: List<TrendPoint> = emptyList(),
    val trendCategory: String? = null,
    val trendChoices: List<String> = emptyList(),
    val recurring: List<RecurringPayment> = emptyList(),
    val rules: List<RuleRow> = emptyList(),
    val categoryOptions: List<String> = Categorizer.allCategories,
    val expenseOptions: List<String> = Categorizer.expenseCategories,
    val categoryInfos: List<CategoryInfo> = emptyList(),
    val removedCategories: List<String> = emptyList(),
    val categoryFilter: String? = null,
    val payeeFilter: String? = null,
    val spendingChange: SpendingChange? = null,
    val insights: InsightsData = InsightsData(),
    val forecast: Forecast? = null,
    val goals: List<GoalRow> = emptyList(),
    val pending: List<Captured> = emptyList(),
    val days: Map<LocalDate, DayTotal> = emptyMap(),
    val monthTotals: Map<YearMonth, MonthTotal> = emptyMap(),
    val budgetLimit: Double = 0.0,
    val roomToday: Double? = null
)

/** One day on the calendar: what was spent, in how many payments, and every payment that day. */
data class DayTotal(val spent: Double, val count: Int, val payments: List<Transaction>)

/** Spending in a month, and the part of it that falls in categories with a budget. */
data class MonthTotal(val spent: Double, val inBudgets: Double, val byCategory: List<CategoryTotal> = emptyList())

/** A savings goal with what it needs per month. */
data class GoalRow(val goal: Goal, val monthlyNeed: Double?) {
    val fraction: Double get() = if (goal.target > 0) (goal.saved / goal.target).coerceIn(0.0, 1.0) else 0.0
    val done: Boolean get() = goal.saved >= goal.target
}

data class InsightsData(
    val topSpending: List<PayeeTotal> = emptyList(),
    val topIncome: List<PayeeTotal> = emptyList(),
    val biggest: List<BigPayment> = emptyList(),
    val weekday: List<Double>? = null
)

/** Narrows the transaction list to one category or one payee. */
data class DrillDown(val category: String? = null, val payee: String? = null)

data class PasswordPrompt(val uri: Uri, val wrong: Boolean)

// ---- internal working types ------------------------------------------------------------

internal class Entry(val t: Transaction, val date: LocalDate, val key: String) {
    val month: YearMonth = YearMonth.from(date)
}

internal class MonthAgg {
    var income = 0.0
    var expenses = 0.0
    var invested = 0.0
    var redeemed = 0.0
    val byCategory = HashMap<String, Double>()
}

internal class Derived(
    val entries: List<Entry>,
    val months: List<YearMonth>,
    val monthly: Map<YearMonth, MonthAgg>,
    val recurring: List<RecurringPayment>,
    val rules: List<RuleRow>,
    val budgets: List<Budget>,
    val topCategories: List<String>,
    val config: CategoryConfig,
    val categoryInfos: List<CategoryInfo>,
    val removedCategories: List<String>,
    val goals: List<Goal>,
    val pending: List<Captured>,
    val days: Map<LocalDate, DayTotal>,
    val monthTotals: Map<YearMonth, MonthTotal>
)

internal class Inputs(
    val month: YearMonth?,
    val query: String,
    val filter: TypeFilter,
    val trendCategory: String?,
    val categoryFilter: String?,
    val payeeFilter: String?
)

class FinanceViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.get(application).transactionDao()

    private val month = MutableStateFlow<YearMonth?>(null)
    private val query = MutableStateFlow("")
    private val typeFilter = MutableStateFlow(TypeFilter.ALL)
    private val trendCategory = MutableStateFlow<String?>(null)
    private val drill = MutableStateFlow(DrillDown())
    private val importing = MutableStateFlow(false)

    private val _passwordPrompt = MutableStateFlow<PasswordPrompt?>(null)
    val passwordPrompt: StateFlow<PasswordPrompt?> = _passwordPrompt

    private val _restorePrompt = MutableStateFlow<PasswordPrompt?>(null)
    val restorePrompt: StateFlow<PasswordPrompt?> = _restorePrompt

    private val _report = MutableStateFlow<ImportReport?>(null)
    val report: StateFlow<ImportReport?> = _report

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var lastDeleted: Transaction? = null

    init {
        // old captured payments that were already handled are not kept forever
        viewModelScope.launch(Dispatchers.IO) {
            dao.pruneCaptured(System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000)
        }
    }

    // Heavy work (months, recurring, rule counts) only reruns when the data changes,
    // not on every keystroke in the search box.
    private val core = combine(dao.getAllTransactions(), dao.getRulesFlow(), dao.getBudgetsFlow()) { a, r, b ->
        Triple(a, r, b)
    }
    private val extras = combine(dao.getCustomFlow(), dao.getHiddenFlow(), dao.getGoalsFlow()) { c, h, g ->
        Triple(c, h, g)
    }
    private val derived: Flow<Derived> = combine(core, extras, dao.getPendingFlow()) { (all, rules, budgets), (custom, hidden, goals), pending ->
        derive(all, rules, budgets, custom, hidden, goals, pending)
    }.flowOn(Dispatchers.Default)

    private var insightsCache: Triple<Derived, YearMonth?, InsightsData>? = null

    private val inputs: Flow<Inputs> = combine(month, query, typeFilter, trendCategory, drill) { m, q, f, c, dr ->
        Inputs(m, q, f, c, dr.category, dr.payee)
    }

    val state: StateFlow<HomeState> = combine(derived, inputs, importing) { d, i, imp -> buildState(d, i, imp) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    private fun derive(
        all: List<Transaction>,
        rules: List<MerchantRule>,
        budgets: List<Budget>,
        custom: List<CustomCategory>,
        hidden: List<HiddenCategory>,
        goals: List<Goal>,
        pending: List<Captured>
    ): Derived {
        val config = CategoryConfig(custom.map { it.name to it.keywords }, hidden.map { it.name }.toSet())
        val categoryCounts = HashMap<String, Int>()
        val zone = ZoneId.systemDefault()
        val entries = all.map {
            Entry(it, Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate(), Categorizer.merchantKey(it.description))
        }

        val monthly = HashMap<YearMonth, MonthAgg>()
        val categoryTotals = HashMap<String, Double>()
        val keyCounts = HashMap<String, Int>()
        for (e in entries) {
            val t = e.t
            val agg = monthly.getOrPut(e.month) { MonthAgg() }
            when {
                t.isInvestment ->
                    if (t.type == TransactionType.DEBIT) agg.invested += t.amount else agg.redeemed += t.amount
                t.type == TransactionType.CREDIT -> agg.income += t.amount
                else -> {
                    agg.expenses += t.amount
                    agg.byCategory[t.category] = (agg.byCategory[t.category] ?: 0.0) + t.amount
                    categoryTotals[t.category] = (categoryTotals[t.category] ?: 0.0) + t.amount
                }
            }
            categoryCounts[t.category] = (categoryCounts[t.category] ?: 0) + 1
            val k = e.key
            if (k.isNotEmpty()) keyCounts[k] = (keyCounts[k] ?: 0) + 1
        }

        val recurring = Recurring.detect(
            all.filter { it.type == TransactionType.DEBIT && !it.isInvestment }
                .map { TxnLite(it.date, it.description, it.amount, it.category) }
        )
        val ruleRows = rules.map { RuleRow(it.key, it.category, keyCounts[it.key] ?: 0) }
        val top = categoryTotals.entries.sortedByDescending { it.value }.take(5).map { it.key }
        val infos = config.active.map { name ->
            val kind = when {
                name in Categorizer.REQUIRED -> CategoryKind.REQUIRED
                name in config.customNames && name !in Categorizer.allCategories -> CategoryKind.CUSTOM
                else -> CategoryKind.BUILT_IN
            }
            CategoryInfo(name, kind, config.keywordsByName[name].orEmpty(), categoryCounts[name] ?: 0)
        }
        val removed = Categorizer.allCategories.filter { it in config.hidden }

        val days = entries.groupBy { it.date }.mapValues { (_, es) ->
            val spending = es.filter { it.t.type == TransactionType.DEBIT && !it.t.isInvestment }
            DayTotal(spending.sumOf { it.t.amount }, spending.size, es.map { it.t })
        }
        val monthTotals = monthly.mapValues { (_, a) ->
            MonthTotal(
                a.expenses,
                budgets.sumOf { a.byCategory[it.category] ?: 0.0 },
                a.byCategory.entries.filter { it.value > 0 }
                    .sortedByDescending { it.value }.map { CategoryTotal(it.key, it.value) }
            )
        }

        return Derived(
            days = days,
            monthTotals = monthTotals,
            entries = entries,
            months = monthly.keys.sortedDescending(),
            monthly = monthly,
            recurring = recurring,
            rules = ruleRows,
            budgets = budgets,
            topCategories = top,
            config = config,
            categoryInfos = infos,
            removedCategories = removed,
            goals = goals,
            pending = pending
        )
    }

    private fun sumAll(all: Collection<MonthAgg>): MonthAgg {
        val r = MonthAgg()
        for (a in all) {
            r.income += a.income
            r.expenses += a.expenses
            r.invested += a.invested
            r.redeemed += a.redeemed
            for ((k, v) in a.byCategory) r.byCategory[k] = (r.byCategory[k] ?: 0.0) + v
        }
        return r
    }

    private fun buildState(d: Derived, i: Inputs, imp: Boolean): HomeState {
        val selected = i.month?.takeIf { it in d.months }
        val agg: MonthAgg = if (selected != null) (d.monthly[selected] ?: MonthAgg()) else sumAll(d.monthly.values)

        val period = if (selected == null) d.entries else d.entries.filter { it.month == selected }
        val needle = i.query.trim()
        // typing 250 or 1,200.50 also finds payments of that amount
        val amountNeedle = needle.replace(",", "").removePrefix("\u20B9").trim()
            .takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() || c == '.' } }
        val visible = period.filter { e ->
            val typeOk = when (i.filter) {
                TypeFilter.ALL -> true
                TypeFilter.EXPENSES -> e.t.type == TransactionType.DEBIT
                TypeFilter.INCOME -> e.t.type == TransactionType.CREDIT
            }
            val categoryOk = i.categoryFilter == null || e.t.category == i.categoryFilter
            val payeeOk = i.payeeFilter == null || e.key == i.payeeFilter
            typeOk && categoryOk && payeeOk && (needle.isEmpty() ||
                e.t.description.contains(needle, ignoreCase = true) ||
                e.t.category.contains(needle, ignoreCase = true) ||
                e.t.note.contains(needle, ignoreCase = true) ||
                (amountNeedle != null && String.format(java.util.Locale.ENGLISH, "%.2f", e.t.amount).contains(amountNeedle)))
        }
        val grouped = visible.groupBy { it.date }.map { (date, es) -> date to es.map { it.t } }

        // Budgets are monthly. With "All time" selected they track the latest month with data.
        val budgetMonth = selected ?: d.months.firstOrNull()
        val spentMap: Map<String, Double> = budgetMonth?.let { d.monthly[it]?.byCategory } ?: emptyMap()
        val budgets = d.budgets
            .map { BudgetStatus(it.category, it.monthlyLimit, spentMap[it.category] ?: 0.0) }
            .sortedByDescending { it.fraction }

        // The selected month against the one before it; "All time" totals have nothing to compare with.
        val changeBase = selected
        val spendingChange = changeBase?.let { base ->
            val prev = base.minusMonths(1)
            val now = d.monthly[base]?.expenses ?: 0.0
            val before = d.monthly[prev]?.expenses ?: 0.0
            if (before > 0 && now > 0) SpendingChange(base, prev, (((now - before) / before) * 100).roundToInt()) else null
        }

        // Insights depend only on the data and the chosen month, so they are cached while you type.
        val cached = insightsCache
        val insights = if (cached != null && cached.first === d && cached.second == selected) {
            cached.third
        } else {
            val rows = period.filter { !it.t.isInvestment }.map {
                InsightRow(it.date, it.key, it.t.description, it.t.amount, it.t.type, it.t.category)
            }
            InsightsData(
                topSpending = Insights.topPayees(rows, TransactionType.DEBIT),
                topIncome = Insights.topPayees(rows, TransactionType.CREDIT),
                biggest = Insights.biggest(rows),
                weekday = Insights.weekday(rows)
            ).also { insightsCache = Triple(d, selected, it) }
        }

        val today = LocalDate.now()
        val thisMonth = d.monthly[YearMonth.from(today)]
        val forecast = thisMonth?.let { agg ->
            val budgetLeft = if (d.budgets.isEmpty()) null
            else d.budgets.sumOf { maxOf(0.0, it.monthlyLimit - (agg.byCategory[it.category] ?: 0.0)) }
            Insights.forecast(agg.expenses, today, budgetLeft)
        }

        val goalRows = d.goals.map {
            val deadline = it.deadline?.let { ms -> Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate() }
            GoalRow(it, GoalMath.monthlyNeed(it.target, it.saved, deadline, today))
        }

        // Today's share of whatever is left in the budgets.
        val budgetLimit = d.budgets.sumOf { it.monthlyLimit }
        val budgeted = d.budgets.map { it.category }.toSet()
        val roomToday = if (budgetLimit <= 0) null else {
            val spentToday = d.days[today]?.payments.orEmpty()
                .filter { it.type == TransactionType.DEBIT && !it.isInvestment && it.category in budgeted }
                .sumOf { it.amount }
            val left = budgetLimit - (d.monthTotals[YearMonth.from(today)]?.inBudgets ?: 0.0)
            DayBook.roomToday(left, spentToday, today)
        }

        val tc = i.trendCategory?.takeIf { it in d.topCategories }
        val trend = d.months.take(6).reversed().map { m ->
            val a = d.monthly[m] ?: MonthAgg()
            TrendPoint(m, a.income, a.expenses, if (tc != null) (a.byCategory[tc] ?: 0.0) else a.expenses)
        }

        return HomeState(
            loaded = true,
            hasAny = d.entries.isNotEmpty(),
            importing = imp,
            months = d.months,
            selectedMonth = selected,
            summary = Summary(agg.income, agg.expenses, agg.invested, agg.redeemed),
            categories = agg.byCategory.entries.sortedByDescending { it.value }.map { CategoryTotal(it.key, it.value) },
            grouped = grouped,
            query = i.query,
            filter = i.filter,
            budgetMonth = budgetMonth,
            budgets = budgets,
            trend = trend,
            trendCategory = tc,
            trendChoices = d.topCategories,
            recurring = d.recurring,
            rules = d.rules,
            categoryOptions = d.config.active,
            expenseOptions = d.config.expenseOptions,
            categoryInfos = d.categoryInfos,
            removedCategories = d.removedCategories,
            categoryFilter = i.categoryFilter,
            payeeFilter = i.payeeFilter,
            spendingChange = spendingChange,
            insights = insights,
            forecast = forecast,
            goals = goalRows,
            pending = d.pending,
            days = d.days,
            monthTotals = d.monthTotals,
            budgetLimit = budgetLimit,
            roomToday = roomToday
        )
    }

    private suspend fun loadConfig(): CategoryConfig = CategoryConfig(
        dao.getCustomOnce().map { it.name to it.keywords },
        dao.getHiddenOnce().map { it.name }.toSet()
    )

    // ---- simple setters ----------------------------------------------------------------

    fun selectMonth(m: YearMonth?) { month.value = m }
    fun setQuery(q: String) { query.value = q }
    fun setFilter(f: TypeFilter) { typeFilter.value = f }
    fun setTrendCategory(c: String?) { trendCategory.value = c }
    fun dismissPasswordPrompt() { _passwordPrompt.value = null }
    fun dismissRestorePrompt() { _restorePrompt.value = null }
    fun setCategoryFilter(c: String?) { drill.value = DrillDown(category = c) }
    fun setPayeeFilter(key: String?) { drill.value = DrillDown(payee = key) }
    fun clearDrillDown() { drill.value = DrillDown() }

    // ---- import ------------------------------------------------------------------------

    fun importStatement(uri: Uri, password: String = "") {
        if (importing.value) return
        viewModelScope.launch {
            importing.value = true
            try {
                val result = withContext(Dispatchers.IO) {
                    val rows = StatementParser.parseUri(getApplication<Application>(), uri, password)
                    val rules = dao.getRules().associate { it.key to it.category }
                    val all = StatementParser.toEntities(rows, rules, loadConfig())

                    // payments that auto-capture already recorded are not added a second time
                    val auto = dao.autoTransactions().map {
                        StatementMatch.AutoRow(it.id, it.date, it.type, it.amount, Categorizer.merchantKey(it.description))
                    }
                    val used = HashSet<Long>()
                    val entities = ArrayList<Transaction>()
                    val alreadyCaptured = ArrayList<Transaction>()
                    for (e in all) {
                        val match = StatementMatch.find(
                            auto, used, e.date, e.type, e.amount, Categorizer.merchantKey(e.description)
                        )
                        if (match != null) {
                            used.add(match)
                            alreadyCaptured.add(e)
                        } else {
                            entities.add(e)
                        }
                    }

                    val ids = dao.insertAll(entities)
                    ImportReport(
                        added = ids.count { it != -1L },
                        skipped = alreadyCaptured + entities.filterIndexed { index, _ -> ids[index] == -1L }
                    )
                }
                _passwordPrompt.value = null
                val skipped = result.skipped.size
                _report.value = if (skipped > 0) result else null
                val total = result.added + skipped
                val text = when {
                    result.added == 0 -> "All $total transactions were already imported"
                    skipped == 0 -> "Imported ${result.added} transactions"
                    else -> "Imported ${result.added} new transactions, $skipped duplicates skipped"
                }
                _events.send(UiEvent(text, if (skipped > 0) UiAction.REVIEW_DUPLICATES else null))
            } catch (e: CancellationException) {
                throw e
            } catch (e: PasswordRequiredException) {
                _passwordPrompt.value = PasswordPrompt(uri, e.wrongPassword)
            } catch (e: StatementException) {
                _passwordPrompt.value = null
                _events.send(UiEvent(e.message ?: "Could not import that file"))
            } catch (e: Exception) {
                _passwordPrompt.value = null
                _events.send(UiEvent("Could not read that file (${e.localizedMessage ?: e.javaClass.simpleName})"))
            } finally {
                importing.value = false
            }
        }
    }

    /** Adds one skipped duplicate back as a genuine repeat. */
    fun addAnyway(t: Transaction) {
        viewModelScope.launch(Dispatchers.IO) {
            val seq = dao.nextSeq(t.date, t.description, t.amount)
            dao.insertOne(t.copy(id = 0, seq = seq))
            val current = _report.value
            if (current != null) {
                val left = current.skipped.filter { it !== t }
                _report.value = if (left.isEmpty()) null else current.copy(skipped = left)
            }
        }
    }

    fun clearReport() { _report.value = null }

    // ---- categories and payee rules ----------------------------------------------------

    private suspend fun applyRule(key: String, category: String): Int {
        val investment = category == Categorizer.INVESTMENT
        dao.upsertRule(MerchantRule(key, category))
        val ids = dao.getAllOnce()
            .filter { Categorizer.merchantKey(it.description) == key }
            .map { it.id }
        ids.chunked(500).forEach { dao.updateCategoryForIds(it, category, investment) }
        return ids.size
    }

    /** With [applyToSimilar], every payment to the same payee moves and the choice is remembered. */
    fun updateCategory(t: Transaction, category: String, applyToSimilar: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val key = Categorizer.merchantKey(t.description)
            if (applyToSimilar && key.isNotEmpty()) {
                val n = applyRule(key, category)
                _events.send(UiEvent("Moved $n payments to $category"))
            } else {
                dao.updateCategory(t.id, category, category == Categorizer.INVESTMENT)
            }
        }
    }

    fun changeRule(key: String, category: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val n = applyRule(key, category)
            _events.send(UiEvent("Rule saved, $n payments moved to $category"))
        }
    }

    fun removeRule(key: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteRule(key)
            _events.send(UiEvent("Rule removed. Payments keep their category until you re-apply categories"))
        }
    }

    /** Re-runs learned rules and keywords over everything already imported. */
    fun recategorizeAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val rules = dao.getRules().associate { it.key to it.category }
            val config = loadConfig()
            val groups = HashMap<Pair<String, Boolean>, MutableList<Long>>()
            for (t in dao.getAllOnce()) {
                val (cat, inv) = Categorizer.classify(t.description, t.type, rules, config)
                if (cat != t.category || inv != t.isInvestment) {
                    groups.getOrPut(cat to inv) { mutableListOf() }.add(t.id)
                }
            }
            var changed = 0
            for ((k, ids) in groups) {
                ids.chunked(500).forEach { dao.updateCategoryForIds(it, k.first, k.second) }
                changed += ids.size
            }
            _events.send(UiEvent(if (changed == 0) "Categories are already up to date" else "Updated $changed transactions"))
        }
    }

    // ---- managing categories -----------------------------------------------------------

    /**
     * Adds a category of the user's own. Keywords are optional; with [sortExisting] the payments
     * that match them are moved in straight away (payments with a learned payee rule are left alone).
     */
    fun addCategory(name: String, keywords: String, sortExisting: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val clean = name.trim().replace(Regex("\\s+"), " ").take(30)
            if (clean.length < 2) {
                _events.send(UiEvent("Category names need at least 2 characters"))
                return@launch
            }
            val config = loadConfig()
            if (config.active.any { it.equals(clean, ignoreCase = true) }) {
                _events.send(UiEvent("A category called $clean already exists"))
                return@launch
            }
            val builtIn = Categorizer.allCategories.firstOrNull { it.equals(clean, ignoreCase = true) }
            if (builtIn != null) {
                dao.unhide(builtIn)
                _events.send(UiEvent("$builtIn is back"))
                return@launch
            }
            val normalized = Categorizer.parseKeywords(keywords).joinToString(", ")
            dao.upsertCustom(CustomCategory(clean, normalized))

            var moved = 0
            if (sortExisting && normalized.isNotEmpty()) {
                val updated = loadConfig()
                val rules = dao.getRules().associate { it.key to it.category }
                val ids = dao.getAllOnce()
                    .filter { Categorizer.merchantKey(it.description) !in rules && updated.matches(clean, it.description) }
                    .map { it.id }
                ids.chunked(500).forEach { dao.updateCategoryForIds(it, clean, false) }
                moved = ids.size
            }
            _events.send(UiEvent(if (moved > 0) "Added $clean and sorted $moved payments into it" else "Added $clean"))
        }
    }

    /** Removes a category. Its payments move to Other (spending) or Income (credits). */
    fun removeCategory(name: String) {
        if (name in Categorizer.REQUIRED) return
        viewModelScope.launch(Dispatchers.IO) {
            val config = loadConfig()
            val isCustom = name in config.customNames && name !in Categorizer.allCategories
            val affected = dao.getAllOnce().count { it.category == name }
            dao.moveCategory(name, "Other", TransactionType.DEBIT)
            dao.moveCategory(name, "Income", TransactionType.CREDIT)
            dao.deleteRulesForCategory(name)
            dao.deleteBudget(name)
            if (isCustom) dao.deleteCustom(name) else dao.hide(HiddenCategory(name))
            _events.send(UiEvent(if (affected > 0) "Removed $name, $affected payments moved to Other" else "Removed $name"))
        }
    }

    /** Brings a removed built-in category back. */
    fun restoreCategory(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.unhide(name)
            _events.send(UiEvent("$name is back. Use Re-apply categories to sort payments into it"))
        }
    }

    // ---- add, delete, undo -------------------------------------------------------------

    fun addManual(date: Long, description: String, amount: Double, type: TransactionType, category: String?, note: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            val desc = StatementParsing.cleanDescription(description)
            val value = Math.round(amount * 100) / 100.0
            val (cat, inv) = if (category != null) {
                category to (category == Categorizer.INVESTMENT)
            } else {
                val rules = dao.getRules().associate { it.key to it.category }
                Categorizer.classify(desc, type, rules, loadConfig())
            }
            val seq = dao.nextSeq(date, desc, value)
            dao.insertOne(
                Transaction(date = date, description = desc, amount = value, type = type, category = cat, isInvestment = inv, seq = seq, note = note.trim().take(200))
            )
            _events.send(UiEvent("Payment added to $cat"))
        }
    }

    /** Edits the details of one payment. Changing between expense and income re-sorts its category. */
    fun updateDetails(t: Transaction, date: Long, description: String, amount: Double, type: TransactionType, note: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            val desc = StatementParsing.cleanDescription(description)
            val value = Math.round(amount * 100) / 100.0
            val sameKey = date == t.date && desc == t.description && value == t.amount
            val seq = if (sameKey) t.seq else dao.nextSeq(date, desc, value)
            dao.updateDetails(t.id, date, desc, value, type, seq, note.trim().take(200))
            if (type != t.type) {
                val rules = dao.getRules().associate { it.key to it.category }
                val (cat, inv) = Categorizer.classify(desc, type, rules, loadConfig())
                dao.updateCategory(t.id, cat, inv)
            }
            _events.send(UiEvent("Payment updated"))
        }
    }

    fun delete(t: Transaction) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteById(t.id)
            lastDeleted = t
            _events.send(UiEvent("Payment deleted", UiAction.UNDO_DELETE))
        }
    }

    fun undoDelete() {
        val t = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch(Dispatchers.IO) { dao.insertOne(t) }
    }

    fun clearAll() {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteAll()
            dao.deleteAllRules()
            dao.deleteAllBudgets()
            dao.deleteAllCustom()
            dao.deleteAllHidden()
            dao.deleteAllGoals()
            dao.deleteAllCaptured()
            lastDeleted = null
            _report.value = null
        }
    }

    // ---- auto-capture review ----------------------------------------------------------

    fun approveCapture(c: Captured) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = CaptureProcessor.addTransaction(dao, c)
            dao.updateCaptured(c.id, CaptureStatus.ADDED, id)
        }
    }

    fun approveAllCaptures(list: List<Captured>) {
        viewModelScope.launch(Dispatchers.IO) {
            for (c in list) {
                val id = CaptureProcessor.addTransaction(dao, c)
                dao.updateCaptured(c.id, CaptureStatus.ADDED, id)
            }
            _events.send(UiEvent("Added ${list.size} payments"))
        }
    }

    fun dismissCapture(c: Captured) {
        viewModelScope.launch(Dispatchers.IO) { dao.updateCaptured(c.id, CaptureStatus.DISMISSED, null) }
    }

    // ---- goals -------------------------------------------------------------------------

    fun saveGoal(existing: Goal?, name: String, target: Double, deadline: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            val clean = name.trim().replace(Regex("\\s+"), " ").take(40)
            if (clean.isEmpty() || target <= 0) return@launch
            if (existing == null) {
                dao.upsertGoal(Goal(name = clean, target = target, saved = 0.0, deadline = deadline))
                _events.send(UiEvent("Goal added"))
            } else {
                dao.upsertGoal(existing.copy(name = clean, target = target, deadline = deadline))
            }
        }
    }

    /** Adds to (or with a negative [delta] takes out of) what has been saved. */
    fun contribute(goal: Goal, delta: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = maxOf(0.0, Math.round((goal.saved + delta) * 100) / 100.0)
            dao.upsertGoal(goal.copy(saved = saved))
            if (saved >= goal.target && goal.saved < goal.target) {
                _events.send(UiEvent("${goal.name} is fully funded"))
            }
        }
    }

    fun deleteGoal(goal: Goal) {
        viewModelScope.launch(Dispatchers.IO) { dao.deleteGoal(goal.id) }
    }

    // ---- budgets -----------------------------------------------------------------------

    fun setBudget(category: String, limit: Double) {
        viewModelScope.launch(Dispatchers.IO) { dao.upsertBudget(Budget(category, limit)) }
    }

    fun removeBudget(category: String) {
        viewModelScope.launch(Dispatchers.IO) { dao.deleteBudget(category) }
    }

    // ---- backup and restore ------------------------------------------------------------

    /** Saves a backup. A non-empty [password] encrypts the file. */
    fun exportTo(uri: Uri, password: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val tx = dao.getAllOnce()
                val json = Backup.build(
                    tx, dao.getRules(), dao.getBudgetsOnce(), dao.getCustomOnce(), dao.getHiddenOnce(),
                    dao.getGoalsOnce()
                )
                var bytes = json.toByteArray(Charsets.UTF_8)
                if (password.isNotEmpty()) bytes = BackupCrypto.encrypt(bytes, password)
                writeTo(uri, bytes)
                val how = if (password.isNotEmpty()) "Encrypted backup" else "Backup"
                _events.send(UiEvent("$how saved with ${tx.size} transactions"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: StatementException) {
                _events.send(UiEvent(e.message ?: "Backup failed"))
            } catch (e: Exception) {
                _events.send(UiEvent("Backup failed (${e.localizedMessage ?: e.javaClass.simpleName})"))
            }
        }
    }

    private suspend fun exportRows(): List<ExportRow> {
        val zone = ZoneId.systemDefault()
        return dao.getAllOnce().sortedBy { it.date }.map {
            ExportRow(
                Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate(),
                it.description, it.amount, it.type, it.category, it.note
            )
        }
    }

    /** Saves every payment with its category as a CSV for a spreadsheet. */
    fun exportCsv(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val rows = exportRows()
                writeTo(uri, CsvExport.build(rows).toByteArray(Charsets.UTF_8))
                _events.send(UiEvent("Exported ${rows.size} payments to CSV"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: StatementException) {
                _events.send(UiEvent(e.message ?: "Export failed"))
            } catch (e: Exception) {
                _events.send(UiEvent("Export failed (${e.localizedMessage ?: e.javaClass.simpleName})"))
            }
        }
    }

    /** Saves an Excel file: every payment on one sheet and spending totals by category on another. */
    fun exportXlsx(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val rows = exportRows()
                writeTo(uri, XlsxWriter.build(rows))
                _events.send(UiEvent("Exported ${rows.size} payments to Excel"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: StatementException) {
                _events.send(UiEvent(e.message ?: "Export failed"))
            } catch (e: Exception) {
                _events.send(UiEvent("Export failed (${e.localizedMessage ?: e.javaClass.simpleName})"))
            }
        }
    }

    private fun writeTo(uri: Uri, bytes: ByteArray) {
        val out = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
            ?: throw StatementException("Could not write to that location.")
        out.use { it.write(bytes) }
    }

    /** Merges a backup into the current data. Existing payments are never overwritten. */
    fun restoreFrom(uri: Uri, password: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var bytes = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?.use { it.readBytes() }
                    ?: throw StatementException("Could not open that file.")
                if (BackupCrypto.isEncrypted(bytes)) {
                    if (password.isEmpty()) {
                        _restorePrompt.value = PasswordPrompt(uri, wrong = false)
                        return@launch
                    }
                    bytes = BackupCrypto.decrypt(bytes, password)
                }
                val data = Backup.parse(bytes.toString(Charsets.UTF_8))
                val ids = dao.insertAll(data.transactions)
                data.rules.forEach { dao.upsertRule(it) }
                data.budgets.forEach { dao.upsertBudget(it) }
                data.customCategories.forEach { dao.upsertCustom(it) }
                data.hiddenCategories.forEach { dao.hide(it) }
                // goals have no natural key, so a goal with the same name and target is not added twice
                val have = dao.getGoalsOnce()
                data.goals.filter { g -> have.none { it.name.equals(g.name, true) && it.target == g.target } }
                    .forEach { dao.upsertGoal(it) }
                _restorePrompt.value = null
                val added = ids.count { it != -1L }
                val present = data.transactions.size - added
                _events.send(UiEvent("Restored $added transactions, $present were already here"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: WrongPasswordException) {
                _restorePrompt.value = PasswordPrompt(uri, wrong = true)
            } catch (e: StatementException) {
                _restorePrompt.value = null
                _events.send(UiEvent(e.message ?: "Restore failed"))
            } catch (e: Exception) {
                _restorePrompt.value = null
                _events.send(UiEvent("Restore failed (${e.localizedMessage ?: e.javaClass.simpleName})"))
            }
        }
    }
}
