package com.example.financeapp

import kotlin.math.abs
import kotlin.math.max

enum class SourceKind { PAYMENT_APP, MESSAGES }

/** One notification, reduced to the parts the reader needs. Nothing here is stored. */
data class RawMessage(
    val sourceId: String,
    val sourceKind: SourceKind,
    val sender: String,
    val body: String,
    val timeMillis: Long
)

data class ParsedMessage(
    val amount: Double,
    val type: TransactionType,
    val description: String,
    val counterparty: String?,
    val account: String?,
    val reference: String,
    val confidence: Int
)

/** [parsed] is null when the message is not a payment; [reason] says why, in plain words. */
data class ParseResult(val parsed: ParsedMessage?, val reason: String)

/** The apps whose notifications can be read. Bank SMS arrive through the messages app. */
object CaptureSources {
    class Source(val id: String, val label: String, val kind: SourceKind, val packages: List<String>)

    val all: List<Source> = listOf(
        Source("gpay", "Google Pay", SourceKind.PAYMENT_APP, listOf("com.google.android.apps.nbu.paisa.user")),
        Source("phonepe", "PhonePe", SourceKind.PAYMENT_APP, listOf("com.phonepe.app")),
        Source("paytm", "Paytm", SourceKind.PAYMENT_APP, listOf("net.one97.paytm")),
        Source("bhim", "BHIM", SourceKind.PAYMENT_APP, listOf("in.org.npci.upiapp")),
        Source(
            "messages", "Messages app (bank SMS)", SourceKind.MESSAGES,
            listOf(
                "com.google.android.apps.messaging", "com.samsung.android.messaging",
                "com.android.mms", "com.miui.mms", "com.motorola.messaging"
            )
        )
    )

    fun forPackage(pkg: String): Source? = all.firstOrNull { pkg in it.packages }
}

/**
 * Reads payment details out of any bank or UPI message without knowing the bank.
 * Banks word these messages differently but share the same ingredients: an amount, a word like
 * debited or received, an account or UPI marker, and who the money went to or came from.
 * Everything runs on the phone.
 */
object MessageParser {

    // ---- what to ignore -----------------------------------------------------------------

    private val otpRx = Regex(
        """(?i)\b(?:otp|one[- ]time password)\b[^.]{0,40}?\b\d{4,8}\b|\b\d{4,8}\b[^.]{0,20}?\b(?:is|as)\s+(?:your\s+|the\s+)?(?:otp|one[- ]time)"""
    )
    private val failedRx = Regex(
        """(?i)\b(?:failed|unsuccessful|declined|could not be (?:processed|completed)|not (?:processed|successful)|insufficient)\b"""
    )
    private val futureRx = Regex(
        """(?i)\b(?:will be|to be|shall be)\s+(?:debited|charged|deducted)\b|\bscheduled\b|\bmandate\b|\bwill be credited\b|\binitiated\b"""
    )
    private val dueRx = Regex(
        """(?i)\bis due\b|\bdue (?:on|by|date)\b|\bdue amount\b|\bamount due\b|\btotal due\b|\bmin(?:imum)? due\b|\bbill (?:generated|is)\b|\be-?statement\b|\bstatement is\b"""
    )
    private val promoRx = Regex(
        """(?i)\boffers?\b|\bcashback (?:up ?to|of up ?to)\b|\bget (?:up ?to|flat)\b|\bwin (?:up ?to|rs)\b|\bcongratulations?\b|\bpre-?approved\b|\bapply now\b|\bearn\b"""
    )
    private val requestRx = Regex("""(?i)\brequest(?:ed|s)?\b""")
    private val strongRx = Regex("""(?i)\b(?:debited|credited|paid|received|sent|withdrawn|spent)\b""")

    // ---- what to look for ---------------------------------------------------------------

