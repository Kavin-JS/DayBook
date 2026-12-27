package com.example.financeapp

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale
import kotlin.math.abs

/**
 * Pure (Android free) parsing helpers: dates, amounts, CSV, tables and PDF text.
 * Kept separate from I/O so it can be unit tested on the JVM.
 */
object StatementParsing {

    // ---------------------------------------------------------------- dates

    private val datePatterns = listOf(
        "d/M/yyyy", "d-M-yyyy", "d.M.yyyy", "yyyy-M-d", "yyyy/M/d",
        "d/M/yy", "d-M-yy", "d.M.yy",
        "d MMM yyyy", "d-MMM-yyyy", "d/MMM/yyyy", "d MMM yy", "d-MMM-yy",
        "d MMMM yyyy", "MMM d, yyyy", "MMMM d, yyyy"
    )

    private val dateFormatters: List<DateTimeFormatter> = datePatterns.map {
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH)
    }

    private val trailingTime = Regex(
        "[T\\s]+\\d{1,2}:\\d{2}(:\\d{2})?(\\.\\d+)?\\s*([AaPp][Mm])?\\s*(Z|[+-]\\d{2}:?\\d{2})?$"
    )
    private val excelSerial = Regex("^\\d{5}(\\.\\d+)?$")

    fun parseLocalDate(raw: String): LocalDate? {
        var s = raw.trim().trim('"')
        if (s.isEmpty()) return null
        if (excelSerial.matches(s)) {
            val serial = s.toDouble()
            if (serial in 20000.0..80000.0) return LocalDate.of(1899, 12, 30).plusDays(serial.toLong())
        }
        s = s.replace(trailingTime, "").trim().trimEnd('.', ',')
        s = s.replace(Regex("\\s+"), " ")
        for (f in dateFormatters) {
            try {
                val d = LocalDate.parse(s, f)
                if (d.year in 1990..2100) return d
            } catch (_: Exception) {
                // try next format
            }
        }
        return null
    }

    fun parseDate(raw: String): Long? =
        parseLocalDate(raw)?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()

    // -------------------------------------------------------------- amounts

    data class Amount(val value: Double, val explicitType: TransactionType?)

    private val numberRegex = Regex("\\d[\\d,]*(?:\\.\\d+)?")
    private val drSuffix = Regex("(?i)\\bdr\\.?\\s*$|\\d\\s*dr\\.?\\s*$")
    private val crSuffix = Regex("(?i)\\bcr\\.?\\s*$|\\d\\s*cr\\.?\\s*$")

    fun parseNumber(token: String): Double? =
        token.replace(",", "").toDoubleOrNull()?.let { Math.round(it * 100) / 100.0 }

    /** Parses "1,234.50", "₹ 1,234.50", "(500)", "-500", "500 Dr", "500CR". Value is always >= 0. */
    fun parseAmount(raw: String): Amount? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        val m = numberRegex.find(s) ?: return null
        val v = parseNumber(m.value) ?: return null
        var type: TransactionType? = when {
            drSuffix.containsMatchIn(s) -> TransactionType.DEBIT
            crSuffix.containsMatchIn(s) -> TransactionType.CREDIT
            else -> null
        }
        val negative = s.startsWith("-") || s.endsWith("-") || (s.startsWith("(") && s.endsWith(")"))
        if (type == null && negative) type = TransactionType.DEBIT
        return Amount(v, type)
    }

    // ------------------------------------------------------------------ CSV

    fun parseCsv(input: String): List<List<String>> {
        val text = input.removePrefix("\uFEFF")
        val delimiter = detectDelimiter(text)
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        fun endCell() { row.add(cell.toString().trim()); cell.setLength(0) }
        fun endRow() {
            endCell()
            if (row.any { it.isNotEmpty() }) rows.add(row)
            row = ArrayList()
        }
        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes -> when {
                    c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { cell.append('"'); i++ }
                    c == '"' -> inQuotes = false
                    else -> cell.append(c)
                }
                c == '"' -> inQuotes = true
                c == delimiter -> endCell()
                c == '\n' -> endRow()
                c == '\r' -> { /* ignore, \n ends the row */ }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    private fun detectDelimiter(text: String): Char {
        val sample = text.lineSequence().filter { it.isNotBlank() }.take(8).toList()
        val candidates = listOf(',', ';', '\t', '|')
        return candidates.maxByOrNull { d -> sample.sumOf { line -> line.count { it == d } } }
            ?.takeIf { d -> sample.any { line -> line.contains(d) } } ?: ','
    }

    // --------------------------------------------------------------- tables

    private fun norm(s: String) =
        s.lowercase().replace(Regex("[^a-z0-9/ ]"), " ").replace(Regex("\\s+"), " ").trim()

    private val debitWords = Regex("\\b(dr|debit|debited|withdrawal|withdrawals|withdrawn|paid)\\b")
    private val creditWords = Regex("\\b(cr|credit|credited|deposit|deposits|received)\\b")

    /** Turns a grid of cells (CSV / XLSX) into transactions. Returns empty if no header row is recognised. */
    fun parseTable(rows: List<List<String>>): List<ParsedRow> {
        val headerIdx = rows.indices.take(60).firstOrNull { i ->
            val cells = rows[i].map(::norm)
            cells.any { it.contains("date") } && cells.any {
                it.contains("debit") || it.contains("withdraw") || it.contains("credit") ||
                    it.contains("deposit") || it.contains("amount")
            }
        } ?: return emptyList()

        val cells = rows[headerIdx].map(::norm)
        val dateCol = cells.indexOfFirst { it.contains("date") && !it.contains("value") }
            .takeIf { it >= 0 } ?: cells.indexOfFirst { it.contains("date") }
        val descCol = listOf("narration", "description", "particular", "details", "remark")
            .map { key -> cells.indexOfFirst { it.contains(key) && !it.contains("date") && !it.contains("amount") } }
            .firstOrNull { it >= 0 }
            ?: cells.indices.firstOrNull { i ->
                i != dateCol && !cells[i].contains("date") && !cells[i].contains("amount") &&
                    !cells[i].contains("balance") && !cells[i].contains("debit") && !cells[i].contains("credit")
            } ?: -1
        val debitCol = cells.indexOfFirst {
            ((it.contains("debit") || it.contains("withdraw")) && !it.contains("balance") &&
                !it.contains("credit") && !it.contains("/")) || it == "dr"
        }
        val creditCol = cells.indexOfFirst {
            ((it.contains("credit") || it.contains("deposit")) && !it.contains("balance") &&
                !it.contains("debit") && !it.contains("/")) || it == "cr"
        }
        val amountCol = cells.indexOfFirst { it.contains("amount") && !it.contains("balance") }
        val typeCol = cells.indexOfFirst {
            it == "dr/cr" || it == "cr/dr" || it == "type" || it.contains("transaction type") ||
                it.contains("dr cr") || it == "debit/credit" || it == "credit/debit"
        }
        if (debitCol < 0 && creditCol < 0 && amountCol < 0) return emptyList()

        val out = ArrayList<ParsedRow>()
        for (r in rows.drop(headerIdx + 1)) {
            fun cell(i: Int) = if (i >= 0) r.getOrNull(i).orEmpty().trim() else ""
            val date = parseDate(cell(dateCol)) ?: continue

            val amount: Double
            val type: TransactionType
            if (debitCol >= 0 || creditCol >= 0) {
                val d = parseAmount(cell(debitCol))?.value ?: 0.0
                val c = parseAmount(cell(creditCol))?.value ?: 0.0
                when {
                    d > 0 && c == 0.0 -> { amount = d; type = TransactionType.DEBIT }
                    c > 0 && d == 0.0 -> { amount = c; type = TransactionType.CREDIT }
                    else -> continue
                }
            } else {
                val a = parseAmount(cell(amountCol)) ?: continue
                if (a.value == 0.0) continue
                val t = norm(cell(typeCol))
                type = a.explicitType ?: when {
                    typeCol >= 0 && debitWords.containsMatchIn(t) -> TransactionType.DEBIT
                    typeCol >= 0 && creditWords.containsMatchIn(t) -> TransactionType.CREDIT
                    else -> TransactionType.CREDIT
                }
                amount = a.value
            }

            var desc = cell(descCol)
            if (desc.isEmpty()) desc = r.filterIndexed { i, s -> i != dateCol && s.isNotBlank() && parseAmount(s) == null }.joinToString(" ")
            out.add(ParsedRow(date, cleanDescription(desc), amount, type))
        }
        return out
    }

    fun cleanDescription(s: String): String {
        val t = s.replace(Regex("\\s+"), " ").trim().trim('-', '/', '.', ' ')
        return (if (t.isEmpty()) "Transaction" else t).take(120)
    }

    // ------------------------------------------------------------ PDF text

    private val lineDate = Regex(
        "^\\s*(\\d{1,2}[/\\-.]\\d{1,2}[/\\-.]\\d{2,4}|\\d{4}-\\d{2}-\\d{2}|\\d{1,2}[ \\-][A-Za-z]{3,9}[ \\-,]+\\d{2,4})"
    )
    private val decimalAmount = Regex("(?<![\\d.,])\\d[\\d,]*\\.\\d{2}(?!\\d)")
    private val balanceRow = Regex("(?i)opening balance|brought forward|b/f\\b|balance b/?f")
    private val skipLine = Regex(
        "(?i)page \\d|statement|generated|closing balance|total|registered office|customer care|ifsc|branch|toll free|www\\.|\\bcarried forward\\b"
    )
    private val inlineDate = Regex("(?<![\\d/.-])\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}(?![\\d/.-])")
    private val crDrToken = Regex("(?i)\\b(cr|dr)\\b\\.?")
    private val creditHint = Regex("(?i)\\b(cr|credit|credited|deposit|salary|refund|interest|received|reversal|cashback)\\b")

    private class Record(val date: Long, val lines: MutableList<String>)

    fun parsePdfText(text: String): List<ParsedRow> {
        // 1. group physical lines into records that start with a date
        val records = ArrayList<Record>()
        var current: Record? = null
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val m = lineDate.find(line)
            val date = m?.let { parseDate(it.groupValues[1]) }
            if (date != null) {
                current = Record(date, mutableListOf(line))
                records.add(current)
            } else if (current != null && current.lines.size < 4 && !skipLine.containsMatchIn(line)) {
                current.lines.add(line)
            }
        }

        // 2. turn each record into a transaction
        val out = ArrayList<ParsedRow>()
        var prevBalance: Double? = null
        for (rec in records) {
            val first = rec.lines[0]
            val joined = rec.lines.joinToString(" ")
            if (balanceRow.containsMatchIn(joined)) {
                decimalAmount.findAll(joined).lastOrNull()?.let { prevBalance = parseNumber(it.value) }
                continue
            }
            val source = if (decimalAmount.containsMatchIn(first)) first else joined
            val values = decimalAmount.findAll(source).mapNotNull { parseNumber(it.value) }.toList()
            if (values.isEmpty()) continue

            val amount: Double
            val balance: Double?
            if (values.size >= 2) { amount = values[values.size - 2]; balance = values.last() }
            else { amount = values[0]; balance = null }
            if (amount == 0.0) continue

            val pb = prevBalance
            val byBalance: TransactionType? = if (balance != null && pb != null) {
                val diff = balance - pb
                when {
                    abs(diff - amount) < 0.011 -> TransactionType.CREDIT
                    abs(diff + amount) < 0.011 -> TransactionType.DEBIT
                    else -> null
                }
            } else null
            val type = byBalance
                ?: if (creditHint.containsMatchIn(joined)) TransactionType.CREDIT else TransactionType.DEBIT
            if (balance != null) prevBalance = balance

            // description = first line minus dates & amounts, plus continuation lines
            var rest = first.substring(lineDate.find(first)!!.range.last + 1).trimStart()
            lineDate.find(rest)?.let { vm -> if (parseDate(vm.groupValues[1]) != null) rest = rest.substring(vm.range.last + 1) }
            val parts = ArrayList<String>()
            parts.add(rest)
            parts.addAll(rec.lines.drop(1))
            val desc = parts.joinToString(" ")
                .replace(decimalAmount, " ")
                .replace(inlineDate, " ")
                .replace(crDrToken, " ")
            out.add(ParsedRow(rec.date, cleanDescription(desc), amount, type))
        }
        return out
    }
}
