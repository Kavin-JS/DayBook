package com.example.financeapp

import android.content.Context
import java.time.Instant
import java.time.ZoneId

/** Turns a read notification into a captured payment, and a captured payment into a transaction. */
object CaptureProcessor {
    /** Confidence needed to add a payment without asking. Below this it waits in Review. */
    const val AUTO_ADD_MIN = 75

    private const val DAY = 24 * 60 * 60 * 1000L

    /** @return true when a new payment was recorded, false when the message was ignored or a duplicate. */
    suspend fun handle(context: Context, raw: RawMessage, sourceLabel: String): Boolean {
        val parsed = MessageParser.parse(raw) ?: return false
        val dao = AppDatabase.get(context).transactionDao()

        val seen = dao.capturedSince(raw.timeMillis - DAY)
            .filter { it.status != CaptureStatus.DISMISSED }
            .map { CaptureDedupe.Seen(it.timeMillis, it.amount, it.type, it.reference, it.sourceId) }
        if (CaptureDedupe.isDuplicate(seen, parsed.amount, parsed.type, parsed.reference, raw.sourceId, raw.timeMillis)) {
            return false
        }

        val label = if (raw.sourceKind == SourceKind.MESSAGES) senderLabel(raw.sender, sourceLabel) else sourceLabel
        val captured = Captured(
            timeMillis = raw.timeMillis,
            amount = parsed.amount,
            type = parsed.type,
            description = parsed.description,
            source = label,
            sourceId = raw.sourceId,
            reference = parsed.reference,
            confidence = parsed.confidence,
            status = CaptureStatus.PENDING,
            transactionId = null
        )
        val id = dao.insertCaptured(captured)
        if (Prefs.autoAdd(context) && parsed.confidence >= AUTO_ADD_MIN) {
            val txId = addTransaction(dao, captured.copy(id = id))
            dao.updateCaptured(id, CaptureStatus.ADDED, txId)
        }
        return true
    }

    /** "VM-HDFCBK" becomes "HDFCBK". */
    private fun senderLabel(sender: String, fallback: String): String {
        val s = sender.trim().replace(Regex("^[A-Za-z]{2}-"), "").replace(Regex("-[A-Za-z]$"), "")
        return s.ifBlank { fallback }.take(24)
    }

    /** Adds the captured payment to the transactions, sorted by the same rules as imported ones. */
    suspend fun addTransaction(dao: TransactionDao, c: Captured): Long {
        val rules = dao.getRules().associate { it.key to it.category }
        val config = CategoryConfig(
            dao.getCustomOnce().map { it.name to it.keywords },
            dao.getHiddenOnce().map { it.name }.toSet()
        )
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(c.timeMillis).atZone(zone).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()
        val (category, investment) = Categorizer.classify(c.description, c.type, rules, config)
        val seq = dao.nextSeq(date, c.description, c.amount)
        return dao.insertOne(
            Transaction(
                date = date, description = c.description, amount = c.amount, type = c.type,
                category = category, isInvestment = investment, seq = seq
            )
        )
    }
}
