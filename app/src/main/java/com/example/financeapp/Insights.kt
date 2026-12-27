package com.example.financeapp

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

data class InsightRow(
    val date: LocalDate,
    val key: String,
    val description: String,
    val amount: Double,
    val type: TransactionType,
    val category: String
)

data class PayeeTotal(val key: String, val label: String, val count: Int, val total: Double)

data class BigPayment(val date: LocalDate, val description: String, val amount: Double, val category: String)

/** Where the current month is heading, based on the pace so far. */
data class Forecast(
    val month: YearMonth,
    val spent: Double,
    val dailyAverage: Double,
    val projected: Double,
    val daysLeft: Int,
    val budgetLeft: Double?,
    val budgetPerDay: Double?
)

/** Everything here is computed on the phone from the imported payments. */
object Insights {
    fun label(key: String): String =
        key.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

    fun topPayees(rows: List<InsightRow>, type: TransactionType, limit: Int = 6): List<PayeeTotal> =
        rows.filter { it.type == type && it.key.isNotEmpty() }
            .groupBy { it.key }
            .map { (k, v) -> PayeeTotal(k, label(k), v.size, v.sumOf { it.amount }) }
            .sortedByDescending { it.total }
            .take(limit)

    fun biggest(rows: List<InsightRow>, limit: Int = 5): List<BigPayment> =
        rows.filter { it.type == TransactionType.DEBIT }
            .sortedByDescending { it.amount }
            .take(limit)
            .map { BigPayment(it.date, it.description, it.amount, it.category) }

    /**
     * Average spent on each weekday, Monday first. Null when the payments cover less than two weeks,
     * because a pattern over a few days would mean nothing.
     */
    fun weekday(rows: List<InsightRow>): List<Double>? {
        val spend = rows.filter { it.type == TransactionType.DEBIT }
        if (spend.isEmpty()) return null
        val first = spend.minOf { it.date }
        val last = spend.maxOf { it.date }
        if (ChronoUnit.DAYS.between(first, last) + 1 < 14) return null

        val totals = DoubleArray(7)
        val occurrences = IntArray(7)
        var d = first
        while (!d.isAfter(last)) {
            occurrences[d.dayOfWeek.value - 1]++
            d = d.plusDays(1)
        }
        for (r in spend) totals[r.date.dayOfWeek.value - 1] += r.amount
        return (0..6).map { if (occurrences[it] > 0) totals[it] / occurrences[it] else 0.0 }
    }

    /** [budgetLeft] is what remains across all budgets this month, or null when there are no budgets. */
    fun forecast(spent: Double, today: LocalDate, budgetLeft: Double?): Forecast? {
        if (spent <= 0) return null
        val month = YearMonth.from(today)
        val elapsed = today.dayOfMonth
        val length = month.lengthOfMonth()
        val daily = spent / elapsed
        val daysLeft = length - elapsed
        val perDay = if (budgetLeft != null && daysLeft > 0) budgetLeft / daysLeft else null
        return Forecast(month, spent, daily, daily * length, daysLeft, budgetLeft, perDay)
    }
}

object GoalMath {
    /** What to put aside each month to reach [target] by [deadline]. Null when there is no deadline. */
    fun monthlyNeed(target: Double, saved: Double, deadline: LocalDate?, today: LocalDate): Double? {
        if (deadline == null) return null
        val left = target - saved
        if (left <= 0) return 0.0
        if (!deadline.isAfter(today)) return left
        val months = ceil(ChronoUnit.DAYS.between(today, deadline) / 30.4375).coerceAtLeast(1.0)
        return left / months
    }
}
