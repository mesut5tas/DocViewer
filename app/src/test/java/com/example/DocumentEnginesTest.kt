package com.example

import com.example.data.model.CsvDocument
import com.example.data.model.DocxAlign
import com.example.data.model.DocxBlock
import com.example.data.model.DocxDocument
import com.example.data.model.DocxListType
import com.example.data.model.EpubBook
import com.example.data.model.EpubChapter
import com.example.data.model.MarkdownBlock
import com.example.data.model.NormalizedPoint
import com.example.data.model.PptxPresentation
import com.example.data.model.PptxSlide
import com.example.data.model.SlideTheme
import com.example.data.model.XlsxCell
import com.example.data.model.XlsxSheet
import com.example.data.model.XlsxWorkbook
import com.example.engine.CsvEngine
import com.example.engine.DocxEngine
import com.example.engine.EpubEngine
import com.example.engine.FormulaEvaluator
import com.example.engine.MarkdownEngine
import com.example.engine.PdfEngine
import com.example.engine.PptxEngine
import com.example.engine.TxtEngine
import com.example.engine.XlsxEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.charset.Charset
import java.util.zip.ZipFile

class DocumentEnginesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun docxRoundTrip_preservesTurkishFormattingListsAndTable() {
        val file = tempFolder.newFile("test.docx")
        val input = DocxDocument(
            listOf(
                DocxBlock.Paragraph(
                    text = "Başlık: ğüşıöç ĞÜŞİÖÇ & <test>",
                    headingLevel = 1,
                    bold = true,
                    align = DocxAlign.CENTER
                ),
                DocxBlock.Paragraph(
                    text = "Önemli madde",
                    italic = true,
                    underline = true,
                    highlight = true,
                    listType = DocxListType.BULLET
                ),
                DocxBlock.Table(
                    rows = listOf(
                        listOf("Ad", "Değer"),
                        listOf("Kalem \"A\"", "125")
                    )
                )
            )
        )
        DocxEngine.write(file, input)
        val parsed = DocxEngine.read(file)
        assertEquals(3, parsed.blocks.size)

        val p0 = parsed.blocks[0] as DocxBlock.Paragraph
        assertEquals("Başlık: ğüşıöç ĞÜŞİÖÇ & <test>", p0.text)
        assertEquals(1, p0.headingLevel)
        assertTrue(p0.bold)
        assertEquals(DocxAlign.CENTER, p0.align)

        val p1 = parsed.blocks[1] as DocxBlock.Paragraph
        assertEquals("Önemli madde", p1.text)
        assertTrue(p1.italic)
        assertTrue(p1.underline)
        assertTrue(p1.highlight)
        assertEquals(DocxListType.BULLET, p1.listType)

