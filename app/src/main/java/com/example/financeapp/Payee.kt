package com.example.financeapp

/** Finds who was paid inside a bank's narration. For showing only: the stored text is never changed. */
object Payee {
    private val narration = Regex("(?i)\\b(UPI|IMPS|NEFT|RTGS)")
    private val codes = setOf("UPI", "IMPS", "NEFT", "RTGS", "DR", "CR", "P2A", "P2M", "P2P", "MB", "INB", "TO", "FROM", "BY", "TRANSFER", "PAYMENT", "PAY")

    fun name(description: String): String {
        if (!narration.containsMatchIn(description)) return description
        val separator = if (description.count { it == '/' } >= 2) '/' else '-'
        val found = description.split(separator).map { it.trim() }.firstOrNull { part ->
            part.count { it.isLetter() } >= 2 && part.none { it.isDigit() || it == '@' || it == ':' } && part.uppercase() !in codes
        } ?: return description
        if (found.any { it.isLowerCase() }) return found
        return found.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }
}
