package com.example.financeapp

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper

object PdfParser {
    fun init(context: Context) {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    /** Extracts text; many bank PDFs are password protected, hence [PasswordRequiredException]. */
    fun extractText(context: Context, uri: Uri, password: String = ""): String {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw StatementException("Couldn't open the selected file.")
        return input.use { stream ->
            val document = try {
                PDDocument.load(stream, password)
            } catch (e: InvalidPasswordException) {
                throw PasswordRequiredException(wrongPassword = password.isNotEmpty())
            }
            document.use { doc ->
                val stripper = PDFTextStripper()
                stripper.sortByPosition = true
                stripper.getText(doc)
            }
        }
    }
}
