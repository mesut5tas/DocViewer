package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.DocumentEntity
import com.example.i18n.LocalAppStrings
import com.example.ui.components.DocumentListRow
import com.example.ui.components.EmptyLibraryHero
import com.example.ui.viewmodel.LibraryUiState

@Composable
fun RecentScreen(
    state: LibraryUiState,
    onOpenDocument: (DocumentEntity) -> Unit,
    onFavoriteToggle: (DocumentEntity) -> Unit,
    onMoreClick: (DocumentEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val folderNames = remember(state.folders) { state.folders.associate { it.id to it.name } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(
                text = s.navRecent,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = s.documentCount(state.recentDocuments.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.recentDocuments.isEmpty()) {
            EmptyLibraryHero(
                title = s.emptyRecentTitle,
                subtitle = s.emptyRecentSubtitle,
                showIllustration = false,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(state.recentDocuments, key = { it.id }) { doc ->
                    DocumentListRow(
                        doc = doc,
                        folderName = doc.folderId?.let { folderNames[it] },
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
}
