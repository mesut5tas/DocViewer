package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.local.DocumentDao
import com.example.data.local.DocumentEntity
import com.example.data.local.DocumentNoteDao
import com.example.data.local.DocumentNoteEntity
import com.example.data.local.FolderDao
import com.example.data.local.FolderEntity
import com.example.data.local.PdfAnnotationDao
import com.example.data.local.PdfAnnotationEntity
import com.example.data.model.CsvDocument
import com.example.data.model.DocxBlock
import com.example.data.model.DocxDocument
import com.example.data.model.DocumentFormat
import com.example.data.model.EpubBook
import com.example.data.model.EpubChapter
import com.example.data.model.PdfAnnotationModel
import com.example.data.model.PdfTool
import com.example.data.model.PptxPresentation
import com.example.data.model.PptxSlide
import com.example.data.model.SlideTheme
import com.example.data.model.XlsxCell
import com.example.data.model.XlsxSheet
import com.example.data.model.XlsxWorkbook
import com.example.engine.CsvEngine
import com.example.engine.DocxEngine
import com.example.engine.EpubEngine
import com.example.engine.PdfEngine
import com.example.engine.PptxEngine
import com.example.engine.TxtEngine
import com.example.engine.XlsxEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class DocumentRepository(
    private val context: Context,
    private val documentDao: DocumentDao,
    private val folderDao: FolderDao,
    private val pdfAnnotationDao: PdfAnnotationDao,
    private val documentNoteDao: DocumentNoteDao
) {
    val documentsDir: File
        get() = File(context.filesDir, "documents").apply { mkdirs() }

    private val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    val allDocuments: Flow<List<DocumentEntity>> = documentDao.observeAll()
    val recentDocuments: Flow<List<DocumentEntity>> = documentDao.observeRecent()
    val allFolders: Flow<List<FolderEntity>> = folderDao.observeAll()

    fun observeDocument(id: Long): Flow<DocumentEntity?> = documentDao.observeById(id)

    suspend fun getDocument(id: Long): DocumentEntity? = documentDao.getById(id)

    suspend fun seedSamples() = withContext(Dispatchers.IO) {
        SampleDocumentSeeder.seedIfNeeded(documentsDir, documentDao, folderDao)
    }

    suspend fun createNewDocument(
        rawTitle: String,
        format: DocumentFormat,
        folderId: Long? = null,
        isTurkish: Boolean = true
    ): DocumentEntity = withContext(Dispatchers.IO) {
        val cleanTitle = rawTitle.trim().ifBlank {
            if (isTurkish) "Yeni ${format.displayNameTr}" else "New ${format.displayNameEn}"
        }
        val safeBase = cleanTitle.replace(Regex("[^a-zA-Z0-9ğüşıöçĞÜŞİÖÇ_ -]"), "_").trim('_', ' ').take(50).ifBlank { "Metna_Document" }
        val fileName = "$safeBase.${format.extension}"
        val file = File(documentsDir, "doc_${UUID.randomUUID()}.${format.extension}")

        when (format) {
            DocumentFormat.DOCX -> DocxEngine.write(
                file,
                DocxDocument(
                    listOf(
                        DocxBlock.Paragraph(text = cleanTitle, headingLevel = 1, bold = true),
                        DocxBlock.Paragraph(
                            text = if (isTurkish) "Buraya yazmaya başlayın..." else "Start writing here..."
                        )
                    )
                )
            )
            DocumentFormat.XLSX -> XlsxEngine.write(
                file,
                XlsxWorkbook(
                    listOf(
                        XlsxSheet(
                            name = if (isTurkish) "Sayfa 1" else "Sheet 1",
                            rowCount = 24,
                            colCount = 8,
                            cells = mapOf(
                                (0 to 0) to XlsxCell(if (isTurkish) "Kalem" else "Item", bold = true),
                                (0 to 1) to XlsxCell(if (isTurkish) "Değer" else "Value", bold = true),
                                (1 to 0) to XlsxCell(if (isTurkish) "Örnek" else "Sample"),
                                (1 to 1) to XlsxCell("100")
                            )
                        )
                    )
                )
            )
            DocumentFormat.PPTX -> PptxEngine.write(
                file,
                PptxPresentation(
                    listOf(
                        PptxSlide(
                            title = cleanTitle,
                            bullets = listOf(
                                if (isTurkish) "İlk maddeyi düzenleyin" else "Edit your first bullet point",
                                if (isTurkish) "Yeni slayt eklemek için alttaki + butonunu kullanın" else "Tap + to add another slide"
                            ),
                            notes = "",
                            theme = SlideTheme.OCEAN
                        )
                    )
                )
            )
            DocumentFormat.PDF -> PdfEngine.createTextPdf(
                outputFile = file,
                title = cleanTitle,
                bodyText = if (isTurkish) {
                    "Bu PDF belgesi Metna ile çevrimdışı oluşturuldu. Kalem, fosforlu kalem, kutu ve yapışkan not araçlarıyla işaretleyebilirsiniz."
                } else {
                    "This PDF document was created offline in Metna. Annotate it with pen, highlighter, box, and sticky note tools."
                }
            )
            DocumentFormat.EPUB -> EpubEngine.write(
                file,
                EpubBook(
                    title = cleanTitle,
                    author = "Metna",
                    language = if (isTurkish) "tr" else "en",
                    chapters = listOf(
                        EpubChapter(
                            href = "OEBPS/ch1.xhtml",
                            title = if (isTurkish) "Bölüm 1" else "Chapter 1",
                            text = if (isTurkish) "İlk bölüm içeriğinizi buraya yazın..." else "Write your first chapter here..."
                        )
                    )
                )
            )
            DocumentFormat.TXT -> TxtEngine.write(file, "")
            DocumentFormat.CSV -> CsvEngine.write(
                file,
                CsvDocument(
                    delimiter = if (isTurkish) ';' else ',',
                    hasHeader = true,
                    rows = listOf(
                        listOf(
                            if (isTurkish) "Sütun 1" else "Column 1",
                            if (isTurkish) "Sütun 2" else "Column 2",
                            if (isTurkish) "Sütun 3" else "Column 3"
                        ),
                        listOf("", "", "")
                    )
                )
            )
            DocumentFormat.MD -> TxtEngine.write(
                file,
                "# $cleanTitle\n\n" + if (isTurkish) "- [ ] İlk görev\n" else "- [ ] First task\n"
            )
        }

        val now = System.currentTimeMillis()
        val entity = DocumentEntity(
            title = cleanTitle,
            fileName = fileName,
            format = format.name,
            localPath = file.absolutePath,
            sizeBytes = file.length(),
            folderId = folderId,
            createdAt = now,
            modifiedAt = now,
            lastOpenedAt = now
        )
        val id = documentDao.insert(entity)
        entity.copy(id = id)
    }

    suspend fun importFromUri(uri: Uri, folderId: Long? = null): DocumentEntity? =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val displayName = queryDisplayName(uri) ?: "imported_document.txt"
            val mimeType = resolver.getType(uri)
            val format = DocumentFormat.fromFileName(displayName)
                ?: DocumentFormat.fromMimeType(mimeType)
                ?: return@withContext null

            val ext = displayName.substringAfterLast('.', format.extension).lowercase()
            val safeExt = if (ext.length in 1..6) ext else format.extension
            val targetFile = File(documentsDir, "imp_${UUID.randomUUID()}.$safeExt")

            val copied = runCatching {
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                    }
                } != null
            }.getOrDefault(false)

            if (!copied || !targetFile.exists()) {
                targetFile.delete()
                return@withContext null
            }

            val title = displayName.substringBeforeLast('.').ifBlank { displayName }
            val now = System.currentTimeMillis()
            val entity = DocumentEntity(
                title = title,
                fileName = displayName,
                format = format.name,
                localPath = targetFile.absolutePath,
                sourceUri = uri.toString(),
                sizeBytes = targetFile.length(),
                folderId = folderId,
                createdAt = now,
                modifiedAt = now,
                lastOpenedAt = now
            )
            val id = documentDao.insert(entity)
            entity.copy(id = id)
        }

    private fun queryDisplayName(uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    suspend fun exportToUri(sourceFile: File, targetUri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (!sourceFile.exists()) return@withContext false
        runCatching {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                sourceFile.inputStream().use { inp -> inp.copyTo(out) }
            } != null
        }.getOrDefault(false)
    }

    suspend fun duplicateDocument(doc: DocumentEntity): DocumentEntity? = withContext(Dispatchers.IO) {
        val src = File(doc.localPath)
        if (!src.exists()) return@withContext null
        val ext = src.extension.ifBlank { DocumentFormat.valueOf(doc.format).extension }
        val dst = File(documentsDir, "dup_${UUID.randomUUID()}.$ext")
        runCatching { src.copyTo(dst, overwrite = true) }.getOrNull() ?: return@withContext null
        val now = System.currentTimeMillis()
        val safeDupBase = doc.title.replace(Regex("[^a-zA-Z0-9ğüşıöçĞÜŞİÖÇ_ -]"), "_").trim('_', ' ').take(50).ifBlank { "Metna_Document" }
        val copyEntity = doc.copy(
            id = 0L,
            title = "${doc.title} (2)",
            fileName = "${safeDupBase}_2.$ext",
            localPath = dst.absolutePath,
            sizeBytes = dst.length(),
            createdAt = now,
            modifiedAt = now,
            lastOpenedAt = 0L
        )
        val id = documentDao.insert(copyEntity)
        copyEntity.copy(id = id)
    }

    suspend fun deleteDocument(doc: DocumentEntity) = withContext(Dispatchers.IO) {
        runCatching { File(doc.localPath).delete() }
        documentDao.delete(doc)
    }

    suspend fun renameDocument(doc: DocumentEntity, newTitle: String) = withContext(Dispatchers.IO) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return@withContext
        val fmt = runCatching { DocumentFormat.valueOf(doc.format) }.getOrDefault(DocumentFormat.TXT)
        val safeBase = clean.replace(Regex("[^a-zA-Z0-9ğüşıöçĞÜŞİÖÇ_ -]"), "_").trim('_', ' ').take(50).ifBlank { "Metna_Document" }
        documentDao.rename(doc.id, clean, "$safeBase.${fmt.extension}", System.currentTimeMillis())
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) = documentDao.setFavorite(id, favorite)

    suspend fun moveToFolder(id: Long, folderId: Long?) = documentDao.moveToFolder(id, folderId)

    suspend fun updateFileStats(id: Long, file: File) {
        documentDao.updateFileStats(id, file.length(), System.currentTimeMillis())
    }

    suspend fun updateReadingProgress(id: Long, position: Int, progress: Float) {
        documentDao.updateReadingProgress(
            id = id,
            timestamp = System.currentTimeMillis(),
            position = position,
            progress = progress.coerceIn(0f, 1f)
        )
    }

    suspend fun createFolder(name: String, colorHex: Long): Long? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        return folderDao.insert(FolderEntity(name = clean, colorHex = colorHex))
    }

    suspend fun updateFolder(folder: FolderEntity, name: String, colorHex: Long) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        folderDao.update(folder.copy(name = clean, colorHex = colorHex))
    }

    suspend fun deleteFolder(folder: FolderEntity) = folderDao.delete(folder)

    // PDF Annotations
    fun observePdfAnnotations(documentId: Long): Flow<List<PdfAnnotationModel>> =
        pdfAnnotationDao.observeForDocument(documentId).map { list ->
            list.map { it.toModel() }
        }

    suspend fun getPdfAnnotations(documentId: Long): List<PdfAnnotationModel> =
        pdfAnnotationDao.getForDocument(documentId).map { it.toModel() }

    suspend fun addPdfAnnotation(model: PdfAnnotationModel): Long =
        pdfAnnotationDao.insert(
            PdfAnnotationEntity(
                id = model.id,
                documentId = model.documentId,
                pageIndex = model.pageIndex,
                tool = model.tool.name,
                colorArgb = model.colorArgb,
                strokeWidth = model.strokeWidth,
                pointsSerialized = PdfEngine.serializePoints(model.points),
                noteText = model.noteText,
                createdAt = model.createdAt
            )
        )

    suspend fun deletePdfAnnotation(id: Long) = pdfAnnotationDao.deleteById(id)

    suspend fun clearPdfPageAnnotations(documentId: Long, pageIndex: Int) =
        pdfAnnotationDao.clearPage(documentId, pageIndex)

    private fun PdfAnnotationEntity.toModel() = PdfAnnotationModel(
        id = id,
        documentId = documentId,
        pageIndex = pageIndex,
        tool = runCatching { PdfTool.valueOf(tool) }.getOrDefault(PdfTool.PEN),
        colorArgb = colorArgb,
        strokeWidth = strokeWidth,
        points = PdfEngine.deserializePoints(pointsSerialized),
        noteText = noteText,
        createdAt = createdAt
    )

    // Reading Notes (EPUB / General)
    fun observeNotes(documentId: Long): Flow<List<DocumentNoteEntity>> =
        documentNoteDao.observeForDocument(documentId)

    suspend fun addNote(documentId: Long, sectionIndex: Int, sectionTitle: String, text: String) {
        if (text.isBlank()) return
        documentNoteDao.insert(
            DocumentNoteEntity(
                documentId = documentId,
                sectionIndex = sectionIndex,
                sectionTitle = sectionTitle,
                noteText = text.trim()
            )
        )
    }

    suspend fun deleteNote(noteId: Long) = documentNoteDao.deleteById(noteId)

    /**
     * Removes stale or oversized temporary share/export artifacts from cache/exports/.
     */
    fun cleanupExportCache(
        maxAgeMs: Long = 24L * 60L * 60L * 1000L,
        maxTotalBytes: Long = 50L * 1024L * 1024L
    ) {
        val now = System.currentTimeMillis()
        val entries = exportsDir.listFiles()?.toList() ?: return
        val remaining = mutableListOf<Pair<File, Long>>()
        for (entry in entries) {
            val (size, lastMod) = if (entry.isDirectory) {
                val files = entry.walkTopDown().filter { it.isFile }.toList()
                val totalSize = files.sumOf { it.length() }
                val newestMod = files.maxOfOrNull { it.lastModified() } ?: entry.lastModified()
                totalSize to newestMod
            } else {
                entry.length() to entry.lastModified()
            }
            if (now - lastMod > maxAgeMs) {
                runCatching { entry.deleteRecursively() }
            } else {
                remaining.add(entry to size)
            }
        }
        var totalBytes = remaining.sumOf { it.second }
        if (totalBytes > maxTotalBytes) {
            remaining.sortBy { it.first.lastModified() }
            for ((entry, size) in remaining) {
                if (totalBytes <= maxTotalBytes) break
                if (runCatching { entry.deleteRecursively() }.getOrDefault(false)) {
                    totalBytes -= size
                }
            }
        }
    }

    /**
     * Immediately removes all temporary share/export cache files.
     */
    fun clearExportCacheNow(): Long {
        val entries = exportsDir.listFiles()?.toList() ?: return 0L
        var freedBytes = 0L
        for (entry in entries) {
            val size = if (entry.isDirectory) {
                entry.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            } else {
                entry.length()
            }
            if (runCatching { entry.deleteRecursively() }.getOrDefault(false)) {
                freedBytes += size
            }
        }
        return freedBytes
    }

    // Sharing via FileProvider
    fun prepareShareFile(sourceFile: File, desiredFileName: String): File {
        cleanupExportCache()
        val safeName = desiredFileName.replace(Regex("[/\\\\:*?\"<>|]"), "_").trim().ifBlank { "Metna_Document" }
        val uniqueDir = File(exportsDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val dest = File(uniqueDir, safeName)
        sourceFile.copyTo(dest, overwrite = true)
        return dest
    }

    fun getContentUriForFile(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun buildShareIntent(doc: DocumentEntity): Intent? {
        val src = File(doc.localPath)
        if (!src.exists()) return null
        val shareFile = prepareShareFile(src, doc.fileName)
        val uri = getContentUriForFile(shareFile)
        val fmt = runCatching { DocumentFormat.valueOf(doc.format) }.getOrDefault(DocumentFormat.TXT)
        return Intent(Intent.ACTION_SEND).apply {
            type = fmt.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, doc.title.ifBlank { "Metna" })
            putExtra(Intent.EXTRA_TITLE, doc.fileName.ifBlank { "Metna" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun buildShareFileIntent(file: File, mimeType: String, title: String): Intent {
        val uri = getContentUriForFile(file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title.ifBlank { "Metna" })
            putExtra(Intent.EXTRA_TITLE, file.name.ifBlank { "Metna" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun buildMultiShareIntent(docs: List<DocumentEntity>): Intent? {
        val uris = ArrayList<Uri>()
        for (doc in docs) {
            val src = File(doc.localPath)
            if (src.exists()) {
                val shareFile = prepareShareFile(src, doc.fileName)
                uris.add(getContentUriForFile(shareFile))
            }
        }
        if (uris.isEmpty()) return null
        return Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            putExtra(Intent.EXTRA_SUBJECT, "Metna")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createExportCacheFile(fileName: String): File {
        cleanupExportCache()
        val safeName = fileName.replace(Regex("[/\\\\:*?\"<>|]"), "_").trim().ifBlank { "Metna_Export" }
        val uniqueDir = File(exportsDir, UUID.randomUUID().toString()).apply { mkdirs() }
        return File(uniqueDir, safeName)
    }
}
