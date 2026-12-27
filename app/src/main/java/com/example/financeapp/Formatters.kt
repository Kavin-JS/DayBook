package com.example.financeapp

import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

object Money {
    private val locale: Locale = Locale.forLanguageTag("en-IN")

    fun format(value: Double, decimals: Int = 0): String {
        val nf = NumberFormat.getCurrencyInstance(locale)
        nf.minimumFractionDigits = decimals
        nf.maximumFractionDigits = decimals
        return nf.format(value)
    }

    /** Short form for chart labels: 950, 4.2k, 1.5L (lakh), 2.0Cr (crore). */
    fun compact(value: Double): String {
        val v = kotlin.math.abs(value)
        return when {
            v >= 10_000_000 -> "₹" + String.format(Locale.ENGLISH, "%.1f", value / 10_000_000).removeSuffix(".0") + "Cr"
            v >= 100_000 -> "₹" + String.format(Locale.ENGLISH, "%.1f", value / 100_000).removeSuffix(".0") + "L"
            v >= 1_000 -> "₹" + String.format(Locale.ENGLISH, "%.1f", value / 1_000).removeSuffix(".0") + "K"
            else -> String.format(Locale.ENGLISH, "₹%.0f", value)
        }
    }
}

object Labels {
    private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
    private val monthFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)

    private val shortMonthFmt = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

    fun month(m: YearMonth): String = m.format(monthFmt)

    fun monthName(m: YearMonth): String = m.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH))

    fun weekday(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH))

    fun weekdayShort(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH))

    fun dayMonth(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH))

    fun monthLong(m: YearMonth): String = m.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))

    fun monthShort(m: YearMonth): String = m.format(shortMonthFmt)

    fun timeShort(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH))

    fun dayShort(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault())
            .toLocalDate().format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))

    fun day(d: LocalDate): String {
        val today = LocalDate.now()
        return when (d) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> d.format(dayFmt)
        }
    }
}
