package com.example.financeapp

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

data class TxnLite(val date: Long, val description: String, val amount: Double, val category: String)

data class RecurringPayment(
    val key: String,
    val label: String,
    val category: String,
    val every: String,
    val typicalAmount: Double,
    val monthlyAmount: Double,
    val lastDate: Long,
    val count: Int
)

/** Finds payees you pay on a regular schedule (subscriptions, bills, a weekly mess fee). */
object Recurring {
    private const val DAY = 86_400_000.0

    private fun median(values: List<Double>): Double {
        val s = values.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2
    }

    fun detect(expenses: List<TxnLite>): List<RecurringPayment> {
        val out = ArrayList<RecurringPayment>()
        val groups = expenses.groupBy { Categorizer.merchantKey(it.description) }
        for ((key, list) in groups) {
            if (key.isEmpty() || list.size < 3) continue
            val sorted = list.sortedBy { it.date }
            val days = sorted.map { (it.date / DAY).roundToLong() }.distinct()
            if (days.size < 3) continue
            val gaps = days.zipWithNext { a, b -> (b - a).toInt() }
            val med = median(gaps.map { it.toDouble() })

            // the amount has to be roughly steady, otherwise it is just a place you often pay
            val amounts = sorted.map { it.amount }
            val medAmt = median(amounts)
            val steady = amounts.count { abs(it - medAmt) <= medAmt * 0.15 }
            if (steady < ceil(amounts.size * 0.7)) continue

            fun share(range: IntRange) = gaps.count { it in range }.toDouble() / gaps.size
            val (every, perMonth) = when {
                med in 26.0..35.0 && share(24..38) >= 0.7 -> "Monthly" to 1.0
                med in 13.0..16.0 && share(12..17) >= 0.7 && days.size >= 4 -> "Every 2 weeks" to 26.0 / 12
                med in 6.0..8.0 && share(5..9) >= 0.7 && days.size >= 4 -> "Weekly" to 52.0 / 12
                med in 85.0..95.0 && share(80..100) >= 0.7 -> "Quarterly" to 1.0 / 3
                else -> continue
            }

            val label = sorted.groupingBy { it.description }.eachCount().maxByOrNull { it.value }!!.key
            val category = sorted.groupingBy { it.category }.eachCount().maxByOrNull { it.value }!!.key
            out.add(
                RecurringPayment(
                    key = key, label = label, category = category, every = every,
                    typicalAmount = medAmt, monthlyAmount = medAmt * perMonth,
                    lastDate = sorted.last().date, count = sorted.size
                )
            )
        }
        return out.sortedByDescending { it.monthlyAmount }
    }
}
