package com.example.financeapp

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Minimal .xlsx reader (zip + XML). Avoids Apache POI, which is huge and does not run reliably on Android.
 * Dates come back as Excel serial numbers; [StatementParsing.parseDate] understands those.
 */
object XlsxReader {
    fun readSheets(input: InputStream): List<List<List<String>>> {
        var shared: List<String> = emptyList()
        val sheets = LinkedHashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                when {
                    name == "xl/sharedStrings.xml" -> shared = parseSharedStrings(zip.readBytes())
                    name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml") -> sheets[name] = zip.readBytes()
                }
                entry = zip.nextEntry
            }
        }
        if (sheets.isEmpty()) throw StatementException("This doesn't look like a valid .xlsx file.")
        return sheets.entries
            .sortedBy { it.key.removePrefix("xl/worksheets/sheet").removeSuffix(".xml").toIntOrNull() ?: Int.MAX_VALUE }
            .map { parseSheet(it.value, shared) }
    }

    private fun parser(bytes: ByteArray): XmlPullParser =
        Xml.newPullParser().also { it.setInput(ByteArrayInputStream(bytes), null) }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val p = parser(bytes)
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var inSi = false
        var inT = false
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (p.name.substringAfter(':')) {
                    "si" -> { inSi = true; sb.setLength(0) }
                    "t" -> inT = inSi
                }
                XmlPullParser.TEXT -> if (inT) sb.append(p.text)
                XmlPullParser.END_TAG -> when (p.name.substringAfter(':')) {
                    "t" -> inT = false
                    "si" -> { out.add(sb.toString()); inSi = false }
                }
            }
            ev = p.next()
        }
        return out
    }

    private fun colIndex(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else break
        }
        return n - 1
    }

    private fun parseSheet(bytes: ByteArray, shared: List<String>): List<List<String>> {
        val p = parser(bytes)
        val rows = ArrayList<List<String>>()
        var row: MutableList<String>? = null
        val text = StringBuilder()
        var type = ""
        var col = 0
        var inCell = false
        var collecting = false
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (p.name.substringAfter(':')) {
                    "row" -> row = ArrayList()
                    "c" -> {
                        inCell = true
                        text.setLength(0)
                        type = p.getAttributeValue(null, "t") ?: ""
                        val ref = p.getAttributeValue(null, "r")
                        col = if (ref != null) colIndex(ref) else (row?.size ?: 0)
                    }
                    "v", "t" -> collecting = inCell
                }
                XmlPullParser.TEXT -> if (collecting) text.append(p.text)
                XmlPullParser.END_TAG -> when (p.name.substringAfter(':')) {
                    "v", "t" -> collecting = false
                    "c" -> {
                        val value = if (type == "s") {
                            shared.getOrNull(text.toString().trim().toIntOrNull() ?: -1).orEmpty()
                        } else text.toString()
                        val r = row
                        if (r != null && col >= 0) {
                            while (r.size <= col) r.add("")
                            r[col] = value.trim()
                        }
                        inCell = false
                    }
                    "row" -> { row?.let { rows.add(it) }; row = null }
                }
            }
            ev = p.next()
        }
        return rows
    }
}
