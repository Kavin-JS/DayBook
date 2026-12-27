package com.example.financeapp

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

/** Reads a picked file (PDF / CSV / XLSX / Word) and returns transactions. Pure parsing lives in [StatementParsing]. */
object StatementParser {

    val PICKER_MIME_TYPES = arrayOf(
        "application/pdf",
        "text/csv",
        "text/comma-separated-values",
        "text/plain",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/msword",
        "application/octet-stream"
    )

    fun parseUri(context: Context, uri: Uri, password: String = ""): List<ParsedRow> {
        val resolver = context.contentResolver
        val ext = displayName(context, uri).orEmpty().lowercase().substringAfterLast('.', "")
        val mime = resolver.getType(uri).orEmpty().lowercase()

        val kind = when {
            ext == "pdf" || mime == "application/pdf" -> Kind.PDF
            ext in setOf("csv", "tsv", "txt") -> Kind.CSV
            ext in setOf("xlsx", "xlsm") || mime.contains("spreadsheetml") -> Kind.XLSX
            ext in setOf("docx", "docm") || mime.contains("wordprocessingml") -> Kind.DOCX
            ext == "xls" -> throw StatementException(
                "Old .xls files aren't supported. Re-save it as .xlsx or .csv and try again."
            )
            ext == "doc" -> throw StatementException(
                "Old .doc files aren't supported. Save it as .docx or PDF and try again."
            )
            mime.startsWith("text/") -> Kind.CSV
            else -> throw StatementException("Unsupported file type. Choose a PDF, CSV, Excel or Word statement.")
        }

        val rows: List<ParsedRow> = when (kind) {
            Kind.PDF -> StatementParsing.parsePdfText(PdfParser.extractText(context, uri, password))
            Kind.CSV -> {
                val text = resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    ?: throw StatementException("Couldn't open the selected file.")
                StatementParsing.parseTable(StatementParsing.parseCsv(text))
            }
            Kind.XLSX -> {
                val sheets = resolver.openInputStream(uri)?.use { XlsxReader.readSheets(it) }
                    ?: throw StatementException("Couldn't open the selected file.")
                sheets.asSequence().map { StatementParsing.parseTable(it) }.firstOrNull { it.isNotEmpty() }
                    ?: emptyList()
            }
            Kind.DOCX -> {
                val doc = resolver.openInputStream(uri)?.use { DocxReader.read(it) }
                    ?: throw StatementException("Couldn't open the selected file.")
                // a table is the usual shape; if there is none, read lines of text like a PDF
                doc.tables.asSequence().map { StatementParsing.parseTable(it) }.firstOrNull { it.isNotEmpty() }
                    ?: StatementParsing.parsePdfText(doc.paragraphs.joinToString("\n"))
            }
        }

        if (rows.isEmpty()) {
            throw StatementException(
                when (kind) {
                    Kind.PDF -> "No transactions found. Scanned (image-only) PDFs can't be read; try your bank's CSV or XLSX export."
                    Kind.DOCX -> "No transactions found. The Word file needs a table with a Date column plus Amount, or Debit/Credit columns."
                    else -> "No transactions found. The file needs a Date column plus Amount, or Debit/Credit columns."
                }
            )
        }
        return rows
    }

    /** Categorises rows and numbers identical ones so legitimate repeats aren't treated as duplicates. */
    fun toEntities(
        rows: List<ParsedRow>,
        rules: Map<String, String> = emptyMap(),
        config: CategoryConfig = CategoryConfig.EMPTY
    ): List<Transaction> {
        val seen = HashMap<String, Int>()
        return rows.map { r ->
            val key = "${r.date}|${r.description}|${r.amount}"
            val seq = seen[key] ?: 0
            seen[key] = seq + 1
            val (category, investment) = Categorizer.classify(r.description, r.type, rules, config)
            Transaction(
                date = r.date, description = r.description, amount = r.amount, type = r.type,
                category = category, isInvestment = investment, seq = seq
            )
        }
    }

    private enum class Kind { PDF, CSV, XLSX, DOCX }

    private fun displayName(context: Context, uri: Uri): String? =
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
}