        val tbl = parsed.blocks[2] as DocxBlock.Table
        assertEquals(2, tbl.rows.size)
        assertEquals("Kalem \"A\"", tbl.rows[1][0])
        assertEquals("125", tbl.rows[1][1])
    }

    @Test
    fun xlsxRoundTrip_preservesMultiSheetsAndFormulas() {
        val file = tempFolder.newFile("test.xlsx")
        val wb = XlsxWorkbook(
            listOf(
                XlsxSheet(
                    name = "Bütçe",
                    rowCount = 10,
                    colCount = 5,
                    cells = mapOf(
                        (0 to 0) to XlsxCell("Ürün", bold = true),
                        (0 to 1) to XlsxCell("Fiyat", bold = true),
                        (1 to 0) to XlsxCell("Defter"),
                        (1 to 1) to XlsxCell("100"),
                        (2 to 0) to XlsxCell("Kalem"),
                        (2 to 1) to XlsxCell("50"),
                        (3 to 1) to XlsxCell("=SUM(B2:B3)", bold = true)
                    )
                ),
                XlsxSheet(
                    name = "Özet",
                    rowCount = 10,
                    colCount = 5,
                    cells = mapOf((0 to 0) to XlsxCell("Notlar"))
                )
            )
        )
        XlsxEngine.write(file, wb)
        val readBack = XlsxEngine.read(file)
        assertEquals(2, readBack.sheets.size)
        assertEquals("Bütçe", readBack.sheets[0].name)
        assertEquals("Özet", readBack.sheets[1].name)
        assertEquals("=SUM(B2:B3)", readBack.sheets[0].cellRaw(3, 1))
        assertTrue(readBack.sheets[0].cells[3 to 1]?.bold == true)
        assertEquals("100", readBack.sheets[0].cellRaw(1, 1))
    }

    @Test
    fun formulaEvaluator_handlesFunctionsPrecedenceCyclesAndDivByZero() {
        val grid = mapOf(
            (0 to 0) to "10",
            (1 to 0) to "20",
            (2 to 0) to "30",
            (3 to 0) to "0",
            (4 to 0) to "=B1",
            (4 to 1) to "=A5"
        )
        val lookup: (Int, Int) -> String = { r, c -> grid[r to c].orEmpty() }

        assertEquals("60", FormulaEvaluator.evaluateDisplay("=SUM(A1:A3)", lookup))
        assertEquals("60", FormulaEvaluator.evaluateDisplay("=TOPLA(A1:A3)", lookup))
        assertEquals("20", FormulaEvaluator.evaluateDisplay("=AVERAGE(A1:A3)", lookup))
        assertEquals("10", FormulaEvaluator.evaluateDisplay("=MIN(A1:A3)", lookup))
        assertEquals("30", FormulaEvaluator.evaluateDisplay("=MAX(A1:A3)", lookup))
        assertEquals("4", FormulaEvaluator.evaluateDisplay("=COUNT(A1:A4)", lookup))
        assertEquals("14", FormulaEvaluator.evaluateDisplay("=2+3*4", lookup))
        assertEquals("20", FormulaEvaluator.evaluateDisplay("=(2+3)*4", lookup))
        assertEquals("Yüksek", FormulaEvaluator.evaluateDisplay("=IF(A3>25,\"Yüksek\",\"Düşük\")", lookup))
        assertEquals("#DIV/0!", FormulaEvaluator.evaluateDisplay("=A1/A4", lookup))
        assertEquals("#CYCLE!", FormulaEvaluator.evaluateDisplay("=A5", lookup, setOf(4 to 0)))
        assertEquals("AA", FormulaEvaluator.colIndexToLetters(26))
        assertEquals(26, FormulaEvaluator.lettersToColIndex("AA"))
    }

    @Test
    fun pptxRoundTrip_preservesSlidesThemesAndSpeakerNotes() {
        val file = tempFolder.newFile("test.pptx")
        val pres = PptxPresentation(
            listOf(
                PptxSlide(
                    title = "Giriş & Özet",
                    bullets = listOf("Madde 1", "Madde 2"),
                    notes = "Sunucu notu",
                    theme = SlideTheme.OCEAN
                ),
                PptxSlide(
                    title = "Sonuç",
                    bullets = listOf("Teşekkürler"),
                    notes = "Kapanış",
                    theme = SlideTheme.FOREST
                )
            )
        )
        PptxEngine.write(file, pres)
        val parsed = PptxEngine.read(file)
        assertEquals(2, parsed.slides.size)
        assertEquals("Giriş & Özet", parsed.slides[0].title)
        assertEquals(SlideTheme.OCEAN, parsed.slides[0].theme)
        assertEquals("Sunucu notu", parsed.slides[0].notes)
        assertEquals(listOf("Madde 1", "Madde 2"), parsed.slides[0].bullets)
        assertEquals(SlideTheme.FOREST, parsed.slides[1].theme)
    }

    @Test
    fun epubRoundTrip_hasStoredMimetypeAndChapters() {
        val file = tempFolder.newFile("test.epub")
        val book = EpubBook(
            title = "Deneme Kitabı",
            author = "Yazar Adı",
            language = "tr",
            chapters = listOf(
                EpubChapter(href = "ch1.xhtml", title = "Bölüm 1", text = "Birinci paragraf.\n\nİkinci paragraf."),
                EpubChapter(href = "ch2.xhtml", title = "Bölüm 2", text = "Türkçe karakterler: şğüıöç.")
            )
        )
        EpubEngine.write(file, book)

        ZipFile(file).use { zip ->
            val firstEntry = zip.entries().nextElement()
            assertEquals("mimetype", firstEntry.name)
            assertEquals(java.util.zip.ZipEntry.STORED, firstEntry.method)
        }

        val parsed = EpubEngine.read(file)
        assertEquals("Deneme Kitabı", parsed.title)
        assertEquals("Yazar Adı", parsed.author)
        assertEquals(2, parsed.chapters.size)
        assertTrue(parsed.chapters[1].text.contains("şğüıöç"))
    }

    @Test
    fun csvEngine_detectsTurkishSemicolonAndHandlesQuotes() {
        val raw = "\uFEFFAd;Açıklama;Fiyat\n\"Kalem; Mavi\";\"İki \"\"tırnak\"\"\";150\nDefter;Çizgili;85"
        val doc = CsvEngine.parse(raw)
        assertEquals(';', doc.delimiter)
        assertEquals(3, doc.rows.size)
        assertEquals("Kalem; Mavi", doc.rows[1][0])
        assertEquals("İki \"tırnak\"", doc.rows[1][1])

        val serialized = CsvEngine.serialize(doc)
        val reparsed = CsvEngine.parse(serialized, ';')
        assertEquals(doc.rows, reparsed.rows)

        val wb = CsvEngine.toXlsxWorkbook(doc, "Stok")
        assertEquals("Stok", wb.sheets[0].name)
        assertEquals("Fiyat", wb.sheets[0].cellRaw(0, 2))
    }

    @Test
    fun txtEngine_detectsUtf8AndTurkishWindows1254() {
        val utf8File = tempFolder.newFile("utf8.txt")
        TxtEngine.write(utf8File, "Merhaba Dünya — ğüşıöç")
        val (uText, uEnc) = TxtEngine.readWithEncoding(utf8File)
        assertEquals("UTF-8", uEnc)
        assertEquals("Merhaba Dünya — ğüşıöç", uText)

        val legacyFile = tempFolder.newFile("tr_legacy.txt")
        val win1254 = Charset.forName("windows-1254")
        legacyFile.writeBytes("İstanbul'da güzel bir gün".toByteArray(win1254))
        val (lText, lEnc) = TxtEngine.readWithEncoding(legacyFile)
        assertEquals("Windows-1254", lEnc)
        assertEquals("İstanbul'da güzel bir gün", lText)
    }

    @Test
    fun markdownEngine_parsesRichBlocksAndTogglesChecklist() {
        val md = """
            # Başlık
            - [ ] İlk görev
            - [x] Biten görev
            > Alıntı
            | A | B |
            | --- | --- |
            | 1 | 2 |
            ```kt
            val x = 1
            ```
        """.trimIndent()
        val blocks = MarkdownEngine.parse(md)
        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.level == 1 })
        assertTrue(blocks.any { it is MarkdownBlock.ChecklistItem && !it.checked })
        assertTrue(blocks.any { it is MarkdownBlock.ChecklistItem && it.checked })
        assertTrue(blocks.any { it is MarkdownBlock.Blockquote })
        assertTrue(blocks.any { it is MarkdownBlock.Table })
        assertTrue(blocks.any { it is MarkdownBlock.CodeBlock && it.language == "kt" })

        val toggled = MarkdownEngine.toggleChecklistLine(md, 1)
        assertTrue(toggled.contains("- [x] İlk görev"))
    }

    @Test
    fun pdfPointsSerialization_roundTripsCleanly() {
        val pts = listOf(NormalizedPoint(0.1f, 0.25f), NormalizedPoint(0.85f, 0.9f))
        val serialized = PdfEngine.serializePoints(pts)
        val decoded = PdfEngine.deserializePoints(serialized)
        assertEquals(2, decoded.size)
        assertEquals(0.1f, decoded[0].x, 0.0001f)
        assertEquals(0.9f, decoded[1].y, 0.0001f)
    }
}