    private val amountRx = Regex("""(?i)\b(?:rs\.?|inr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")
    private val bareAmountRx = Regex(
        """(?i)\b(?:debited|credited|paid|sent|received|withdrawn|spent)\s+(?:by|with|for|of)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\b"""
    )
    private val balanceWords = listOf("bal", "avl", "avail", "limit", "outstanding", "closing", "total due", "min due")

    private val debitRx = Regex(
        """(?i)\b(?:debited|debit|spent|paid|sent|withdrawn|withdrawal|purchase[d]?|transferred|deducted|payment of|thank you for using|used for|(?:txn|transaction)\s+(?:of|for)|dr\.?)\b"""
    )
    private val creditRx = Regex("""(?i)\b(?:credited|received|deposited|refund(?:ed)?|reversed|cashback|added to|cr\.?)\b""")

    private val accountRx = Regex(
        """(?i)\b(?:a/?c|acct|account|card)(?:\s*no\.?|\s*number)?\s*(?:ending(?:\s*with)?|\*+|x+)?\s*([0-9]{3,4})\b"""
    )
    private val refRx = Regex(
        """(?i)(?:ref(?:erence)?(?:\s*(?:no|number|id))?|utr|rrn|txn\s*id)\.?\s*[:\-]?\s*([0-9]{8,16})|\bupi[:\s/]+([0-9]{9,14})"""
    )
    private val upiRx = Regex("""(?i)\bupi\b|\bvpa\b|@[a-z]{2,}""")
    private val modeRx = Regex("""(?i)\b(imps|neft|rtgs)\b""")
    private val atmRx = Regex("""(?i)\batm\b""")

    // payee patterns, tried in order
    private val vpaNameRx = Regex("""(?i)\bvpa\s+[\w.\-]+@\w+\s*\(([^)]{2,40})\)""")
    private val upiSlashRx = Regex("""(?i)upi/(?:p2m|p2a|p2p|cr|dr)?/?\d{6,}/([A-Za-z0-9 .&'\-]{2,40})""")
    private val stop = """(?:\s+(?:on|via|using|from|to|ref|upi|vpa|a/c|acct|account|at|with|dated|for|bank|imps|neft|rtgs|credited|debited|not|if|call)\b|[.,;(]|\s*$)"""
    private val toRx = Regex("""(?i)\b(?:paid to|sent to|transferred to|trf to|transfer to|to)\s+(?!a/c\b|account\b|your\b|you\b|beneficiary\b|vpa\s)([A-Za-z0-9@][A-Za-z0-9 .&'@_\-]{1,40}?)$stop""")
    private val toVpaRx = Regex("""(?i)\bto\s+vpa\s+([\w.\-]+)@\w+""")
    private val fromRx = Regex("""(?i)\b(?:received from|from)\s+(?!a/c\b|account\b|your\b|you\b)([A-Za-z0-9@][A-Za-z0-9 .&'@_\-]{1,40}?)$stop""")
    private val byRx = Regex("""(?i)\bby\s+(?!a/c\b|account\b|your\b|you\b|neft\b|imps\b|rtgs\b|upi\b|transfer\b)([A-Za-z0-9@][A-Za-z0-9 .&'@_\-]{1,40}?)$stop""")
    private val atRx = Regex("""(?i)\bat\s+(?!atm\b)([A-Za-z0-9][A-Za-z0-9 .&'_\-]{1,40}?)$stop""")
    private val subjectCreditedRx = Regex("""(?i)[;,]\s*([A-Za-z0-9][A-Za-z0-9 .&'\-]{1,40}?)\s+credited\b""")
    private val infoRx = Regex("""(?i)\binfo[:\-]\s*([A-Za-z0-9\-/ ]{3,40})""")

    private val genericNames = setOf("bank", "ac", "account", "you", "your", "upi", "customer", "user", "wallet")

    fun parse(raw: RawMessage): ParsedMessage? = analyze(raw).parsed

    fun analyze(raw: RawMessage): ParseResult {
        val s = normalize(raw.sender + ". " + raw.body)
        if (s.length < 12) return ParseResult(null, "Too short to be a payment message")

        if (otpRx.containsMatchIn(s)) return ParseResult(null, "Looks like a one time password")
        if (failedRx.containsMatchIn(s)) return ParseResult(null, "The payment did not go through")
        if (futureRx.containsMatchIn(s)) return ParseResult(null, "A scheduled payment, not one that happened")
        if (dueRx.containsMatchIn(s)) return ParseResult(null, "A bill or statement reminder")
        if (promoRx.containsMatchIn(s)) return ParseResult(null, "Looks like an offer")
        if (requestRx.containsMatchIn(s) && !strongRx.containsMatchIn(s)) {
            return ParseResult(null, "A money request, not a payment")
        }

        val amount = findAmount(s) ?: return ParseResult(null, "No payment amount found")

        val d = debitRx.find(s)?.range?.first
        val c = creditRx.find(s)?.range?.first
        val type = when {
            d == null && c == null -> return ParseResult(null, "Could not tell if money went out or came in")
            d != null && c == null -> TransactionType.DEBIT
            d == null -> TransactionType.CREDIT
            d <= c!! -> TransactionType.DEBIT
            else -> TransactionType.CREDIT
        }

        val account = accountRx.find(s)?.groupValues?.get(1)
        val refMatch = refRx.find(s)
        val reference = refMatch?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }.orEmpty()
        val isUpi = upiRx.containsMatchIn(s)
        val mode = modeRx.find(s)?.value?.uppercase()
        val isAtm = atmRx.containsMatchIn(s) && type == TransactionType.DEBIT

        val name = counterparty(s, type)
        val description = when {
            isAtm -> "ATM WITHDRAWAL"
            name != null && isUpi -> "UPI-$name"
            name != null && mode != null -> "$mode-$name"
            name != null -> name
            mode != null -> "$mode TRANSFER"
            type == TransactionType.DEBIT -> if (isUpi) "UPI PAYMENT" else "CARD OR BANK PAYMENT"
            else -> if (isUpi) "UPI RECEIPT" else "BANK CREDIT"
        }

        val hasMarker = account != null || reference.isNotEmpty() || isUpi || mode != null || isAtm
        if (raw.sourceKind == SourceKind.MESSAGES && !hasMarker) {
            return ParseResult(null, "Looks like a personal message, not a bank alert")
        }
        var confidence = 30 + 25 // amount and direction
        if (hasMarker) confidence += 20
        if (name != null || isAtm) confidence += 15
        if (raw.sourceKind == SourceKind.PAYMENT_APP) confidence += 10
        confidence = confidence.coerceIn(0, 100)

        return ParseResult(
            ParsedMessage(amount, type, description, name, account, reference, confidence),
            "Read as a payment"
        )
    }

    private fun normalize(text: String): String =
        text.replace("\u20B9", " Rs ").replace(Regex("""\s+"""), " ").trim()

    private fun number(token: String): Double? =
        token.replace(",", "").toDoubleOrNull()?.takeIf { it > 0 }?.let { Math.round(it * 100) / 100.0 }

    private fun findAmount(s: String): Double? {
        for (m in amountRx.findAll(s)) {
            val before = s.substring(max(0, m.range.first - 28), m.range.first).lowercase()
            if (balanceWords.any { it in before }) continue
            number(m.groupValues[1])?.let { return it }
        }
        return bareAmountRx.find(s)?.let { number(it.groupValues[1]) }
    }

    private fun counterparty(s: String, type: TransactionType): String? {
        val candidates = ArrayList<String?>()
        candidates.add(vpaNameRx.find(s)?.groupValues?.get(1))
        candidates.add(upiSlashRx.find(s)?.groupValues?.get(1))
        if (type == TransactionType.DEBIT) {
            candidates.add(toRx.find(s)?.groupValues?.get(1))
            candidates.add(toVpaRx.find(s)?.groupValues?.get(1))
            candidates.add(atRx.find(s)?.groupValues?.get(1))
            candidates.add(subjectCreditedRx.find(s)?.groupValues?.get(1))
        } else {
            candidates.add(fromRx.find(s)?.groupValues?.get(1))
            candidates.add(byRx.find(s)?.groupValues?.get(1))
        }
        candidates.add(infoRx.find(s)?.groupValues?.get(1)?.let { infoName(it) })
        for (c in candidates) {
            val cleaned = clean(c)
            if (cleaned != null) return cleaned
        }
        return null
    }

    /** "UPI-RAJAN-rajan@oksbi-4123" carries the name in the second part. */
    private fun infoName(info: String): String {
        val m = Regex("""(?i)^(?:upi|neft|imps|rtgs)-([^-]+)""").find(info.trim())
        return m?.groupValues?.get(1) ?: info
    }

    private fun clean(raw: String?): String? {
        if (raw == null) return null
        var t = raw.trim()
        t = t.removePrefix("VPA ").removePrefix("vpa ")
        if ('@' in t) t = t.substringBefore('@')
        // UPI-style info strings such as UPI-NAME-1234@bank-REF: keep the name part
        t = t.replace(Regex("""(?i)^(?:upi|neft|imps|rtgs)[-/ ]"""), "")
        t = t.substringBefore('/').replace(Regex("""\s+"""), " ").trim(' ', '-', '.', ',')
        t = t.replace(Regex("""(?i)\s+(?:upi|ref|refno|utr)\b.*$"""), "").trim()
        if (t.length < 2 || t.all { it.isDigit() || it == ' ' }) return null
        if (t.lowercase() in genericNames) return null
        return t.take(40).uppercase()
    }
}

/** Decides whether a new capture is the same payment as one already seen, for example a GPay alert and the bank SMS. */
object CaptureDedupe {
    class Seen(
        val timeMillis: Long,
        val amount: Double,
        val type: TransactionType,
        val reference: String,
        val sourceId: String
    )

