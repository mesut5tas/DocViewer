package com.example.ui.viewmodel

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DocumentEntity
import com.example.data.local.DocumentNoteEntity
import com.example.data.model.CsvDocument
import com.example.data.model.DocxBlock
import com.example.data.model.DocxDocument
import com.example.data.model.DocumentFormat
import com.example.data.model.EpubBook
import com.example.data.model.PdfAnnotationModel
import com.example.data.model.PptxPresentation
import com.example.data.model.XlsxWorkbook
import com.example.data.repository.DocumentRepository
import com.example.engine.CsvEngine
import com.example.engine.DocxEngine
import com.example.engine.EngineReadResult
import com.example.engine.EpubEngine
import com.example.engine.MarkdownEngine
import com.example.engine.PdfEngine
import com.example.engine.PptxEngine
import com.example.engine.TxtEngine
import com.example.engine.XlsxEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

sealed class LoadedContent {
    data object Loading : LoadedContent()
    data class Error(val message: String) : LoadedContent()
    data class Docx(val doc: DocxDocument) : LoadedContent()
    data class Xlsx(val workbook: XlsxWorkbook) : LoadedContent()
    data class Pptx(val presentation: PptxPresentation) : LoadedContent()
    data class Pdf(val pageCount: Int) : LoadedContent()
    data class Epub(val book: EpubBook) : LoadedContent()
    data class Csv(val doc: CsvDocument) : LoadedContent()
    data class Txt(val text: String, val encoding: String) : LoadedContent()
    data class Markdown(val text: String) : LoadedContent()
}

private data class UndoEntry(
    val content: LoadedContent,
    val approxBytes: Long
)

