package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentFormat
import com.example.data.model.SortOrder
import com.example.i18n.LocalAppStrings
import com.example.ui.components.DocumentGridCard
import com.example.ui.components.DocumentListRow
import com.example.ui.components.EmptyLibraryHero
import com.example.ui.components.FormatIconBadge
import com.example.ui.components.FormatPill
import com.example.ui.components.formatRelativeDate
import com.example.ui.components.label
import com.example.ui.theme.ReadingThemeMode
import com.example.ui.viewmodel.LibraryUiState

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onOpenDocument: (DocumentEntity) -> Unit,
    onSearchChange: (String) -> Unit,
    onFormatFilter: (DocumentFormat?) -> Unit,
    onToggleFavorites: () -> Unit,
    onToggleGrid: () -> Unit,
    onSortChange: (SortOrder) -> Unit,
    onCycleReadingTheme: () -> Unit,
    onFavoriteToggle: (DocumentEntity) -> Unit,
    onMoreClick: (DocumentEntity) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onShareSelected: () -> Unit,
    onOpenCreateSheet: () -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val folderNames = remember(state.folders) { state.folders.associate { it.id to it.name } }
    val selectionMode = state.selectedDocIds.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Editorial Top Header / Multi-Select Bar
        if (selectionMode) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClearSelection) {
                        Icon(Icons.Rounded.Close, contentDescription = s.clearSelection)
                    }
                    Text(
                        text = s.selectedCount(state.selectedDocIds.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onShareSelected) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.share)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_metna_logo),
                        contentDescription = "Metna logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(12.dp)
                            )
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Metna",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${s.appTagline} • ${s.documentCount(state.allDocuments.size)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onCycleReadingTheme,
                    modifier = Modifier.testTag("quick_theme_toggle")
                ) {
                    val icon = when (state.prefs.readingTheme) {
                        ReadingThemeMode.LIGHT -> Icons.Rounded.LightMode
                        ReadingThemeMode.SEPIA -> Icons.AutoMirrored.Rounded.MenuBook
                        ReadingThemeMode.DARK -> Icons.Rounded.DarkMode
                        ReadingThemeMode.AMOLED -> Icons.Rounded.AutoAwesome
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = s.themeModeTitle,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier.testTag("sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = s.sortNewest,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        val options = listOf(
                            SortOrder.NEWEST to s.sortNewest,
                            SortOrder.NAME to s.sortName,
                            SortOrder.SIZE to s.sortSize,
                            SortOrder.FORMAT to s.sortFormat
                        )
                        options.forEach { (order, label) ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = label,
                                        fontWeight = if (state.prefs.sortOrder == order) FontWeight.Bold else FontWeight.Normal,
                                        color = if (state.prefs.sortOrder == order) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    onSortChange(order)
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onToggleGrid,
                    modifier = Modifier.testTag("grid_toggle_button")
                ) {
                    Icon(
                        imageVector = if (state.prefs.libraryGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                        contentDescription = "Layout",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (state.isBusy) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = s.importingLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        // Search input
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(s.searchPlaceholder) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = s.close, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedBorderColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("library_search_input")
        )

        // Format filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.selectedFormat == null && !state.favoritesOnly,
                onClick = { onFormatFilter(null); if (state.favoritesOnly) onToggleFavorites() },
                label = { Text(s.filterAll) },
                modifier = Modifier.testTag("filter_all")
            )
            FilterChip(
                selected = state.favoritesOnly,
                onClick = onToggleFavorites,
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (state.favoritesOnly) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                label = { Text(s.filterFavorites) },
                modifier = Modifier.testTag("filter_favorites")
            )
            for (fmt in DocumentFormat.entries) {
                val selected = state.selectedFormat == fmt
                FilterChip(
                    selected = selected,
                    onClick = { onFormatFilter(if (selected) null else fmt) },
                    label = { Text(fmt.label(s.language)) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(fmt.accentColor)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = fmt.accentColor.copy(alpha = 0.16f),
                        selectedLabelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.testTag("filter_${fmt.extension}")
                )
            }
        }

        // Document List / Grid
        val showContinue = state.searchQuery.isBlank() &&
            state.selectedFormat == null &&
            !state.favoritesOnly &&
            state.continueReadingDoc != null

        if (state.documents.isEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                item {
                    if (state.allDocuments.isEmpty()) {
                        EmptyLibraryHero(
                            title = s.emptyLibraryTitle,
                            subtitle = s.emptyLibrarySubtitle,
                            showIllustration = true,
                            primaryLabel = s.importFromDevice,
                            onPrimary = onImportClick,
                            secondaryLabel = s.createNew,
                            onSecondary = onOpenCreateSheet
                        )
                    } else {
                        EmptyLibraryHero(
                            title = s.emptySearchTitle,
                            subtitle = s.emptySearchSubtitle,
                            showIllustration = false
                        )
                    }
                }
            }
        } else if (state.prefs.libraryGridView) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (showContinue) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ContinueReadingCard(
                            doc = state.continueReadingDoc!!,
                            onClick = { onOpenDocument(state.continueReadingDoc!!) }
                        )
                    }
                }
                items(state.documents, key = { it.id }) { doc ->
                    DocumentGridCard(
                        doc = doc,
                        isSelected = doc.id in state.selectedDocIds,
                        onClick = {
                            if (selectionMode) onToggleSelect(doc.id) else onOpenDocument(doc)
                        },
                        onLongClick = { onToggleSelect(doc.id) },
                        onMoreClick = { onMoreClick(doc) }
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (showContinue) {
                    item {
                        ContinueReadingCard(
                            doc = state.continueReadingDoc!!,
                            onClick = { onOpenDocument(state.continueReadingDoc!!) }
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = s.allDocuments,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
                items(state.documents, key = { it.id }) { doc ->
                    DocumentListRow(
                        doc = doc,
                        folderName = doc.folderId?.let { folderNames[it] },
                        isSelected = doc.id in state.selectedDocIds,
                        selectionMode = selectionMode,
                        onClick = {
                            if (selectionMode) onToggleSelect(doc.id) else onOpenDocument(doc)
                        },
                        onLongClick = { onToggleSelect(doc.id) },
                        onFavoriteToggle = { onFavoriteToggle(doc) },
                        onMoreClick = { onMoreClick(doc) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueReadingCard(
    doc: DocumentEntity,
    onClick: () -> Unit
) {
    val s = LocalAppStrings.current
    val fmt = runCatching { DocumentFormat.valueOf(doc.format) }.getOrDefault(DocumentFormat.TXT)
    val gradient = Brush.linearGradient(
        listOf(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
            MaterialTheme.colorScheme.primary.copy(alpha = 0.76f)
        )
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(gradient)
            .clickable(onClick = onClick)
            .padding(18.dp)
            .testTag("continue_reading_card")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = s.continueReading,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = formatRelativeDate(doc.lastOpenedAt, s.language),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                FormatIconBadge(
                    format = fmt,
                    size = 46.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.92f))
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doc.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = doc.fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (doc.progressPercent > 0.01f) {
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { doc.progressPercent },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.28f)
                )
            }
        }
    }
}
