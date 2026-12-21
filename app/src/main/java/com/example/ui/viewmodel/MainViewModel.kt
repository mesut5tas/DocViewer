package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.DocumentEntity
import com.example.data.local.FolioDatabase
import com.example.data.local.FolderEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserPrefsState
import com.example.data.model.DocumentFormat
import com.example.data.model.SortOrder
import com.example.data.repository.DocumentRepository
import com.example.i18n.AppLanguage
import com.example.i18n.stringsFor
import com.example.ui.theme.ReadingThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

data class LibraryUiState(
    val documents: List<DocumentEntity> = emptyList(),
    val allDocuments: List<DocumentEntity> = emptyList(),
    val recentDocuments: List<DocumentEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedFormat: DocumentFormat? = null,
    val favoritesOnly: Boolean = false,
    val selectedFolderId: Long? = null,
    val prefs: UserPrefsState = UserPrefsState(),
    val selectedDocIds: Set<Long> = emptySet(),
    val isBusy: Boolean = false
) {
    val totalStorageBytes: Long get() = allDocuments.sumOf { it.sizeBytes }
    val continueReadingDoc: DocumentEntity? get() = recentDocuments.firstOrNull()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = FolioDatabase.getInstance(application)
    val prefsRepo = UserPreferencesRepository(application)
    val repository = DocumentRepository(
        context = application,
        documentDao = db.documentDao(),
        folderDao = db.folderDao(),
        pdfAnnotationDao = db.pdfAnnotationDao(),
        documentNoteDao = db.documentNoteDao()
    )

    private val searchQuery = MutableStateFlow("")
    private val selectedFormat = MutableStateFlow<DocumentFormat?>(null)
    private val favoritesOnly = MutableStateFlow(false)
    private val selectedFolderId = MutableStateFlow<Long?>(null)
    private val selectedDocIds = MutableStateFlow<Set<Long>>(emptySet())
    private val isBusy = MutableStateFlow(false)

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    private val _openDocumentEvent = MutableSharedFlow<Long>(extraBufferCapacity = 4)
    val openDocumentEvent = _openDocumentEvent.asSharedFlow()

    val prefsState: StateFlow<UserPrefsState> = prefsRepo.prefsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserPrefsState()
    )

    private val filterState = combine(
        searchQuery,
        selectedFormat,
        favoritesOnly,
        selectedFolderId,
        selectedDocIds
    ) { query, fmt, fav, folderId, selected ->
        FilterSnapshot(query, fmt, fav, folderId, selected)
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.allDocuments,
        repository.recentDocuments,
        repository.allFolders,
        prefsRepo.prefsFlow,
        combine(filterState, isBusy) { f, b -> f to b }
    ) { docs, recent, folders, prefs, (filter, busy) ->
        val locale = if (prefs.language == AppLanguage.TR) Locale("tr", "TR") else Locale.ENGLISH
        val filtered = docs.filter { doc ->
            val fmtMatch = filter.format == null || doc.format == filter.format.name
            val favMatch = !filter.favoritesOnly || doc.isFavorite
            val folderMatch = filter.folderId == null || doc.folderId == filter.folderId
            val q = filter.query.trim().lowercase(locale)
            val queryMatch = q.isEmpty() ||
                doc.title.lowercase(locale).contains(q) ||
                doc.fileName.lowercase(locale).contains(q) ||
                doc.tags.lowercase(locale).contains(q) ||
                doc.format.lowercase(locale).contains(q)
            fmtMatch && favMatch && folderMatch && queryMatch
        }.let { list ->
            when (prefs.sortOrder) {
                SortOrder.NEWEST -> list.sortedByDescending { it.modifiedAt }
                SortOrder.NAME -> list.sortedBy { it.title.lowercase(locale) }
                SortOrder.SIZE -> list.sortedByDescending { it.sizeBytes }
                SortOrder.FORMAT -> list.sortedWith(compareBy({ it.format }, { it.title.lowercase(locale) }))
            }
        }
        LibraryUiState(
            documents = filtered,
            allDocuments = docs,
            recentDocuments = recent,
            folders = folders,
            searchQuery = filter.query,
            selectedFormat = filter.format,
            favoritesOnly = filter.favoritesOnly,
            selectedFolderId = filter.folderId,
            prefs = prefs,
            selectedDocIds = filter.selectedIds,
            isBusy = busy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    init {
        viewModelScope.launch {
            val prefs = prefsRepo.prefsFlow.first()
            if (!prefs.hasSeededSamples && db.documentDao().count() == 0) {
                repository.seedSamples()
                prefsRepo.markSamplesSeeded()
            }
        }
    }

    private fun currentStrings() = stringsFor(prefsState.value.language)

    fun setSearchQuery(query: String) { searchQuery.value = query }
    fun setFormatFilter(format: DocumentFormat?) {
        selectedFormat.value = format
        if (format != null) favoritesOnly.value = false
    }
    fun toggleFavoritesFilter() {
        favoritesOnly.value = !favoritesOnly.value
        if (favoritesOnly.value) selectedFormat.value = null
    }
    fun setSelectedFolder(folderId: Long?) { selectedFolderId.value = folderId }

    fun toggleDocSelection(docId: Long) {
        val current = selectedDocIds.value
        selectedDocIds.value = if (docId in current) current - docId else current + docId
    }

    fun clearSelection() { selectedDocIds.value = emptySet() }
    fun selectAllVisible() {
        selectedDocIds.value = uiState.value.documents.map { it.id }.toSet()
    }

    // Preferences
    fun setLanguage(lang: AppLanguage) { viewModelScope.launch { prefsRepo.setLanguage(lang) } }
    fun setReadingTheme(mode: ReadingThemeMode) { viewModelScope.launch { prefsRepo.setReadingTheme(mode) } }
    fun setPdfInvertInDark(enabled: Boolean) { viewModelScope.launch { prefsRepo.setPdfInvertInDark(enabled) } }
    fun setDefaultFontSizeSp(size: Float) { viewModelScope.launch { prefsRepo.setDefaultFontSizeSp(size) } }
    fun setGridView(grid: Boolean) { viewModelScope.launch { prefsRepo.setLibraryGridView(grid) } }
    fun setSortOrder(order: SortOrder) { viewModelScope.launch { prefsRepo.setSortOrder(order) } }
    fun setAutoSave(enabled: Boolean) { viewModelScope.launch { prefsRepo.setAutoSaveEnabled(enabled) } }

    // Documents
    fun createDocument(title: String, format: DocumentFormat, folderId: Long? = null) {
        viewModelScope.launch {
            isBusy.value = true
            runCatching {
                repository.createNewDocument(
                    rawTitle = title,
                    format = format,
                    folderId = folderId,
                    isTurkish = prefsState.value.language == AppLanguage.TR
                )
            }.onSuccess { entity ->
                _openDocumentEvent.emit(entity.id)
            }.onFailure {
                _toastEvents.emit(currentStrings().msgSaveFailed)
            }
            isBusy.value = false
        }
    }

    fun importDocuments(uris: List<Uri>, folderId: Long? = null, openIfSingle: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            isBusy.value = true
            var count = 0
            var lastId: Long? = null
            for (uri in uris) {
                val imported = repository.importFromUri(uri, folderId)
                if (imported != null) {
                    count++
                    lastId = imported.id
                }
            }
            val s = currentStrings()
            if (count > 0) {
                _toastEvents.emit(s.msgImported(count))
                if (openIfSingle && count == 1 && lastId != null) {
                    _openDocumentEvent.emit(lastId)
                }
            } else {
                _toastEvents.emit(s.msgImportFailed)
            }
            isBusy.value = false
        }
    }

    fun duplicateDocument(doc: DocumentEntity) {
        viewModelScope.launch {
            val copy = repository.duplicateDocument(doc)
            _toastEvents.emit(if (copy != null) currentStrings().msgDuplicated else currentStrings().msgSaveFailed)
        }
    }

    fun deleteDocument(doc: DocumentEntity) {
        viewModelScope.launch {
            repository.deleteDocument(doc)
            selectedDocIds.value = selectedDocIds.value - doc.id
            _toastEvents.emit(currentStrings().msgDeleted)
        }
    }

    fun renameDocument(doc: DocumentEntity, newTitle: String) {
        viewModelScope.launch {
            repository.renameDocument(doc, newTitle)
            _toastEvents.emit(currentStrings().msgRenamed)
        }
    }

    fun toggleFavorite(doc: DocumentEntity) {
        viewModelScope.launch { repository.setFavorite(doc.id, !doc.isFavorite) }
    }

    fun moveToFolder(doc: DocumentEntity, folderId: Long?) {
        viewModelScope.launch {
            repository.moveToFolder(doc.id, folderId)
            _toastEvents.emit(currentStrings().msgMoved)
        }
    }

    fun createFolder(name: String, colorHex: Long) {
        viewModelScope.launch { repository.createFolder(name, colorHex) }
    }

    fun updateFolder(folder: FolderEntity, name: String, colorHex: Long) {
        viewModelScope.launch { repository.updateFolder(folder, name, colorHex) }
    }

    fun deleteFolder(folder: FolderEntity) {
        viewModelScope.launch {
            if (selectedFolderId.value == folder.id) selectedFolderId.value = null
            repository.deleteFolder(folder)
        }
    }

    fun clearExportCache() {
        viewModelScope.launch {
            repository.clearExportCacheNow()
            _toastEvents.emit(currentStrings().cacheCleared)
        }
    }

    fun restoreSampleDocuments() {
        viewModelScope.launch {
            isBusy.value = true
            repository.seedSamples()
            isBusy.value = false
            _toastEvents.emit(currentStrings().samplesRestored)
        }
    }

    fun buildShareIntent(doc: DocumentEntity): Intent? = repository.buildShareIntent(doc)

    fun buildSelectedShareIntent(): Intent? {
        val ids = selectedDocIds.value
        val docs = uiState.value.allDocuments.filter { it.id in ids }
        return repository.buildMultiShareIntent(docs)
    }

    fun exportDocumentToUri(doc: DocumentEntity, targetUri: Uri) {
        viewModelScope.launch {
            val ok = repository.exportToUri(java.io.File(doc.localPath), targetUri)
            _toastEvents.emit(if (ok) currentStrings().msgExported else currentStrings().msgExportFailed)
        }
    }

    private data class FilterSnapshot(
        val query: String,
        val format: DocumentFormat?,
        val favoritesOnly: Boolean,
        val folderId: Long?,
        val selectedIds: Set<Long>
    )
}