class EditorViewModel(
    private val documentId: Long,
    private val repository: DocumentRepository
) : ViewModel() {

    private companion object {
        const val UNDO_COALESCE_MS = 400L
        const val MAX_UNDO_ENTRIES = 40
        const val MAX_UNDO_BYTES = 8L * 1024L * 1024L // 8 MB rough budget
    }

    private val _document = MutableStateFlow<DocumentEntity?>(null)
    val document: StateFlow<DocumentEntity?> = _document.asStateFlow()

    private val _content = MutableStateFlow<LoadedContent>(LoadedContent.Loading)
    val content: StateFlow<LoadedContent> = _content.asStateFlow()

    private val _isDirty = MutableStateFlow(false)
    val isDirty: StateFlow<Boolean> = _isDirty.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _isReadOnly = MutableStateFlow(false)
    val isReadOnly: StateFlow<Boolean> = _isReadOnly.asStateFlow()

    private val _bannerWarning = MutableStateFlow<String?>(null)
    val bannerWarning: StateFlow<String?> = _bannerWarning.asStateFlow()

    private val _exportProgress = MutableStateFlow<Float?>(null)
    val exportProgress: StateFlow<Float?> = _exportProgress.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val saveMutex = Mutex()
    private val saveRevision = AtomicLong(0L)
    private var exportJob: Job? = null

    private val undoStack = ArrayDeque<UndoEntry>()
    private val redoStack = ArrayDeque<UndoEntry>()
    private var undoTotalBytes = 0L
    private var lastUndoPushMs = 0L

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    val pdfAnnotations: StateFlow<List<PdfAnnotationModel>> =
        repository.observePdfAnnotations(documentId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<DocumentNoteEntity>> =
        repository.observeNotes(documentId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        loadDocument()
    }

    private data class LoadOutcome(
        val content: LoadedContent,
        val readOnly: Boolean = false,
        val warning: String? = null
    )

    fun loadDocument() {
        viewModelScope.launch {
            _content.value = LoadedContent.Loading
            _isReadOnly.value = false
            _bannerWarning.value = null
            val entity = repository.getDocument(documentId)
            if (entity == null) {
                _content.value = LoadedContent.Error("Document not found")
                return@launch
            }
            _document.value = entity
            val file = File(entity.localPath)
            if (!file.exists()) {
                _content.value = LoadedContent.Error("File missing on device")
                return@launch
            }
            val fmt = runCatching { DocumentFormat.valueOf(entity.format) }.getOrDefault(DocumentFormat.TXT)
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    when (fmt) {
                        DocumentFormat.DOCX -> mapResult(DocxEngine.readResult(file)) { LoadedContent.Docx(it) }
                        DocumentFormat.XLSX -> mapResult(XlsxEngine.readResult(file)) { LoadedContent.Xlsx(it) }
                        DocumentFormat.PPTX -> mapResult(PptxEngine.readResult(file)) { LoadedContent.Pptx(it) }
                        DocumentFormat.PDF -> mapResult(PdfEngine.readPageCountResult(file)) { LoadedContent.Pdf(it) }
                        DocumentFormat.EPUB -> mapResult(EpubEngine.readResult(file)) { LoadedContent.Epub(it) }
                        DocumentFormat.CSV -> LoadOutcome(LoadedContent.Csv(CsvEngine.read(file)))
                        DocumentFormat.TXT -> {
                            val (t, enc) = TxtEngine.readWithEncoding(file)
                            val warn = if (file.length() > 512 * 1024) "LARGE_TEXT_WARNING" else null
                            LoadOutcome(LoadedContent.Txt(t, enc), warning = warn)
                        }
                        DocumentFormat.MD -> {
                            val (t, _) = TxtEngine.readWithEncoding(file)
                            LoadOutcome(LoadedContent.Markdown(t))
                        }
                    }
                }.getOrElse { ex ->
                    LoadOutcome(LoadedContent.Error(ex.message ?: "Read error"))
                }
            }
            undoStack.clear()
            redoStack.clear()
            undoTotalBytes = 0L
            lastUndoPushMs = 0L
            saveRevision.set(0L)
            updateHistoryFlags()
            _isDirty.value = false
            _isReadOnly.value = outcome.readOnly
            _bannerWarning.value = outcome.warning
            _content.value = outcome.content
            repository.updateReadingProgress(entity.id, entity.lastPosition, entity.progressPercent)
        }
    }

    private fun <T> mapResult(res: EngineReadResult<T>, transform: (T) -> LoadedContent): LoadOutcome =
        when (res) {
            is EngineReadResult.Editable -> LoadOutcome(transform(res.data), readOnly = false, warning = res.warning)
            is EngineReadResult.ReadOnly -> LoadOutcome(transform(res.data), readOnly = true, warning = res.reason)
            is EngineReadResult.Failed -> LoadOutcome(LoadedContent.Error(res.reason), readOnly = true, warning = null)
        }

    private fun updateHistoryFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    private fun estimateBytes(state: LoadedContent): Long = when (state) {
        is LoadedContent.Txt -> state.text.length.toLong() * 2L
        is LoadedContent.Markdown -> state.text.length.toLong() * 2L
        is LoadedContent.Docx -> state.doc.blocks.sumOf { b ->
            when (b) {
                is DocxBlock.Paragraph -> b.text.length.toLong() * 2L + 64L
                is DocxBlock.Table -> b.rows.sumOf { r -> r.sumOf { it.length.toLong() * 2L + 16L } }
            }
        }
        is LoadedContent.Xlsx -> state.workbook.sheets.sumOf { s ->
            s.cells.values.sumOf { it.raw.length.toLong() * 2L + 32L }
        }
        is LoadedContent.Pptx -> state.presentation.slides.sumOf { sl ->
            (sl.title.length + sl.notes.length + sl.bullets.sumOf { it.length }).toLong() * 2L + 64L
        }
        is LoadedContent.Epub -> state.book.chapters.sumOf { ch ->
            (ch.title.length + ch.text.length).toLong() * 2L + 64L
        }
        is LoadedContent.Csv -> state.doc.rows.sumOf { r -> r.sumOf { it.length.toLong() * 2L + 16L } }
        is LoadedContent.Pdf, LoadedContent.Loading, is LoadedContent.Error -> 0L
    }.coerceAtLeast(16L)

    fun updateContent(newContent: LoadedContent, recordUndo: Boolean = true) {
        if (_isReadOnly.value) return
        val current = _content.value
        if (current is LoadedContent.Loading || current is LoadedContent.Error) return
        if (recordUndo && current != newContent) {
            val now = System.currentTimeMillis()
            val shouldCoalesce = undoStack.isNotEmpty() &&
                (now - lastUndoPushMs) < UNDO_COALESCE_MS &&
                undoStack.last().content::class == current::class
            if (!shouldCoalesce) {
                val est = estimateBytes(current)
                if (est <= MAX_UNDO_BYTES / 2) {
                    undoStack.addLast(UndoEntry(current, est))
                    undoTotalBytes += est
                    while (undoStack.size > MAX_UNDO_ENTRIES || undoTotalBytes > MAX_UNDO_BYTES) {
                        val dropped = undoStack.removeFirstOrNull() ?: break
                        undoTotalBytes -= dropped.approxBytes
                    }
                    lastUndoPushMs = now
                }
            }
            redoStack.clear()
            updateHistoryFlags()
        }
        _content.value = newContent
        saveRevision.incrementAndGet()
        _isDirty.value = true
    }

    fun undo() {
        if (_isReadOnly.value || undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        undoTotalBytes = (undoTotalBytes - prev.approxBytes).coerceAtLeast(0L)
        val cur = _content.value
        redoStack.addLast(UndoEntry(cur, estimateBytes(cur)))
        _content.value = prev.content
        lastUndoPushMs = 0L
        saveRevision.incrementAndGet()
        _isDirty.value = true
        updateHistoryFlags()
    }

    fun redo() {
        if (_isReadOnly.value || redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        val cur = _content.value
        val curEst = estimateBytes(cur)
        undoStack.addLast(UndoEntry(cur, curEst))
        undoTotalBytes += curEst
        _content.value = next.content
        lastUndoPushMs = 0L
        saveRevision.incrementAndGet()
        _isDirty.value = true
        updateHistoryFlags()
    }

    fun save(langTag: String = "tr-TR", onDone: ((Boolean) -> Unit)? = null) {
        val doc = _document.value ?: run { onDone?.invoke(false); return }
        if (_isReadOnly.value) {
            onDone?.invoke(false)
            return
        }
        val initialState = _content.value
        if (initialState is LoadedContent.Loading || initialState is LoadedContent.Error || initialState is LoadedContent.Pdf) {
            _isDirty.value = false
            onDone?.invoke(true)
            return
        }
        viewModelScope.launch {
            val ok = saveMutex.withLock {
                if (_isReadOnly.value) return@withLock false
                val revAtStart = saveRevision.get()
                val snapshot = _content.value
                if (snapshot is LoadedContent.Loading || snapshot is LoadedContent.Error || snapshot is LoadedContent.Pdf) {
                    return@withLock true
                }
                _isSaving.value = true
                val file = File(doc.localPath)
                val wrote = withContext(Dispatchers.IO) {
                    runCatching {
                        when (snapshot) {
                            is LoadedContent.Docx -> DocxEngine.write(file, snapshot.doc)
                            is LoadedContent.Xlsx -> XlsxEngine.write(file, snapshot.workbook)
                            is LoadedContent.Pptx -> PptxEngine.write(file, snapshot.presentation, langTag)
                            is LoadedContent.Epub -> EpubEngine.write(file, snapshot.book)
                            is LoadedContent.Csv -> CsvEngine.write(file, snapshot.doc)
                            is LoadedContent.Txt -> TxtEngine.write(file, snapshot.text)
                            is LoadedContent.Markdown -> TxtEngine.write(file, snapshot.text)
                            is LoadedContent.Loading, is LoadedContent.Error, is LoadedContent.Pdf -> {}
                        }
                        true
                    }.getOrDefault(false)
                }
                if (wrote) {
                    repository.updateFileStats(doc.id, file)
                    _document.value = repository.getDocument(doc.id)
                    // Only clear dirty flag if no newer edits happened during the disk write
                    if (saveRevision.get() == revAtStart) {
                        _isDirty.value = false
                    }
                }
                _isSaving.value = false
                wrote
            }
            onDone?.invoke(ok)
        }
    }

    fun updateReadingProgress(position: Int, progress: Float) {
        val doc = _document.value ?: return
        viewModelScope.launch {
            repository.updateReadingProgress(doc.id, position, progress)
        }
    }

    fun toggleFavorite() {
        val doc = _document.value ?: return
        viewModelScope.launch {
            val next = !doc.isFavorite
            repository.setFavorite(doc.id, next)
            _document.value = doc.copy(isFavorite = next)
        }
    }

    fun rename(newTitle: String, onDone: (() -> Unit)? = null) {
        val doc = _document.value ?: return
        viewModelScope.launch {
            repository.renameDocument(doc, newTitle)
            _document.value = repository.getDocument(doc.id)
            onDone?.invoke()
        }
    }

    fun exportToUri(targetUri: Uri, onDone: (Boolean) -> Unit) {
        val doc = _document.value ?: run { onDone(false); return }
        if (_isReadOnly.value || _content.value is LoadedContent.Pdf) {
            viewModelScope.launch {
                val ok = repository.exportToUri(File(doc.localPath), targetUri)
                onDone(ok)
            }
            return
        }
        save {
            viewModelScope.launch {
                val ok = repository.exportToUri(File(doc.localPath), targetUri)
                onDone(ok)
            }
        }
    }

    fun exportCsvAsXlsx(onShareIntent: (Intent) -> Unit, onError: () -> Unit) {
        val doc = _document.value ?: return
        val csv = (_content.value as? LoadedContent.Csv)?.doc ?: return
        viewModelScope.launch {
            val outFile = repository.createExportCacheFile("${doc.title}.xlsx")
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val wb = CsvEngine.toXlsxWorkbook(csv, doc.title)
                    XlsxEngine.write(outFile, wb)
                    true
                }.getOrDefault(false)
            }
            if (ok) {
                onShareIntent(repository.buildShareFileIntent(outFile, DocumentFormat.XLSX.mimeType, doc.title))
            } else onError()
        }
    }

    fun exportMarkdownAsPdf(onShareIntent: (Intent) -> Unit, onError: () -> Unit) {
        val doc = _document.value ?: return
        val md = (_content.value as? LoadedContent.Markdown)?.text ?: return
        viewModelScope.launch {
            val outFile = repository.createExportCacheFile("${doc.title}.pdf")
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    PdfEngine.createTextPdf(outFile, doc.title, MarkdownEngine.toPlainText(md))
                    true
                }.getOrDefault(false)
            }
            if (ok) {
                onShareIntent(repository.buildShareFileIntent(outFile, DocumentFormat.PDF.mimeType, doc.title))
            } else onError()
        }
    }

    fun exportMarkdownAsTxt(onShareIntent: (Intent) -> Unit, onError: () -> Unit) {
        val doc = _document.value ?: return
        val md = (_content.value as? LoadedContent.Markdown)?.text ?: return
        viewModelScope.launch {
            val outFile = repository.createExportCacheFile("${doc.title}.txt")
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    TxtEngine.write(outFile, MarkdownEngine.toPlainText(md))
                    true
                }.getOrDefault(false)
            }
            if (ok) {
                onShareIntent(repository.buildShareFileIntent(outFile, DocumentFormat.TXT.mimeType, doc.title))
            } else onError()
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _exportProgress.value = null
        _isSaving.value = false
    }

    fun exportAnnotatedPdf(onShareIntent: (Intent) -> Unit, onError: () -> Unit) {
        val doc = _document.value ?: return
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _isSaving.value = true
            _exportProgress.value = 0f
            try {
                val outFile = repository.createExportCacheFile("${doc.title}_annotated.pdf")
                val anns = repository.getPdfAnnotations(doc.id)
                val ok = PdfEngine.exportAnnotatedPdf(
                    sourceFile = File(doc.localPath),
                    outputFile = outFile,
                    annotations = anns,
                    onProgress = { cur, total ->
                        _exportProgress.value = if (total > 0) cur.toFloat() / total.toFloat() else 1f
                    }
                )
                if (ok) {
                    onShareIntent(repository.buildShareFileIntent(outFile, DocumentFormat.PDF.mimeType, doc.title))
                } else onError()
            } catch (_: CancellationException) {
                // User cancelled export
            } finally {
                _exportProgress.value = null
                _isSaving.value = false
                exportJob = null
            }
        }
    }

    fun addPdfAnnotation(model: PdfAnnotationModel) {
        viewModelScope.launch { repository.addPdfAnnotation(model) }
    }

    fun deletePdfAnnotation(id: Long) {
        viewModelScope.launch { repository.deletePdfAnnotation(id) }
    }

    fun clearPdfPage(pageIndex: Int) {
        viewModelScope.launch { repository.clearPdfPageAnnotations(documentId, pageIndex) }
    }

    fun addNote(sectionIndex: Int, sectionTitle: String, text: String) {
        viewModelScope.launch { repository.addNote(documentId, sectionIndex, sectionTitle, text) }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch { repository.deleteNote(noteId) }
    }

    fun buildShareIntent(): Intent? = _document.value?.let { repository.buildShareIntent(it) }

    class Factory(
        private val documentId: Long,
        private val repository: DocumentRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            EditorViewModel(documentId, repository) as T
    }
}
