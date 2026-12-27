package com.example.financeapp

import java.io.InputStream
import java.util.zip.ZipInputStream

/** What a Word file holds that matters for a statement: its tables, and the lines of text outside them. */
class DocxContent(val tables: List<List<List<String>>>, val paragraphs: List<String>)

/**
 * Reads .docx files with no library: a .docx is a zip with word/document.xml inside.
 * Tables become rows of cell text, which the statement reader already understands.
 */
object DocxReader {
    private val tableRx = Regex("<w:tbl>(.*?)</w:tbl>", RegexOption.DOT_MATCHES_ALL)
    private val rowRx = Regex("<w:tr(?:\\s[^>]*)?>(.*?)</w:tr>", RegexOption.DOT_MATCHES_ALL)
    private val cellRx = Regex("<w:tc(?:\\s[^>]*)?>(.*?)</w:tc>", RegexOption.DOT_MATCHES_ALL)
    private val paraRx = Regex("<w:p(?:\\s[^>]*)?>(.*?)</w:p>", RegexOption.DOT_MATCHES_ALL)
    private val textRx = Regex("<w:t(?:\\s[^>]*)?>(.*?)</w:t>|<w:tab\\s*/>|<w:br\\s*/>", RegexOption.DOT_MATCHES_ALL)
    private val numericRx = Regex("&#(x?)([0-9a-fA-F]+);")

    fun read(input: InputStream): DocxContent {
        var xml: String? = null
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    xml = zip.readBytes().toString(Charsets.UTF_8)
                    break
                }
                entry = zip.nextEntry
            }
        }
        val doc = xml ?: throw StatementException("This does not look like a valid Word (.docx) file.")
        return parse(doc)
    }

    internal fun parse(xml: String): DocxContent {
        val tables = tableRx.findAll(xml).map { t ->
            rowRx.findAll(t.groupValues[1]).map { r ->
                cellRx.findAll(r.groupValues[1]).map { c -> cellText(c.groupValues[1]) }.toList()
            }.filter { row -> row.any { it.isNotEmpty() } }.toList()
        }.filter { it.isNotEmpty() }.toList()

        val outside = tableRx.replace(xml, " ")
        val paragraphs = paraRx.findAll(outside).map { paragraphText(it.groupValues[1]) }
            .filter { it.isNotBlank() }.toList()
        return DocxContent(tables, paragraphs)
    }

    private fun cellText(inner: String): String {
        val paras = paraRx.findAll(inner).map { paragraphText(it.groupValues[1]) }.toList()
        val text = if (paras.isEmpty()) paragraphText(inner) else paras.joinToString(" ")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    private fun paragraphText(inner: String): String =
        decode(textRx.findAll(inner).joinToString("") { it.groups[1]?.value ?: "  " })

    private fun decode(s: String): String {
        var t = numericRx.replace(s) { m ->
            val code = m.groupValues[2].toIntOrNull(if (m.groupValues[1].isEmpty()) 10 else 16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        t = t.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
        return t.replace("&amp;", "&")
    }
}
