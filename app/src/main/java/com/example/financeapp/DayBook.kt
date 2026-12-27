package com.example.financeapp

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** The arithmetic behind the Today tab, its calendar and the charts. */
object DayBook {
    /** Day numbers for a Monday-first calendar, padded with nulls so every week has seven cells. */
    fun cells(month: YearMonth): List<Int?> {
        val lead = month.atDay(1).dayOfWeek.value - 1
        val filled = List<Int?>(lead) { null } + (1..month.lengthOfMonth()).map { it as Int? }
        val tail = (7 - filled.size % 7) % 7
        return filled + List<Int?>(tail) { null }
    }

    /** Round axis values from 0 up to at least [max], for example 0, 4000, 8000, 12000. */
    fun ticks(max: Double): List<Double> {
        val raw = maxOf(max, 1.0) / 3
        val base = 10.0.pow(floor(log10(raw)))
        val step = listOf(1.0, 2.0, 2.5, 4.0, 5.0, 10.0).first { it * base >= raw * 0.999 } * base
        val count = ceil(max / step - 1e-6).toInt().coerceAtLeast(1)
        return (0..count).map { it * step }
    }

    /** Which day the Today tab opens on: today, or the last day with a payment when looking at an older month. */
    fun startDay(month: YearMonth, today: LocalDate, daysWithPayments: Set<LocalDate>): LocalDate =
        if (YearMonth.from(today) == month) today
        else daysWithPayments.filter { YearMonth.from(it) == month }.maxOrNull() ?: month.atDay(1)

    /**
     * What can still be spent today when the rest of the budget is shared evenly over the days left.
     * Negative means today's share has already been passed. [budgetLeft] already excludes today's spending.
     */
    fun roomToday(budgetLeft: Double, spentToday: Double, today: LocalDate): Double {
        val daysIncludingToday = today.lengthOfMonth() - today.dayOfMonth + 1
        return (budgetLeft + spentToday) / daysIncludingToday - spentToday
    }

    /** How far through the month [today] is, from 0 to 1. */
    fun monthProgress(today: LocalDate): Float = today.dayOfMonth.toFloat() / today.lengthOfMonth()

    /** Running total at the end of each day, from the 1st up to [upTo] days. */
    fun runningTotals(month: YearMonth, upTo: Int, spent: (LocalDate) -> Double): List<Double> {
        var sum = 0.0
        return (1..upTo.coerceIn(1, month.lengthOfMonth())).map { sum += spent(month.atDay(it)); sum }
    }
}
