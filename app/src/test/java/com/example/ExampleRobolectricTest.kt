package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DocumentEntity
import com.example.data.local.FolioDatabase
import com.example.data.model.DocumentFormat
import com.example.data.model.MarkdownBlock
import com.example.data.repository.DocumentRepository
import com.example.data.repository.SampleDocumentSeeder
import com.example.engine.DocxEngine
import com.example.engine.EpubEngine
import com.example.engine.MarkdownEngine
import com.example.engine.PptxEngine
import com.example.engine.TxtEngine
import com.example.engine.XlsxEngine
import com.example.engine.XmlUtils
import com.example.i18n.AppLanguage
import com.example.i18n.stringsFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun appNameMatchesMetna() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Metna", context.getString(R.string.app_name))
    }

    @Test
    fun bilingualStringsReturnDistinctLabels() {
        val tr = stringsFor(AppLanguage.TR)
        val en = stringsFor(AppLanguage.EN)
        assertEquals("Kütüphane", tr.navLibrary)
        assertEquals("Library", en.navLibrary)
        assertEquals("Ayarlar", tr.navSettings)
        assertEquals("Settings", en.navSettings)
    }

    @Test
    fun sampleSeederCreatesAll8ValidDocumentsInRoom() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, FolioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val docsDir = File(context.cacheDir, "test_docs_${System.nanoTime()}").apply { mkdirs() }
        try {
            SampleDocumentSeeder.seedIfNeeded(docsDir, db.documentDao(), db.folderDao())
            val docs = db.documentDao().observeAll().first()
            val folders = db.folderDao().observeAll().first()

            assertEquals(8, docs.size)
            assertEquals(2, folders.size)
            val formats = docs.map { it.format }.toSet()
            assertEquals(
                setOf("DOCX", "XLSX", "PPTX", "PDF", "EPUB", "MD", "CSV", "TXT"),
                formats
            )

            docs.forEach { doc ->
                val f = File(doc.localPath)
                assertTrue("Missing file for ${doc.format}", f.exists() && f.length() > 0L)
                when (doc.format) {
                    "DOCX" -> assertTrue(DocxEngine.read(f).blocks.isNotEmpty())
                    "XLSX" -> assertTrue(XlsxEngine.read(f).sheets.size >= 2)
                    "PPTX" -> assertTrue(PptxEngine.read(f).slides.size >= 3)
                    "EPUB" -> assertTrue(EpubEngine.read(f).chapters.size >= 3)
                }
            }
        } finally {
            db.close()
            docsDir.deleteRecursively()
        }
    }

    @Test
    fun allowBackupIsDisabledInManifest() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val flags = context.applicationInfo.flags
        val allowBackup = (flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        assertFalse("allowBackup must be false for local user documents", allowBackup)
    }

    @Test
    fun exportCacheCleanupRemovesStaleFiles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, FolioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = DocumentRepository(
                context = context,
                documentDao = db.documentDao(),
                folderDao = db.folderDao(),
                pdfAnnotationDao = db.pdfAnnotationDao(),
                documentNoteDao = db.documentNoteDao()
            )
            val stale = repo.createExportCacheFile("stale_old.txt")
            stale.writeText("old")
            stale.setLastModified(System.currentTimeMillis() - 48L * 60L * 60L * 1000L)

            val fresh = repo.createExportCacheFile("fresh_new.txt")
            fresh.writeText("new")

            repo.cleanupExportCache()
            assertFalse("Stale cache file should be deleted", stale.exists())
            assertTrue("Fresh cache file should remain", fresh.exists())
        } finally {
            db.close()
        }
    }

    @Test
    fun xmlUtilsCommitTempFileSwapsSafelyWithoutLeftovers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dir = File(context.cacheDir, "atomic_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            val target = File(dir, "doc.txt").apply { writeText("old-content") }
            val tmp = File(dir, "doc.txt.tmp").apply { writeText("new-content") }
            XmlUtils.commitTempFile(tmp, target)
            assertEquals("new-content", target.readText())
            assertFalse("Temp file must not remain", tmp.exists())
            val leftovers = dir.listFiles()?.filter { it.name.endsWith(".bak") || it.name.endsWith(".tmp") }.orEmpty()
            assertTrue("No .bak/.tmp leftovers allowed: $leftovers", leftovers.isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun txtEngineRejectsOversizedFiles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bigFile = File(context.cacheDir, "oversized_${System.nanoTime()}.txt")
        try {
            java.io.RandomAccessFile(bigFile, "rw").use { raf ->
                raf.setLength(TxtEngine.MAX_TEXT_FILE_BYTES + 1024L)
            }
            try {
                TxtEngine.readWithEncoding(bigFile)
                fail("Expected IllegalStateException for oversized TXT file")
            } catch (ex: IllegalStateException) {
                assertEquals(TxtEngine.ERROR_FILE_TOO_LARGE, ex.message)
            }
        } finally {
            bigFile.delete()
        }
    }

    @Test
    fun renameAndDuplicateFallbackToMetnaDocumentForSpecialChars() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, FolioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = DocumentRepository(
                context = context,
                documentDao = db.documentDao(),
                folderDao = db.folderDao(),
                pdfAnnotationDao = db.pdfAnnotationDao(),
                documentNoteDao = db.documentNoteDao()
            )
            val created = repo.createNewDocument("Initial", DocumentFormat.TXT, null, isTurkish = true)
            repo.renameDocument(created, "///:::***???")
            val renamed = repo.getDocument(created.id)!!
            assertTrue("Expected fallback filename, got ${renamed.fileName}", renamed.fileName.startsWith("Metna_Document"))

            val dup = repo.duplicateDocument(renamed)!!
            assertTrue("Expected valid duplicated filename, got ${dup.fileName}", dup.fileName.endsWith(".txt"))
            assertTrue(File(dup.localPath).exists())
        } finally {
            db.close()
        }
    }

    @Test
    fun multiShareWithSameFileNameProducesDistinctUrisAndContents() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, FolioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = DocumentRepository(
                context = context,
                documentDao = db.documentDao(),
                folderDao = db.folderDao(),
                pdfAnnotationDao = db.pdfAnnotationDao(),
                documentNoteDao = db.documentNoteDao()
            )
            val fileA = File(context.cacheDir, "share_src_a_${System.nanoTime()}.txt").apply { writeText("content-A") }
            val fileB = File(context.cacheDir, "share_src_b_${System.nanoTime()}.txt").apply { writeText("content-B") }
            val docA = DocumentEntity(id = 101L, title = "Doc", fileName = "same.txt", format = "TXT", localPath = fileA.absolutePath, sizeBytes = fileA.length())
            val docB = DocumentEntity(id = 102L, title = "Doc", fileName = "same.txt", format = "TXT", localPath = fileB.absolutePath, sizeBytes = fileB.length())

            val intent = repo.buildMultiShareIntent(listOf(docA, docB))!!
            @Suppress("DEPRECATION")
            val uris = intent.getParcelableArrayListExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM)!!
            assertEquals(2, uris.size)
            assertNotEquals("URIs must not collide on identical filenames", uris[0], uris[1])

            val exportedFiles = File(context.cacheDir, "exports").walkTopDown().filter { it.isFile && it.name == "same.txt" }.toList()
            val contents = exportedFiles.map { it.readText() }.toSet()
            assertTrue(contents.contains("content-A"))
            assertTrue(contents.contains("content-B"))
        } finally {
            db.close()
        }
    }

    @Test
    fun markdownEnginePreservesHashtagsHandlesCrChecklistsAndCleansPlainText() {
        val md = "Intro line\n#hashtag remains paragraph\n# Real Heading\n- [ ] Task\r- [x] Done"
        val blocks = MarkdownEngine.parse(md)
        assertTrue(blocks.any { it is MarkdownBlock.Paragraph && it.text.contains("#hashtag") })
        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.text == "Real Heading" })

        val toggled = MarkdownEngine.toggleChecklistLine("- [ ] First\r- [ ] Second", 1)
        assertTrue(toggled.contains("[x] Second"))

        val plain = MarkdownEngine.toPlainText("```kotlin\nval x = 1\n```\n> Quoted\n![Logo](img.png)")
        assertFalse(plain.contains("```"))
        assertFalse(plain.contains("> Quoted"))
        assertFalse(plain.contains("![Logo]"))
    }

    @Test
    fun xlsxEngineParsesRealBoldStylesXmlIndices() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "styles_test_${System.nanoTime()}.xlsx")
        try {
            ZipOutputStream(FileOutputStream(file)).use { zip ->
                fun put(name: String, xml: String) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(xml.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
                put(
                    "xl/workbook.xml",
                    """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="S1" sheetId="1" r:id="rId1"/></sheets></workbook>"""
                )
                put(
                    "xl/styles.xml",
                    """
                    <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <fonts>
                        <font><name val="Calibri"/></font>
                        <font><i/><name val="Calibri"/></font>
                        <font><b/><name val="Calibri"/></font>
                      </fonts>
                      <cellXfs>
                        <xf fontId="0"/>
                        <xf fontId="1"/>
                        <xf fontId="2"/>
                      </cellXfs>
                    </styleSheet>
                    """.trimIndent()
                )
                put(
                    "xl/worksheets/sheet1.xml",
                    """
                    <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>
                      <row r="1">
                        <c r="A1" s="1" t="inlineStr"><is><t>Italic</t></is></c>
                        <c r="B1" s="2" t="inlineStr"><is><t>Bold</t></is></c>
                      </row>
                    </sheetData></worksheet>
                    """.trimIndent()
                )
            }
            val wb = XlsxEngine.read(file)
            val sheet = wb.sheets.first()
            assertFalse("Style 1 (italic) must NOT be bold", sheet.cells[0 to 0]?.bold == true)
            assertTrue("Style 2 (bold) MUST be bold", sheet.cells[0 to 1]?.bold == true)
        } finally {
            file.delete()
        }
    }

    @Test
    fun pptxEngineResolvesNotesSlideViaRels() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "notes_rels_test_${System.nanoTime()}.pptx")
        try {
            ZipOutputStream(FileOutputStream(file)).use { zip ->
                fun put(name: String, xml: String) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(xml.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
                put(
                    "ppt/slides/slide1.xml",
                    """<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><p:cSld><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>Slide Title</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>"""
                )
                put(
                    "ppt/slides/_rels/slide1.xml.rels",
                    """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/notesSlide" Target="../notesSlides/notesSlide9.xml"/></Relationships>"""
                )
                put(
                    "ppt/notesSlides/notesSlide9.xml",
                    """<p:notes xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><p:cSld><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>Mapped Note Text</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:notes>"""
                )
            }
            val pres = PptxEngine.read(file)
            assertEquals("Mapped Note Text", pres.slides.first().notes)
        } finally {
            file.delete()
        }
    }
}
