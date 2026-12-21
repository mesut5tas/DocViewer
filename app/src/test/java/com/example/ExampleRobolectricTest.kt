package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FolioDatabase
import com.example.data.repository.SampleDocumentSeeder
import com.example.engine.DocxEngine
import com.example.engine.EpubEngine
import com.example.engine.PptxEngine
import com.example.engine.XlsxEngine
import com.example.i18n.AppLanguage
import com.example.i18n.stringsFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun appNameMatchesFolioDesk() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("FolioDesk", context.getString(R.string.app_name))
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
        org.junit.Assert.assertFalse("allowBackup must be false for local user documents", allowBackup)
    }

    @Test
    fun exportCacheCleanupRemovesStaleFiles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, FolioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = com.example.data.repository.DocumentRepository(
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
            org.junit.Assert.assertFalse("Stale cache file should be deleted", stale.exists())
            assertTrue("Fresh cache file should remain", fresh.exists())
        } finally {
            db.close()
        }
    }
}
