package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.FormatCsvColor
import com.example.ui.theme.FormatEpubColor
import com.example.ui.theme.FormatExcelColor
import com.example.ui.theme.FormatMdColor
import com.example.ui.theme.FormatPdfColor
import com.example.ui.theme.FormatPptColor
import com.example.ui.theme.FormatTxtColor
import com.example.ui.theme.FormatWordColor

enum class DocumentFormat(
    val extension: String,
    val badge: String,
    val mimeType: String,
    val displayNameTr: String,
    val displayNameEn: String,
    val accentColor: Color
) {
    DOCX(
        extension = "docx",
        badge = "DOCX",
        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        displayNameTr = "Word",
        displayNameEn = "Word",
        accentColor = FormatWordColor
    ),
    XLSX(
        extension = "xlsx",
        badge = "XLSX",
        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        displayNameTr = "Excel",
        displayNameEn = "Excel",
        accentColor = FormatExcelColor
    ),
    PPTX(
        extension = "pptx",
        badge = "PPTX",
        mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        displayNameTr = "Sunum",
        displayNameEn = "Slides",
        accentColor = FormatPptColor
    ),
    PDF(
        extension = "pdf",
        badge = "PDF",
        mimeType = "application/pdf",
        displayNameTr = "PDF",
        displayNameEn = "PDF",
        accentColor = FormatPdfColor
    ),
    EPUB(
        extension = "epub",
        badge = "EPUB",
        mimeType = "application/epub+zip",
        displayNameTr = "E-Kitap",
        displayNameEn = "EPUB",
        accentColor = FormatEpubColor
    ),
    TXT(
        extension = "txt",
        badge = "TXT",
        mimeType = "text/plain",
        displayNameTr = "Metin",
        displayNameEn = "Text",
        accentColor = FormatTxtColor
    ),
    CSV(
        extension = "csv",
        badge = "CSV",
        mimeType = "text/csv",
        displayNameTr = "CSV",
        displayNameEn = "CSV",
        accentColor = FormatCsvColor
    ),
    MD(
        extension = "md",
        badge = "MD",
        mimeType = "text/markdown",
        displayNameTr = "Markdown",
        displayNameEn = "Markdown",
        accentColor = FormatMdColor
    );

    companion object {
        val supportedMimeTypes: Array<String> = arrayOf(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.ms-powerpoint",
            "application/epub+zip",
            "text/plain",
            "text/csv",
            "text/comma-separated-values",
            "text/tab-separated-values",
            "text/markdown",
            "text/x-markdown",
            "application/octet-stream"
        )

        fun fromFileName(fileName: String): DocumentFormat? {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "docx", "doc" -> DOCX
                "xlsx", "xls" -> XLSX
                "pptx", "ppt" -> PPTX
                "pdf" -> PDF
                "epub" -> EPUB
                "txt", "log" -> TXT
                "csv", "tsv" -> CSV
                "md", "markdown" -> MD
                else -> null
            }
        }

        fun fromMimeType(mimeType: String?): DocumentFormat? {
            if (mimeType == null) return null
            val clean = mimeType.substringBefore(';').trim().lowercase()
            return when (clean) {
                "application/pdf" -> PDF
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/msword" -> DOCX
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-excel" -> XLSX
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "application/vnd.ms-powerpoint" -> PPTX
                "application/epub+zip" -> EPUB
                "text/csv", "text/comma-separated-values", "text/tab-separated-values" -> CSV
                "text/markdown", "text/x-markdown" -> MD
                "text/plain" -> TXT
                else -> null
            }
        }
    }
}

enum class SortOrder {
    NEWEST, NAME, SIZE, FORMAT
}
