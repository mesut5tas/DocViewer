package com.example.ui.editors

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CsvDocument
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.LocalFolioTokens
import java.util.Locale

@Composable
fun CsvEditorScreen(
    document: CsvDocument,
    onChange: (CsvDocument) -> Unit,
    onExportXlsx: () -> Unit
) {
    val s = LocalAppStrings.current
    val tokens = LocalFolioTokens.current
    val locale = remember(s.language) {
        if (s.language == AppLanguage.TR) Locale("tr", "TR") else Locale.ENGLISH
    }
    var filterQuery by remember { mutableStateOf("") }
    var sortAsc by remember { mutableStateOf(true) }
    var sortCol by remember { mutableIntStateOf(-1) }
    var rowToDelete by remember { mutableStateOf<Int?>(null) }
    val hScroll = rememberScrollState()

    val colCount = document.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
    val headerRow = if (document.hasHeader) document.rows.firstOrNull().orEmpty() else emptyList()
    val dataRowsWithIndex = remember(document.rows, document.hasHeader, filterQuery, sortCol, sortAsc, locale) {
        val start = if (document.hasHeader) 1 else 0
        val q = filterQuery.trim().lowercase(locale)
        val base = document.rows.drop(start).mapIndexed { offset, row -> (start + offset) to row }
            .filter { (_, row) -> q.isEmpty() || row.any { it.lowercase(locale).contains(q) } }
        if (sortCol in 0 until colCount) {
            if (sortAsc) base.sortedBy { (_, r) -> r.getOrNull(sortCol).orEmpty().lowercase(locale) }
            else base.sortedByDescending { (_, r) -> r.getOrNull(sortCol).orEmpty().lowercase(locale) }
        } else base
    }

    fun updateCell(rowIdx: Int, colIdx: Int, value: String) {
        val rows = document.rows.mapIndexed { r, row ->
            if (r != rowIdx) row else row.mapIndexed { c, cell -> if (c == colIdx) value else cell }
        }
        onChange(document.copy(rows = rows))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.readerBackground)
    ) {
        // Controls
        Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text(s.filterRowsHint) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = document.hasHeader,
                        onClick = { onChange(document.copy(hasHeader = !document.hasHeader)) },
                        label = { Text(s.headerRow) }
                    )
                    TextButton(onClick = {
                        onChange(document.copy(rows = document.rows + listOf(List(colCount) { "" })))
                    }) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Text(s.addRow)
                    }
                    TextButton(onClick = {
                        onChange(document.copy(rows = document.rows.map { it + "" }))
                    }) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Text(s.addCol)
                    }
                    TextButton(onClick = onExportXlsx) {
                        Icon(Icons.Rounded.TableChart, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.exportAsXlsx)
                    }
                }
            }
        }
        HorizontalDivider(color = tokens.readerDivider)

        val cellWidth = 132.dp
        // Header Row (tappable to sort)
        if (document.hasHeader && headerRow.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.gridHeaderBackground)
                    .horizontalScroll(hScroll)
            ) {
                Box(modifier = Modifier.width(40.dp).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text("#", style = MaterialTheme.typography.labelSmall, color = tokens.readerMutedText)
                }
                for (c in 0 until colCount) {
                    Row(
                        modifier = Modifier
                            .width(cellWidth + 24.dp)
                            .border(0.5.dp, tokens.readerDivider)
                            .padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = headerRow.getOrNull(c).orEmpty(),
                            onValueChange = { updateCell(0, c, it) },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontWeight = FontWeight.Bold,
                                color = tokens.readerText,
                                fontSize = 13.sp
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 10.dp)
                        )
                        IconButton(
                            onClick = {
                                if (sortCol == c) sortAsc = !sortAsc else { sortCol = c; sortAsc = true }
                            }
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = s.sortColumn,
                                modifier = Modifier.size(16.dp),
                                tint = if (sortCol == c) MaterialTheme.colorScheme.primary else tokens.readerMutedText
                            )
                        }
                    }
                }
                Spacer(Modifier.width(48.dp))
            }
        }

        // Data Rows
        LazyColumn(modifier = Modifier.weight(1f)) {
            itemsIndexed(dataRowsWithIndex, key = { _, (origIdx, _) -> origIdx }) { _, (origRowIdx, row) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScroll)
                        .background(tokens.readerSurface),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.width(40.dp).padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${origRowIdx + if (document.hasHeader) 0 else 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.readerMutedText
                        )
                    }
                    for (c in 0 until colCount) {
                        BasicTextField(
                            value = row.getOrNull(c).orEmpty(),
                            onValueChange = { updateCell(origRowIdx, c, it) },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = tokens.readerText,
                                fontSize = 13.sp
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .width(cellWidth + 24.dp)
                                .border(0.5.dp, tokens.readerDivider)
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                        )
                    }
                    IconButton(
                        enabled = document.rows.size > 1,
                        onClick = { rowToDelete = origRowIdx }
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = s.deleteRow,
                            tint = tokens.readerMutedText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = tokens.readerDivider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.readerSurface)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${document.rows.size} × $colCount",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.readerMutedText
            )
            val delimName = when (document.delimiter) {
                ';' -> "Semicolon (;)"
                '\t' -> "Tab"
                else -> "Comma (,)"
            }
            Text(delimName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }

    rowToDelete?.let { targetIdx ->
        AlertDialog(
            onDismissRequest = { rowToDelete = null },
            title = { Text(s.deleteRowConfirmTitle) },
            text = { Text(s.deleteRowConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        if (targetIdx in document.rows.indices && document.rows.size > 1) {
                            val next = document.rows.toMutableList().apply { removeAt(targetIdx) }
                            onChange(document.copy(rows = next))
                        }
                        rowToDelete = null
                    }
                ) { Text(s.delete) }
            },
            dismissButton = {
                TextButton(onClick = { rowToDelete = null }) { Text(s.cancel) }
            }
        )
    }
}
