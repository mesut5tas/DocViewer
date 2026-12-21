package com.example.ui.editors

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.UserPrefsState
import com.example.data.model.DocumentFormat
import com.example.data.repository.DocumentRepository
import com.example.engine.TxtEngine
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.i18n.LocalAppStrings
import com.example.ui.components.FormatPill
import com.example.ui.components.ReadingModeSelectorStrip
import com.example.ui.components.launchShareChooser
import com.example.ui.theme.ReadingThemeMode
import com.example.ui.viewmodel.EditorViewModel
import com.example.ui.viewmodel.LoadedContent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorHostScreen(
    documentId: Long,
    repository: DocumentRepository,
    prefs: UserPrefsState,
    onBack: () -> Unit,
    onReadingThemeChange: (ReadingThemeMode) -> Unit,
    onPdfInvertChange: (Boolean) -> Unit,
    onDirtyChange: (Boolean) -> Unit = {},
    saveAndSwitchTrigger: Int = 0,
    onSaveCompletedForSwitch: () -> Unit = {}
) {
    val vm: EditorViewModel = viewModel(
        key = "editor_$documentId",
        factory = EditorViewModel.Factory(documentId, repository)
    )
    val doc by vm.document.collectAsStateWithLifecycle()
    val content by vm.content.collectAsStateWithLifecycle()
    val isDirty by vm.isDirty.collectAsStateWithLifecycle()
    val isSaving by vm.isSaving.collectAsStateWithLifecycle()
    val isReadOnly by vm.isReadOnly.collectAsStateWithLifecycle()
    val bannerWarning by vm.bannerWarning.collectAsStateWithLifecycle()
    val exportProgress by vm.exportProgress.collectAsStateWithLifecycle()
    val canUndo by vm.canUndo.collectAsStateWithLifecycle()
    val canRedo by vm.canRedo.collectAsStateWithLifecycle()
    val pdfAnnotations by vm.pdfAnnotations.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()

    val s = LocalAppStrings.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    val fmt = remember(doc?.format) {
        doc?.format?.let { runCatching { DocumentFormat.valueOf(it) }.getOrNull() } ?: DocumentFormat.TXT
    }

    // Export via SAF CreateDocument
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(fmt.mimeType)
    ) { uri ->
        if (uri != null) {
            vm.exportToUri(uri) { ok ->
                scope.launch {
                    snackbarHostState.showSnackbar(if (ok) s.msgExported else s.msgExportFailed)
                }
            }
        }
    }

    val langTag = if (prefs.language == AppLanguage.TR) "tr-TR" else "en-US"
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(isDirty, isReadOnly) {
        onDirtyChange(isDirty && !isReadOnly)
    }

    LaunchedEffect(saveAndSwitchTrigger) {
        if (saveAndSwitchTrigger > 0) {
            vm.save(langTag) { onSaveCompletedForSwitch() }
        }
    }

    DisposableEffect(lifecycleOwner, isDirty, isReadOnly, prefs.autoSaveEnabled, langTag) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP &&
                !isReadOnly && prefs.autoSaveEnabled && isDirty &&
                content !is LoadedContent.Pdf && content !is LoadedContent.Loading && content !is LoadedContent.Error
            ) {
                vm.save(langTag)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Debounced auto-save when enabled and writable
    LaunchedEffect(content, isDirty, isReadOnly, prefs.autoSaveEnabled, langTag) {
        if (!isReadOnly && prefs.autoSaveEnabled && isDirty &&
            content !is LoadedContent.Pdf && content !is LoadedContent.Loading && content !is LoadedContent.Error
        ) {
            delay(2500L)
            vm.save(langTag)
        }
    }

    val handleBack: () -> Unit = {
        if (isDirty) showUnsavedDialog = true else onBack()
    }
    BackHandler(onBack = handleBack)

    val shareCurrent: () -> Unit = {
        val shareAfterSave = {
            val intent = vm.buildShareIntent()
            if (intent == null || !launchShareChooser(context, intent, s.share)) {
                scope.launch { snackbarHostState.showSnackbar(s.msgNoShareApp) }
            }
        }
        if (isDirty) vm.save(langTag) { shareAfterSave() } else shareAfterSave()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                navigationIcon = {
                    IconButton(onClick = handleBack, modifier = Modifier.testTag("editor_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.close)
                    }
                },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = doc?.title ?: s.loadingDocument,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isDirty) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.tertiary)
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FormatPill(format = fmt)
                            Text(
                                text = when {
                                    isReadOnly -> s.readOnlyBadge
                                    isSaving -> "..."
                                    isDirty -> s.unsavedChanges
                                    else -> s.saved
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isReadOnly) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                actions = {
                    if (content !is LoadedContent.Pdf && content !is LoadedContent.Loading && !isReadOnly) {
                        IconButton(
                            onClick = { vm.undo() },
                            enabled = canUndo,
                            modifier = Modifier.testTag("editor_undo")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = s.undo, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = { vm.redo() },
                            enabled = canRedo,
                            modifier = Modifier.testTag("editor_redo")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = s.redo, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = {
                                vm.save(langTag) { ok ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(if (ok) s.msgSaved else s.msgSaveFailed)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("editor_save")
                        ) {
                            Icon(
                                Icons.Rounded.Save,
                                contentDescription = s.save,
                                tint = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = { showThemeSheet = true },
                        modifier = Modifier.testTag("editor_theme_button")
                    ) {
                        Icon(Icons.Rounded.Contrast, contentDescription = s.themeModeTitle)
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.testTag("editor_more")) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Menu")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Share, null) },
                                text = { Text(s.share) },
                                onClick = { showMoreMenu = false; shareCurrent() }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Download, null) },
                                text = { Text(s.exportToDevice) },
                                onClick = {
                                    showMoreMenu = false
                                    doc?.fileName?.let { exportLauncher.launch(it) }
                                }
                            )
                            if (fmt == DocumentFormat.PDF) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, null) },
                                    text = { Text(s.pdfExportAnnotated) },
                                    onClick = {
                                        showMoreMenu = false
                                        vm.exportAnnotatedPdf(
                                            onShareIntent = { launchShareChooser(context, it, s.pdfExportAnnotated) },
                                            onError = { scope.launch { snackbarHostState.showSnackbar(s.msgExportFailed) } }
                                        )
                                    }
                                )
                            }
                            if (fmt == DocumentFormat.CSV) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.TableChart, null) },
                                    text = { Text(s.exportAsXlsx) },
                                    onClick = {
                                        showMoreMenu = false
                                        vm.exportCsvAsXlsx(
                                            onShareIntent = { launchShareChooser(context, it, s.exportAsXlsx) },
                                            onError = { scope.launch { snackbarHostState.showSnackbar(s.msgExportFailed) } }
                                        )
                                    }
                                )
                            }
                            if (fmt == DocumentFormat.MD) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, null) },
                                    text = { Text(s.mdExportPdf) },
                                    onClick = {
                                        showMoreMenu = false
                                        vm.exportMarkdownAsPdf(
                                            onShareIntent = { launchShareChooser(context, it, s.mdExportPdf) },
                                            onError = { scope.launch { snackbarHostState.showSnackbar(s.msgExportFailed) } }
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.TextSnippet, null) },
                                    text = { Text(s.mdExportTxt) },
                                    onClick = {
                                        showMoreMenu = false
                                        vm.exportMarkdownAsTxt(
                                            onShareIntent = { launchShareChooser(context, it, s.mdExportTxt) },
                                            onError = { scope.launch { snackbarHostState.showSnackbar(s.msgExportFailed) } }
                                        )
                                    }
                                )
                            }
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                text = { Text(s.rename) },
                                onClick = { showMoreMenu = false; showRenameDialog = true }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        if (doc?.isFavorite == true) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                        null
                                    )
                                },
                                text = {
                                    Text(if (doc?.isFavorite == true) s.removeFromFavorites else s.addToFavorites)
                                },
                                onClick = { showMoreMenu = false; vm.toggleFavorite() }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            exportProgress?.let { progress ->
                val pct = (progress * 100f).toInt().coerceIn(0, 100)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = s.exportingProgress(pct),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = { vm.cancelExport() },
                            modifier = Modifier.testTag("editor_cancel_export")
                        ) {
                            Text(s.cancel)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            val bannerText = when {
                !bannerWarning.isNullOrBlank() -> localizeEditorMessage(bannerWarning.orEmpty(), s)
                doc?.sourceUri != null && content !is LoadedContent.Loading && content !is LoadedContent.Error -> s.localCopyHint
                else -> null
            }
            if (!bannerText.isNullOrBlank()) {
                val bg = if (isReadOnly) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                }
                val fg = if (isReadOnly) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = bannerText,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
            when (val state = content) {
                is LoadedContent.Loading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(s.loadingDocument, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is LoadedContent.Error -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(s.errorOpeningDocument, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(4.dp))
                        Text(localizeEditorMessage(state.message, s), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { vm.loadDocument() }) { Text(s.retry) }
                    }
                }
                is LoadedContent.Docx -> DocxEditorScreen(
                    document = state.doc,
                    fontSizeSp = prefs.defaultFontSizeSp,
                    onChange = { vm.updateContent(LoadedContent.Docx(it)) }
                )
                is LoadedContent.Xlsx -> XlsxEditorScreen(
                    workbook = state.workbook,
                    onChange = { vm.updateContent(LoadedContent.Xlsx(it)) }
                )
                is LoadedContent.Pptx -> PptxEditorScreen(
                    presentation = state.presentation,
                    initialSlideIndex = doc?.lastPosition ?: 0,
                    onProgress = { idx, total ->
                        vm.updateReadingProgress(idx, if (total > 0) (idx + 1).toFloat() / total else 1f)
                    },
                    onChange = { vm.updateContent(LoadedContent.Pptx(it)) }
                )
                is LoadedContent.Pdf -> doc?.let { entity ->
                    PdfEditorScreen(
                        documentId = entity.id,
                        file = java.io.File(entity.localPath),
                        pageCount = state.pageCount,
                        initialPage = entity.lastPosition,
                        invertInDark = prefs.pdfInvertInDark,
                        annotations = pdfAnnotations,
                        onAddAnnotation = { vm.addPdfAnnotation(it) },
                        onDeleteAnnotation = { vm.deletePdfAnnotation(it) },
                        onClearPage = { vm.clearPdfPage(it) },
                        onPageChanged = { page, total ->
                            vm.updateReadingProgress(page, if (total > 0) (page + 1).toFloat() / total else 1f)
                        },
                        onExportAnnotated = {
                            vm.exportAnnotatedPdf(
                                onShareIntent = { launchShareChooser(context, it, s.pdfExportAnnotated) },
                                onError = { scope.launch { snackbarHostState.showSnackbar(s.msgExportFailed) } }
                            )
                        }
                    )
                }
                is LoadedContent.Epub -> EpubEditorScreen(
                    book = state.book,
                    initialChapter = doc?.lastPosition ?: 0,
                    defaultFontSizeSp = prefs.defaultFontSizeSp,
                    notes = notes,
                    onAddNote = { idx, title, text -> vm.addNote(idx, title, text) },
                    onDeleteNote = { vm.deleteNote(it) },
                    onProgress = { ch, total ->
                        vm.updateReadingProgress(ch, if (total > 0) (ch + 1).toFloat() / total else 1f)
                    },
                    onChange = { vm.updateContent(LoadedContent.Epub(it)) }
                )
                is LoadedContent.Csv -> CsvEditorScreen(
                    document = state.doc,
                    onChange = { vm.updateContent(LoadedContent.Csv(it)) },
                    onExportXlsx = {
                        vm.exportCsvAsXlsx(
                            onShareIntent = { launchShareChooser(context, it, s.exportAsXlsx) },
                            onError = { scope.launch { snackbarHostState.showSnackbar(s.msgExportFailed) } }
                        )
                    }
                )
                is LoadedContent.Txt -> TxtEditorScreen(
                    text = state.text,
                    encoding = state.encoding,
                    defaultFontSizeSp = prefs.defaultFontSizeSp,
                    onChange = { vm.updateContent(LoadedContent.Txt(it, state.encoding)) }
                )
                is LoadedContent.Markdown -> MarkdownEditorScreen(
                    markdown = state.text,
                    defaultFontSizeSp = prefs.defaultFontSizeSp,
                    onChange = { vm.updateContent(LoadedContent.Markdown(it)) },
                    onExportPdf = {
                        vm.exportMarkdownAsPdf(
                            onShareIntent = { launchShareChooser(context, it, s.mdExportPdf) },
                            onError = { scope.launch { snackbarHostState.showSnackbar(s.msgExportFailed) } }
                        )
                    }
                )
            }
            }
        }
    }

    if (showThemeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
                Text(s.themeModeTitle, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(14.dp))
                ReadingModeSelectorStrip(
                    current = prefs.readingTheme,
                    onSelect = onReadingThemeChange
                )
                if (fmt == DocumentFormat.PDF) {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.settingsPdfDarkFilter,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        androidx.compose.material3.Switch(
                            checked = prefs.pdfInvertInDark,
                            onCheckedChange = onPdfInvertChange
                        )
                    }
                }
            }
        }
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text(s.unsavedChangesTitle) },
            text = { Text(s.unsavedChangesBody) },
            confirmButton = {
                Button(onClick = {
                    showUnsavedDialog = false
                    vm.save(langTag) { onBack() }
                }) { Text(s.saveAndLeave) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showUnsavedDialog = false; onBack() }) { Text(s.discard) }
                    TextButton(onClick = { showUnsavedDialog = false }) { Text(s.stay) }
                }
            }
        )
    }

    if (showRenameDialog && doc != null) {
        var newName by remember(doc?.title) { mutableStateOf(doc?.title.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(s.renameTitle) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(s.newNameHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        vm.rename(newName) {
                            scope.launch { snackbarHostState.showSnackbar(s.msgRenamed) }
                        }
                        showRenameDialog = false
                    }
                ) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(s.cancel) }
            }
        )
    }
}

private fun localizeEditorMessage(raw: String, s: AppStrings): String {
    val isTr = s.language == AppLanguage.TR
    return when {
        raw == TxtEngine.ERROR_FILE_TOO_LARGE -> s.fileTooLargeError
        raw == "LARGE_TEXT_WARNING" -> s.largeTextWarning
        raw.contains("Legacy binary", ignoreCase = true) || raw.contains("old binary", ignoreCase = true) -> {
            if (isTr) {
                "Eski ikili Office biçimi (.doc/.xls/.ppt) salt okunur olarak açıldı. Düzenleme için modern .docx/.xlsx/.pptx biçimini kullanın."
            } else {
                raw
            }
        }
        raw.contains("password-protected", ignoreCase = true) -> {
            if (isTr) "Bu PDF şifre korumalı veya şifrelenmiş." else raw
        }
        raw.contains("not a valid", ignoreCase = true) && isTr -> {
            "Dosya geçerli veya desteklenen bir belge biçiminde değil."
        }
        raw.contains("no readable pages", ignoreCase = true) && isTr -> {
            "PDF dosyasında okunabilir sayfa bulunamadı."
        }
        else -> raw
    }
}
