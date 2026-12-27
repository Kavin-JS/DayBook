package com.example.financeapp

import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a real Excel file (.xlsx) with no library: a zip of small XML parts.
 * Sheet 1 lists every payment, sheet 2 totals spending by category.
 * Text is stored as plain strings, so nothing a bank wrote can run as a formula.
 */
object XlsxWriter {
    private const val NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private val EPOCH = LocalDate.of(1899, 12, 30)

    private const val STYLE_NORMAL = 0
    private const val STYLE_HEADER = 1
    private const val STYLE_DATE = 2
    private const val STYLE_AMOUNT = 3

    fun build(rows: List<ExportRow>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            put(zip, "[Content_Types].xml", CONTENT_TYPES)
            put(zip, "_rels/.rels", ROOT_RELS)
            put(zip, "xl/workbook.xml", WORKBOOK)
            put(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS)
            put(zip, "xl/styles.xml", STYLES)
            put(zip, "xl/worksheets/sheet1.xml", paymentsSheet(rows))
            put(zip, "xl/worksheets/sheet2.xml", categorySheet(rows))
        }
        return out.toByteArray()
    }

    private fun put(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    // ---- sheets -------------------------------------------------------------------------

    private fun paymentsSheet(rows: List<ExportRow>): String {
        val sb = StringBuilder()
        sb.append(sheetStart(listOf(14, 44, 14, 14, 24, 32)))
        sb.append(row(1, text("A1", "Date", STYLE_HEADER), text("B1", "Description", STYLE_HEADER),
            text("C1", "Debit", STYLE_HEADER), text("D1", "Credit", STYLE_HEADER),
            text("E1", "Category", STYLE_HEADER), text("F1", "Note", STYLE_HEADER)))
        rows.forEachIndexed { i, r ->
            val n = i + 2
            val cells = ArrayList<String>()
            cells.add(number("A$n", ChronoUnit.DAYS.between(EPOCH, r.date).toDouble(), STYLE_DATE, plain = true))
            cells.add(text("B$n", r.description))
            if (r.type == TransactionType.DEBIT) cells.add(number("C$n", r.amount, STYLE_AMOUNT))
            if (r.type == TransactionType.CREDIT) cells.add(number("D$n", r.amount, STYLE_AMOUNT))
            cells.add(text("E$n", r.category))
            if (r.note.isNotEmpty()) cells.add(text("F$n", r.note))
            sb.append(row(n, *cells.toTypedArray()))
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun categorySheet(rows: List<ExportRow>): String {
        val spending = rows.filter { it.type == TransactionType.DEBIT && it.category != Categorizer.INVESTMENT }
        val totals = spending.groupBy { it.category }
            .map { (c, list) -> Triple(c, list.size, list.sumOf { it.amount }) }
            .sortedByDescending { it.third }

        val sb = StringBuilder()
        sb.append(sheetStart(listOf(28, 12, 16)))
        sb.append(row(1, text("A1", "Category", STYLE_HEADER), text("B1", "Payments", STYLE_HEADER),
            text("C1", "Total spent", STYLE_HEADER)))
        totals.forEachIndexed { i, (category, count, total) ->
            val n = i + 2
            sb.append(row(n, text("A$n", category), number("B$n", count.toDouble(), STYLE_NORMAL),
                number("C$n", total, STYLE_AMOUNT)))
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun sheetStart(widths: List<Int>): String {
        val cols = widths.mapIndexed { i, w -> """<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""" }.joinToString("")
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<worksheet xmlns="$NS"><sheetViews><sheetView workbookViewId="0">""" +
            """<pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""" +
            "<cols>$cols</cols><sheetData>"
    }

    // ---- cells --------------------------------------------------------------------------

    private fun row(n: Int, vararg cells: String) = "<row r=\"$n\">" + cells.joinToString("") + "</row>"

    private fun text(ref: String, value: String, style: Int = STYLE_NORMAL): String {
        val s = if (style == STYLE_NORMAL) "" else """ s="$style""""
        return """<c r="$ref"$s t="inlineStr"><is><t xml:space="preserve">${escape(value)}</t></is></c>"""
    }

    private fun number(ref: String, value: Double, style: Int, plain: Boolean = false): String {
        val v = if (plain) value.toLong().toString() else BigDecimal.valueOf(value).toPlainString()
        val s = if (style == STYLE_NORMAL) "" else """ s="$style""""
        return """<c r="$ref"$s><v>$v</v></c>"""
    }

    private fun escape(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                ch == '\'' -> sb.append("&apos;")
                ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r' -> { /* not allowed in XML, dropped */ }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    // ---- fixed parts --------------------------------------------------------------------

    private const val HEAD = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""

    private const val CONTENT_TYPES = HEAD +
        """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
        """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
        """<Default Extension="xml" ContentType="application/xml"/>""" +
        """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
        """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
        """<Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
        """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
        "</Types>"

    private const val ROOT_RELS = HEAD +
        """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
        """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
        "</Relationships>"

    private const val WORKBOOK = HEAD +
        """<workbook xmlns="$NS" xmlns:r="$REL"><sheets>""" +
        """<sheet name="Payments" sheetId="1" r:id="rId1"/>""" +
        """<sheet name="By category" sheetId="2" r:id="rId2"/>""" +
        "</sheets></workbook>"

    private const val WORKBOOK_RELS = HEAD +
        """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
        """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>""" +
        """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>""" +
        """<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
        "</Relationships>"

    private const val STYLES = HEAD +
        """<styleSheet xmlns="$NS">""" +
        """<numFmts count="1"><numFmt numFmtId="164" formatCode="dd\-mmm\-yyyy"/></numFmts>""" +
        """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
        """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
        """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
        """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
        """<cellXfs count="4">""" +
        """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
        """<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
        """<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
        """<xf numFmtId="4" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
        "</cellXfs>" +
        """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
        "</styleSheet>"
}