    private const val CROSS_SOURCE_WINDOW = 5 * 60_000L
    private const val SAME_SOURCE_WINDOW = 90_000L

    fun isDuplicate(
        seen: List<Seen>,
        amount: Double,
        type: TransactionType,
        reference: String,
        sourceId: String,
        timeMillis: Long
    ): Boolean = seen.any { s ->
        if (s.type != type || abs(s.amount - amount) > 0.005) return@any false
        when {
            reference.isNotEmpty() && s.reference == reference -> true
            s.sourceId != sourceId -> abs(s.timeMillis - timeMillis) <= CROSS_SOURCE_WINDOW
            else -> abs(s.timeMillis - timeMillis) <= SAME_SOURCE_WINDOW
        }
    }
}

/** Stops a statement import from adding a payment that auto-capture already recorded. */
object StatementMatch {
    class AutoRow(val id: Long, val date: Long, val type: TransactionType, val amount: Double, val key: String)

    /**
     * The id of the live-captured payment that a statement row describes, or null.
     * Each live payment matches at most one row, so two genuine identical payments are both kept.
     */
    fun find(
        auto: List<AutoRow>,
        used: Set<Long>,
        date: Long,
        type: TransactionType,
        amount: Double,
        key: String
    ): Long? = auto.firstOrNull { a ->
        a.id !in used && a.date == date && a.type == type && abs(a.amount - amount) < 0.01 &&
            (a.key.isEmpty() || key.isEmpty() || a.key == key)
    }?.id
}
