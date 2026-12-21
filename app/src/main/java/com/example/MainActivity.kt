package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentFormat
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.components.DocumentActionsSheet
import com.example.ui.components.launchShareChooser
import com.example.ui.editors.EditorHostScreen
import com.example.ui.screens.CreateDocumentSheet
import com.example.ui.screens.FoldersScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.RecentScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.FolioDeskTheme
import com.example.ui.theme.ReadingThemeMode
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
            val prefs = uiState.prefs
            val strings = remember(prefs.language) { stringsFor(prefs.language) }

            FolioDeskTheme(readingMode = prefs.readingTheme) {
                CompositionLocalProvider(LocalAppStrings provides strings) {
                    FolioDeskApp(
                        mainViewModel = mainViewModel,
                        uiState = uiState
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri: Uri? = intent.data
            if (uri != null) {
                mainViewModel.importDocuments(listOf(uri), openIfSingle = true)
            }
        }
    }
}

@Composable
private fun FolioDeskApp(
    mainViewModel: MainViewModel,
    uiState: com.example.ui.viewmodel.LibraryUiState
) {
    val s = LocalAppStrings.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0=Library, 1=Recent, 2=Folders, 3=Settings
    var openDocumentId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editorIsDirty by remember { mutableStateOf(false) }
    var pendingSwitchDocId by remember { mutableStateOf<Long?>(null) }
    var saveAndSwitchTrigger by remember { mutableIntStateOf(0) }

    var showCreateSheet by remember { mutableStateOf(false) }
    var actionDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var renameDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var deleteDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var moveDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var pendingExportDoc by remember { mutableStateOf<DocumentEntity?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            mainViewModel.importDocuments(uris, openIfSingle = uris.size == 1)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val doc = pendingExportDoc
        pendingExportDoc = null
        if (uri != null && doc != null) {
            mainViewModel.exportDocumentToUri(doc, uri)
        }
    }

    LaunchedEffect(Unit) {
        mainViewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        mainViewModel.openDocumentEvent.collect { docId ->
            if (openDocumentId != null && openDocumentId != docId && editorIsDirty) {
                pendingSwitchDocId = docId
            } else {
                openDocumentId = docId
            }
        }
    }

    Crossfade(targetState = openDocumentId, label = "root_nav") { docId ->
        if (docId != null) {
            EditorHostScreen(
                documentId = docId,
                repository = mainViewModel.repository,
                prefs = uiState.prefs,
                onBack = {
                    editorIsDirty = false
                    openDocumentId = null
                },
                onReadingThemeChange = { mainViewModel.setReadingTheme(it) },
                onPdfInvertChange = { mainViewModel.setPdfInvertInDark(it) },
                onDirtyChange = { editorIsDirty = it },
                saveAndSwitchTrigger = saveAndSwitchTrigger,
                onSaveCompletedForSwitch = {
                    pendingSwitchDocId?.let { nextId ->
                        openDocumentId = nextId
                    }
                    pendingSwitchDocId = null
                    editorIsDirty = false
                    saveAndSwitchTrigger = 0
                }
            )
        } else {
            val navItems = listOf(
                Triple(s.navLibrary, Icons.AutoMirrored.Rounded.LibraryBooks, Icons.AutoMirrored.Outlined.LibraryBooks),
                Triple(s.navRecent, Icons.Rounded.History, Icons.Outlined.History),
                Triple(s.navFolders, Icons.Rounded.Folder, Icons.Outlined.Folder),
                Triple(s.navSettings, Icons.Rounded.Settings, Icons.Outlined.Settings)
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                val useRail = maxWidth >= 600.dp

                val contentBody: @Composable (Modifier) -> Unit = { mod ->
                    when (activeTab) {
                        0 -> LibraryScreen(
                            state = uiState,
                            onOpenDocument = { openDocumentId = it.id },
                            onSearchChange = { mainViewModel.setSearchQuery(it) },
                            onFormatFilter = { mainViewModel.setFormatFilter(it) },
                            onToggleFavorites = { mainViewModel.toggleFavoritesFilter() },
                            onToggleGrid = { mainViewModel.setGridView(!uiState.prefs.libraryGridView) },
                            onSortChange = { mainViewModel.setSortOrder(it) },
                            onCycleReadingTheme = {
                                val next = when (uiState.prefs.readingTheme) {
                                    ReadingThemeMode.LIGHT -> ReadingThemeMode.SEPIA
                                    ReadingThemeMode.SEPIA -> ReadingThemeMode.DARK
                                    ReadingThemeMode.DARK -> ReadingThemeMode.AMOLED
                                    ReadingThemeMode.AMOLED -> ReadingThemeMode.LIGHT
                                }
                                mainViewModel.setReadingTheme(next)
                            },
                            onFavoriteToggle = { mainViewModel.toggleFavorite(it) },
                            onMoreClick = { actionDoc = it },
                            onToggleSelect = { mainViewModel.toggleDocSelection(it) },
                            onClearSelection = { mainViewModel.clearSelection() },
                            onShareSelected = {
                                val intent = mainViewModel.buildSelectedShareIntent()
                                if (intent == null || !launchShareChooser(context, intent, s.multiShareTitle)) {
                                    scope.launch { snackbarHostState.showSnackbar(s.msgNoShareApp) }
                                } else {
                                    mainViewModel.clearSelection()
                                }
                            },
                            onOpenCreateSheet = { showCreateSheet = true },
                            onImportClick = { importLauncher.launch(DocumentFormat.supportedMimeTypes) },
                            modifier = mod
                        )
                        1 -> RecentScreen(
                            state = uiState,
                            onOpenDocument = { openDocumentId = it.id },
                            onFavoriteToggle = { mainViewModel.toggleFavorite(it) },
                            onMoreClick = { actionDoc = it },
                            modifier = mod
                        )
                        2 -> FoldersScreen(
                            state = uiState,
                            onCreateFolder = { name, color -> mainViewModel.createFolder(name, color) },
                            onUpdateFolder = { folder, name, color -> mainViewModel.updateFolder(folder, name, color) },
                            onDeleteFolder = { mainViewModel.deleteFolder(it) },
                            onOpenDocument = { openDocumentId = it.id },
                            onFavoriteToggle = { mainViewModel.toggleFavorite(it) },
                            onMoreClick = { actionDoc = it },
                            modifier = mod
                        )
                        else -> SettingsScreen(
                            state = uiState,
                            onLanguageChange = { mainViewModel.setLanguage(it) },
                            onReadingThemeChange = { mainViewModel.setReadingTheme(it) },
                            onPdfInvertChange = { mainViewModel.setPdfInvertInDark(it) },
                            onFontSizeChange = { mainViewModel.setDefaultFontSizeSp(it) },
                            onAutoSaveChange = { mainViewModel.setAutoSave(it) },
                            onRestoreSamples = { mainViewModel.restoreSampleDocuments() },
                            onClearCache = { mainViewModel.clearExportCache() },
                            modifier = mod
                        )
                    }
                }

                if (useRail) {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        containerColor = MaterialTheme.colorScheme.background,
                        floatingActionButton = {
                            if (activeTab == 0 || activeTab == 2) {
                                FloatingActionButton(
                                    onClick = { showCreateSheet = true },
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.testTag("fab_create_doc")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = s.createNew)
                                }
                            }
                        }
                    ) { padding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                        ) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                navItems.forEachIndexed { idx, (label, filled, outlined) ->
                                    NavigationRailItem(
                                        selected = activeTab == idx,
                                        onClick = { activeTab = idx },
                                        icon = { Icon(if (activeTab == idx) filled else outlined, contentDescription = label) },
                                        label = { Text(label, maxLines = 1) }
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                contentBody(Modifier.fillMaxSize())
                                if (uiState.isBusy) {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.TopCenter)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        floatingActionButton = {
                            if (activeTab == 0 || activeTab == 2) {
                                FloatingActionButton(
                                    onClick = { showCreateSheet = true },
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.testTag("fab_create_doc")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = s.createNew)
                                }
                            }
                        },
                        bottomBar = {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp
                            ) {
                                navItems.forEachIndexed { idx, (label, filled, outlined) ->
                                    NavigationBarItem(
                                        selected = activeTab == idx,
                                        onClick = { activeTab = idx },
                                        icon = {
                                            Icon(
                                                imageVector = if (activeTab == idx) filled else outlined,
                                                contentDescription = label
                                            )
                                        },
                                        label = { Text(label, maxLines = 1) },
                                        modifier = Modifier.testTag("nav_tab_$idx")
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            contentBody(Modifier.fillMaxSize())
                            if (uiState.isBusy) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        CreateDocumentSheet(
            onDismiss = { showCreateSheet = false },
            onCreate = { title, format -> mainViewModel.createDocument(title, format) },
            onImportClick = { importLauncher.launch(DocumentFormat.supportedMimeTypes) }
        )
    }

    actionDoc?.let { doc ->
        DocumentActionsSheet(
            doc = doc,
            folders = uiState.folders,
            onDismiss = { actionDoc = null },
            onOpen = { openDocumentId = doc.id },
            onFavorite = { mainViewModel.toggleFavorite(doc) },
            onRename = { renameDoc = doc },
            onDuplicate = { mainViewModel.duplicateDocument(doc) },
            onMoveToFolder = { id ->
                if (id == -1L) moveDoc = doc else mainViewModel.moveToFolder(doc, id)
            },
            onShare = {
                val intent = mainViewModel.buildShareIntent(doc)
                if (intent == null || !launchShareChooser(context, intent, s.share)) {
                    scope.launch { snackbarHostState.showSnackbar(s.msgNoShareApp) }
                }
            },
            onExport = {
                pendingExportDoc = doc
                exportLauncher.launch(doc.fileName)
            },
            onDelete = { deleteDoc = doc }
        )
    }

    renameDoc?.let { doc ->
        var newName by remember(doc.id) { mutableStateOf(doc.title) }
        AlertDialog(
            onDismissRequest = { renameDoc = null },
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
                        mainViewModel.renameDocument(doc, newName)
                        renameDoc = null
                    }
                ) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { renameDoc = null }) { Text(s.cancel) }
            }
        )
    }

    moveDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { moveDoc = null },
            title = { Text(s.moveToFolder) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                mainViewModel.moveToFolder(doc, null)
                                moveDoc = null
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = doc.folderId == null, onClick = {
                            mainViewModel.moveToFolder(doc, null)
                            moveDoc = null
                        })
                        Spacer(Modifier.width(8.dp))
                        Text(s.noFolder)
                    }
                    uiState.folders.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    mainViewModel.moveToFolder(doc, folder.id)
                                    moveDoc = null
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = doc.folderId == folder.id, onClick = {
                                mainViewModel.moveToFolder(doc, folder.id)
                                moveDoc = null
                            })
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = Color(folder.colorHex),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(folder.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { moveDoc = null }) { Text(s.close) }
            }
        )
    }

    deleteDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { deleteDoc = null },
            title = { Text(s.deleteConfirmTitle) },
            text = { Text(s.deleteConfirmBody(doc.title)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        mainViewModel.deleteDocument(doc)
                        deleteDoc = null
                    }
                ) { Text(s.delete) }
            },
            dismissButton = {
                TextButton(onClick = { deleteDoc = null }) { Text(s.cancel) }
            }
        )
    }

    pendingSwitchDocId?.let { nextId ->
        AlertDialog(
            onDismissRequest = { pendingSwitchDocId = null },
            title = { Text(s.unsavedSwitchTitle) },
            text = { Text(s.unsavedSwitchBody) },
            confirmButton = {
                Button(onClick = { saveAndSwitchTrigger++ }) {
                    Text(s.saveAndLeave)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        openDocumentId = nextId
                        pendingSwitchDocId = null
                        editorIsDirty = false
                    }) { Text(s.switchNow) }
                    TextButton(onClick = { pendingSwitchDocId = null }) {
                        Text(s.stay)
                    }
                }
            }
        )
    }
}
