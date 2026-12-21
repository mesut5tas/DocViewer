package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DocumentEntity
import com.example.data.local.FolderEntity
import com.example.i18n.LocalAppStrings
import com.example.ui.components.DocumentListRow
import com.example.ui.components.EmptyLibraryHero
import com.example.ui.viewmodel.LibraryUiState

private val FolderPalette = listOf(
    0xFF0F4C5C, 0xFF2563EB, 0xFF059669, 0xFF7C3AED, 0xFFEA580C, 0xFFDC2626, 0xFF0D9488
)

@Composable
fun FoldersScreen(
    state: LibraryUiState,
    onCreateFolder: (name: String, colorHex: Long) -> Unit,
    onUpdateFolder: (folder: FolderEntity, name: String, colorHex: Long) -> Unit = { _, _, _ -> },
    onDeleteFolder: (FolderEntity) -> Unit,
    onOpenDocument: (DocumentEntity) -> Unit,
    onFavoriteToggle: (DocumentEntity) -> Unit,
    onMoreClick: (DocumentEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    var activeFolderId by remember { mutableStateOf<Long?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var folderToEdit by remember { mutableStateOf<FolderEntity?>(null) }
    var folderToDelete by remember { mutableStateOf<FolderEntity?>(null) }

    val activeFolder = state.folders.firstOrNull { it.id == activeFolderId }

    if (activeFolder != null) {
        BackHandler { activeFolderId = null }
        val folder = activeFolder
        val folderDocs = state.allDocuments.filter { it.folderId == folder.id }
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { activeFolderId = null }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.close)
                }
                Icon(
                    Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = Color(folder.colorHex),
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(folder.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        s.documentCount(folderDocs.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { folderToEdit = folder }) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = s.editFolder,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { folderToDelete = folder }) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = s.delete,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (folderDocs.isEmpty()) {
                EmptyLibraryHero(
                    title = s.emptyFolderTitle,
                    subtitle = s.emptyFolderSubtitle,
                    showIllustration = false
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(folderDocs, key = { it.id }) { doc ->
                        DocumentListRow(
                            doc = doc,
                            folderName = null,
                            isSelected = false,
                            selectionMode = false,
                            onClick = { onOpenDocument(doc) },
                            onLongClick = { onMoreClick(doc) },
                            onFavoriteToggle = { onFavoriteToggle(doc) },
                            onMoreClick = { onMoreClick(doc) }
                        )
                    }
                }
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.foldersTitle,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("create_folder_button")
                ) {
                    Icon(
                        Icons.Rounded.CreateNewFolder,
                        contentDescription = s.newFolder,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (state.folders.isEmpty()) {
                EmptyLibraryHero(
                    title = s.foldersTitle,
                    subtitle = s.folderEmpty,
                    showIllustration = false,
                    primaryLabel = s.newFolder,
                    onPrimary = { showCreateDialog = true }
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.folders, key = { it.id }) { folder ->
                        val count = state.allDocuments.count { it.folderId == folder.id }
                        val color = Color(folder.colorHex)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                .clickable { activeFolderId = folder.id },
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(color.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = folder.name,
                                        tint = color,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = s.documentCount(count),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var color by remember { mutableLongStateOf(FolderPalette.first()) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(s.newFolder) },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(s.folderNameHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FolderPalette.forEach { hex ->
                            val selected = hex == color
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { color = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (selected) 3.dp else 0.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            shape = CircleShape
                                        )
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onCreateFolder(name.trim(), color)
                        showCreateDialog = false
                    }
                ) { Text(s.createButton) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text(s.cancel) }
            }
        )
    }

    folderToEdit?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        var color by remember(target.id) { mutableLongStateOf(target.colorHex) }
        AlertDialog(
            onDismissRequest = { folderToEdit = null },
            title = { Text(s.editFolder) },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(s.folderNameHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FolderPalette.forEach { hex ->
                            val selected = hex == color
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { color = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (selected) 3.dp else 0.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            shape = CircleShape
                                        )
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onUpdateFolder(target, name.trim(), color)
                        folderToEdit = null
                    }
                ) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { folderToEdit = null }) { Text(s.cancel) }
            }
        )
    }

    folderToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { folderToDelete = null },
            title = { Text(s.deleteFolderTitle) },
            text = { Text(s.deleteFolderBody) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFolder(target)
                        folderToDelete = null
                        activeFolderId = null
                    }
                ) { Text(s.delete) }
            },
            dismissButton = {
                TextButton(onClick = { folderToDelete = null }) { Text(s.cancel) }
            }
        )
    }
}
