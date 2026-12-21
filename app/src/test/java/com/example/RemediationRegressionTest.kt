package com.example

import com.example.data.model.DocxBlock
import com.example.data.model.DocxDocument
import com.example.data.model.EpubBook
import com.example.data.model.EpubChapter
import com.example.data.model.PptxPresentation
import com.example.data.model.PptxSlide
import com.example.data.model.XlsxCell
import com.example.data.model.XlsxSheet
import com.example.data.model.XlsxWorkbook
import com.example.engine.DocxEngine
import com.example.engine.EngineReadResult
import com.example.engine.EpubEngine
import com.example.engine.FileSignature
import com.example.engine.FormulaEvaluator
import com.example.engine.PdfEngine
import com.example.engine.PptxEngine
import com.example.engine.XlsxEngine
import com.example.engine.XmlUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class RemediationRegressionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test(expected = SecurityException::class)
    fun zipPathTraversal_isRejected() {
        XmlUtils.sanitizeZipPath("../../evil.xml")
    }

    @Test(expected = SecurityException::class)
    fun zipNullByte_isRejected() {
        XmlUtils.sanitizeZipPath("word/doc\u0000.xml")
    }

    @Test(expected = SecurityException::class)
    fun zipTooManyEntries_isRejected() {
        val file = tempFolder.newFile("bomb_entries.zip")
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            for (i in 0..1005) {
                zos.putNextEntry(ZipEntry("f$i.txt"))
                zos.write("x".toByteArray())
                zos.closeEntry()
            }
        }
        XmlUtils.readZipEntries(file)
    }

    @Test
    fun detectSignature_distinguishesZipOle2PdfEmptyOther() {
        val empty = tempFolder.newFile("empty.bin")
        assertEquals(FileSignature.Empty, XmlUtils.detectSignature(empty))

        val ole2 = tempFolder.newFile("legacy.doc")
        ole2.writeBytes(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte(), 0, 0))
        assertEquals(FileSignature.Ole2Legacy, XmlUtils.detectSignature(ole2))

        val pdf = tempFolder.newFile("sample.pdf")
        pdf.writeBytes("%PDF-1.4\n".toByteArray(Charsets.US_ASCII))
        assertEquals(FileSignature.Pdf, XmlUtils.detectSignature(pdf))

        val other = tempFolder.newFile("plain.bin")
        other.writeBytes("HELLO WORLD".toByteArray(Charsets.US_ASCII))
        assertEquals(FileSignature.Other, XmlUtils.detectSignature(other))
    }

    @Test
    fun enginesReturnReadOnlyOrFailedForLegacyAndCorruptFiles() {
        val legacyDoc = tempFolder.newFile("old.doc")
        legacyDoc.writeBytes(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte()))
        assertTrue(DocxEngine.readResult(legacyDoc) is EngineReadResult.ReadOnly)

        val legacyXls = tempFolder.newFile("old.xls")
        legacyXls.writeBytes(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte()))
        assertTrue(XlsxEngine.readResult(legacyXls) is EngineReadResult.ReadOnly)

        val badDocx = tempFolder.newFile("bad.docx")
        badDocx.writeText("NOT A ZIP")
        assertTrue(DocxEngine.readResult(badDocx) is EngineReadResult.Failed)
    }

    @Test
    fun docxPatchInPlace_preservesEmbeddedMediaAndWarns() {
        val file = tempFolder.newFile("rich.docx")
        DocxEngine.write(file, DocxDocument(listOf(DocxBlock.Paragraph(text = "Original"))))
        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4, 5)
        XmlUtils.patchZipAtomic(
            sourceFile = file,
            targetFile = file,
            replacements = mapOf("word/media/logo.png" to fakePng)
        )

        val readRes = DocxEngine.readResult(file) as EngineReadResult.Editable
        assertTrue("Expected media warning", readRes.warning != null)

        DocxEngine.write(file, DocxDocument(listOf(DocxBlock.Paragraph(text = "Edited text"))))
        val parsed = DocxEngine.read(file)
        assertEquals("Edited text", (parsed.blocks[0] as DocxBlock.Paragraph).text)

        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/media/logo.png")
            assertTrue("Embedded logo must survive save", entry != null)
            val bytes = zip.getInputStream(entry).use { it.readBytes() }
            assertArrayEquals(fakePng, bytes)
        }
    }

    @Test
    fun xlsxPatchInPlace_preservesChartsCleansRemovedSheetsAndCachesStringBooleanFormulas() {
        val file = tempFolder.newFile("charts.xlsx")
        val wb = XlsxWorkbook(
            listOf(
                XlsxSheet(
                    name = "S1",
                    rowCount = 10,
                    colCount = 4,
                    cells = mapOf(
                        (0 to 0) to XlsxCell("10"),
                        (0 to 1) to XlsxCell("=IF(A1>5,\"OK\",\"LOW\")"),
                        (0 to 2) to XlsxCell("=A1>5")
                    )
                ),
                XlsxSheet(name = "S2", rowCount = 10, colCount = 4)
            )
        )
        XlsxEngine.write(file, wb)
        val fakeChart = "<chart/>".toByteArray(Charsets.UTF_8)
        XmlUtils.patchZipAtomic(file, file, mapOf("xl/charts/chart1.xml" to fakeChart))

        // Save back with only 1 sheet to verify sheet2 cleanup + chart preservation
        XlsxEngine.write(file, XlsxWorkbook(listOf(wb.sheets[0])))
        ZipFile(file).use { zip ->
            val chart = zip.getEntry("xl/charts/chart1.xml")
            assertTrue("Chart XML must survive patch-in-place save", chart != null)
            assertArrayEquals(fakeChart, zip.getInputStream(chart).use { it.readBytes() })
            assertTrue("Removed sheet2.xml should be pruned", zip.getEntry("xl/worksheets/sheet2.xml") == null)

            val sheet1Xml = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).use {
                it.readBytes().toString(Charsets.UTF_8)
            }
            assertTrue("String formula should cache t=\"str\"", sheet1Xml.contains("""t="str"""") && sheet1Xml.contains("<v>OK</v>"))
            assertTrue("Boolean formula should cache t=\"b\" <v>1</v>", sheet1Xml.contains("""t="b"""") && sheet1Xml.contains("<v>1</v>"))
        }
    }

    @Test
    fun pptxPatchInPlace_preservesMediaAndPrunesDeletedSlides() {
        val file = tempFolder.newFile("deck.pptx")
        PptxEngine.write(
            file,
            PptxPresentation(
                listOf(
                    PptxSlide(title = "Slide 1"),
                    PptxSlide(title = "Slide 2")
                )
            )
        )
        val fakeImg = byteArrayOf(10, 20, 30, 40)
        XmlUtils.patchZipAtomic(file, file, mapOf("ppt/media/img1.png" to fakeImg))

        PptxEngine.write(file, PptxPresentation(listOf(PptxSlide(title = "Updated"))))
        ZipFile(file).use { zip ->
            assertTrue(zip.getEntry("ppt/media/img1.png") != null)
            assertArrayEquals(fakeImg, zip.getInputStream(zip.getEntry("ppt/media/img1.png")).use { it.readBytes() })
            assertTrue(zip.getEntry("ppt/slides/slide2.xml") == null)
        }
        assertEquals("Updated", PptxEngine.read(file).slides[0].title)
    }

    @Test
    fun epubPatchInPlace_preservesCssCoverDollarSignAndMimetypeFirst() {
        val file = tempFolder.newFile("book.epub")
        EpubEngine.write(
            file,
            EpubBook(
                title = "Original",
                author = "Author",
                language = "en",
                chapters = listOf(EpubChapter(href = "OEBPS/ch1.xhtml", title = "Intro", text = "Hello"))
            )
        )
        val css = "body { color: #333; }".toByteArray(Charsets.UTF_8)
        XmlUtils.patchZipAtomic(file, file, mapOf("OEBPS/styles.css" to css), uncompressedFirst = "mimetype")

        EpubEngine.write(
            file,
            EpubBook(
                title = "Price $100 Guide",
                author = "Author",
                language = "en",
                chapters = listOf(EpubChapter(href = "OEBPS/ch1.xhtml", title = "Cost $1", text = "Saves $50 daily."))
            )
        )
        ZipFile(file).use { zip ->
            val first = zip.entries().nextElement()
            assertEquals("mimetype", first.name)
            assertEquals(ZipEntry.STORED, first.method)
            assertArrayEquals(css, zip.getInputStream(zip.getEntry("OEBPS/styles.css")).use { it.readBytes() })
        }
        val readBack = EpubEngine.read(file)
        assertTrue(readBack.title.contains("$100"))
        assertTrue(readBack.chapters[0].text.contains("$50"))
        assertFalse(readBack.chapters[0].text.contains("null"))
    }

    @Test
    fun formulaEvaluator_supportsNewTextAndConditionalFunctions() {
        val grid = mapOf(
            (0 to 0) to "Elma",
            (1 to 0) to "Armut",
            (2 to 0) to "Elma",
            (0 to 1) to "10",
            (1 to 1) to "20",
            (2 to 1) to "30",
            (0 to 2) to "  merhaba   dünya  "
        )
        val lookup: (Int, Int) -> String = { r, c -> grid[r to c].orEmpty() }

        assertEquals("4", FormulaEvaluator.evaluateDisplay("=LEN(A1)", lookup))
        assertEquals("ELMA", FormulaEvaluator.evaluateDisplay("=UPPER(A1)", lookup))
        assertEquals("elma", FormulaEvaluator.evaluateDisplay("=LOWER(A1)", lookup))
        assertEquals("merhaba dünya", FormulaEvaluator.evaluateDisplay("=TRIM(C1)", lookup))
        assertEquals("Elma-10", FormulaEvaluator.evaluateDisplay("=CONCAT(A1,\"-\",B1)", lookup))
        assertEquals("Elma10", FormulaEvaluator.evaluateDisplay("=A1&B1", lookup))
        assertEquals("2", FormulaEvaluator.evaluateDisplay("=COUNTIF(A1:A3,\"elma\")", lookup))
        assertEquals("2", FormulaEvaluator.evaluateDisplay("=COUNTIF(B1:B3,\">=20\")", lookup))
        assertEquals("40", FormulaEvaluator.evaluateDisplay("=SUMIF(A1:A3,\"elma\",B1:B3)", lookup))
        assertEquals("50", FormulaEvaluator.evaluateDisplay("=SUMIF(B1:B3,\">15\")", lookup))
    }

    @Test
    fun pdfFallback_paginatesLongContentIntoMultiplePages() {
        val file = tempFolder.newFile("multipage.pdf")
        val longBody = (1..120).joinToString("\n") { "Satir $it: Cok sayfali PDF testi." }
        PdfEngine.writeValidFallbackPdf(file, "Uzun Belge", longBody)

        val content = file.readBytes().toString(Charsets.US_ASCII)
        assertTrue(content.startsWith("%PDF-1.4"))
        assertTrue("Expected /Count 3 for 120 lines", content.contains("/Count 3"))
        assertTrue("Expected valid xref table", content.contains("xref\n") && content.contains("%%EOF"))
    }
}
