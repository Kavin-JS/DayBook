package com.example.financeapp

import java.time.LocalDate
import java.util.Locale

data class ExportRow(
    val date: LocalDate,
    val description: String,
    val amount: Double,
    val type: TransactionType,
    val category: String,
    val note: String = ""
)

/** Categorised transactions as CSV for a spreadsheet. */
object CsvExport {
    private fun cell(value: String): String {
        // A leading = + - @ can be run as a formula by spreadsheet apps, so it is defused with a quote.
        val safe = if (value.isNotEmpty() && value[0] in "=+-@") "'$value" else value
        val needsQuotes = safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun build(rows: List<ExportRow>): String {
        val sb = StringBuilder("Date,Description,Debit,Credit,Category,Note\n")
        for (r in rows) {
            val amount = String.format(Locale.ENGLISH, "%.2f", r.amount)
            val debit = if (r.type == TransactionType.DEBIT) amount else ""
            val credit = if (r.type == TransactionType.CREDIT) amount else ""
            sb.append(r.date).append(',')
                .append(cell(r.description)).append(',')
                .append(debit).append(',')
                .append(credit).append(',')
                .append(cell(r.category)).append(',')
                .append(cell(r.note)).append('\n')
        }
        return sb.toString()
    }
}
