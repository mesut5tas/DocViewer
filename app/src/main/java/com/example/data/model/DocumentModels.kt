package com.example.data.model

import java.util.UUID

// ---------------- DOCX ----------------

enum class DocxAlign { LEFT, CENTER, RIGHT }

enum class DocxListType { NONE, BULLET, NUMBERED }

sealed class DocxBlock {
    abstract val id: String

    data class Paragraph(
        override val id: String = UUID.randomUUID().toString(),
        val text: String = "",
        val headingLevel: Int = 0, // 0=body, 1=H1, 2=H2, 3=H3
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val highlight: Boolean = false,
        val textColorHex: String? = null,
        val align: DocxAlign = DocxAlign.LEFT,
        val listType: DocxListType = DocxListType.NONE
    ) : DocxBlock()

    data class Table(
        override val id: String = UUID.randomUUID().toString(),
        val rows: List<List<String>>
    ) : DocxBlock()
}

data class DocxDocument(
    val blocks: List<DocxBlock>
) {
    fun wordCount(): Int = blocks.sumOf { block ->
        when (block) {
            is DocxBlock.Paragraph -> block.text.split(Regex("\\s+")).count { it.isNotBlank() }
            is DocxBlock.Table -> block.rows.flatten().sumOf { cell ->
                cell.split(Regex("\\s+")).count { it.isNotBlank() }
            }
        }
    }

    fun charCount(): Int = blocks.sumOf { block ->
        when (block) {
            is DocxBlock.Paragraph -> block.text.length
            is DocxBlock.Table -> block.rows.flatten().sumOf { it.length }
        }
    }
}

// ---------------- XLSX ----------------

data class XlsxCell(
    val raw: String = "",
    val bold: Boolean = false,
    val bgColorHex: String? = null
)

data class XlsxSheet(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val rowCount: Int,
    val colCount: Int,
    val cells: Map<Pair<Int, Int>, XlsxCell> = emptyMap()
) {
    fun cellRaw(row: Int, col: Int): String = cells[row to col]?.raw.orEmpty()
}

data class XlsxWorkbook(
    val sheets: List<XlsxSheet>
)

// ---------------- PPTX ----------------

enum class SlideTheme(
    val displayTr: String,
    val displayEn: String,
    val bgHex: Long,
    val titleHex: Long,
    val bodyHex: Long,
    val accentHex: Long
) {
    CLASSIC("Klasik", "Classic", 0xFFFAF8F3, 0xFF0F4C5C, 0xFF283236, 0xFFD98A36),
    OCEAN("Okyanus", "Ocean", 0xFF0F3D4C, 0xFFFFFFFF, 0xFFD6ECF2, 0xFFF4A261),
    FOREST("Orman", "Forest", 0xFF1C3829, 0xFFF4F8F2, 0xFFD2E4D7, 0xFF81B29A),
    SLATE("Gece", "Slate", 0xFF1E242B, 0xFFFFFFFF, 0xFFCBD5E1, 0xFF38BDF8),
    WARM("Sıcak", "Warm", 0xFFF6E8D5, 0xFF3E2723, 0xFF5D4037, 0xFFC86D4A)
}

data class PptxSlide(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val bullets: List<String> = emptyList(),
    val notes: String = "",
    val theme: SlideTheme = SlideTheme.CLASSIC
)

data class PptxPresentation(
    val slides: List<PptxSlide>
)

// ---------------- EPUB ----------------

data class EpubChapter(
    val id: String = UUID.randomUUID().toString(),
    val href: String,
    val title: String,
    val text: String
)

data class EpubBook(
    val title: String,
    val author: String,
    val language: String = "tr",
    val chapters: List<EpubChapter>
)

// ---------------- CSV ----------------

data class CsvDocument(
    val delimiter: Char = ',',
    val hasHeader: Boolean = true,
    val rows: List<List<String>>
)

// ---------------- PDF Annotation ----------------

enum class PdfTool {
    PAN, PEN, HIGHLIGHTER, RECT, NOTE
}

data class NormalizedPoint(val x: Float, val y: Float)

data class PdfAnnotationModel(
    val id: Long = 0L,
    val documentId: Long,
    val pageIndex: Int,
    val tool: PdfTool,
    val colorArgb: Long,
    val strokeWidth: Float,
    val points: List<NormalizedPoint> = emptyList(),
    val noteText: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

// ---------------- Markdown AST ----------------

sealed class MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class Paragraph(val text: String) : MarkdownBlock()
    data class BulletItem(val text: String, val lineIndex: Int) : MarkdownBlock()
    data class NumberedItem(val number: Int, val text: String) : MarkdownBlock()
    data class ChecklistItem(val checked: Boolean, val text: String, val lineIndex: Int) : MarkdownBlock()
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock()
    data class Blockquote(val text: String) : MarkdownBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock()
    data object Divider : MarkdownBlock()
}
