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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.XlsxCell
import com.example.data.model.XlsxSheet
import com.example.data.model.XlsxWorkbook
import com.example.engine.FormulaEvaluator
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFolioTokens

@Composable
fun XlsxEditorScreen(
    workbook: XlsxWorkbook,
    onChange: (XlsxWorkbook) -> Unit
) {
    val s = LocalAppStrings.current
    val tokens = LocalFolioTokens.current
    var activeSheetIndex by remember { mutableIntStateOf(0) }
    var selectedRow by remember { mutableIntStateOf(0) }
    var selectedCol by remember { mutableIntStateOf(0) }
    var showAddSheetDialog by remember { mutableStateOf(false) }
    var sheetToDeleteIndex by remember { mutableStateOf<Int?>(null) }

    val safeSheetIndex = activeSheetIndex.coerceIn(0, (workbook.sheets.size - 1).coerceAtLeast(0))
    val sheet = workbook.sheets[safeSheetIndex]
    val selectedCell = sheet.cells[selectedRow to selectedCol]
    val selectedRef = "${FormulaEvaluator.colIndexToLetters(selectedCol)}${selectedRow + 1}"
    val hScroll = rememberScrollState()

    fun updateSheet(transform: (XlsxSheet) -> XlsxSheet) {
        val nextSheets = workbook.sheets.mapIndexed { idx, sh ->
            if (idx == safeSheetIndex) transform(sh) else sh
        }
        onChange(workbook.copy(sheets = nextSheets))
    }

    fun setCellRaw(r: Int, c: Int, value: String) {
        updateSheet { sh ->
            val map = sh.cells.toMutableMap()
            val existing = map[r to c] ?: XlsxCell()
            if (value.isEmpty() && !existing.bold) {
                map.remove(r to c)
            } else {
                map[r to c] = existing.copy(raw = value)
            }
            sh.copy(cells = map)
        }
    }

    fun toggleCellBold() {
        updateSheet { sh ->
            val map = sh.cells.toMutableMap()
            val existing = map[selectedRow to selectedCol] ?: XlsxCell()
            map[selectedRow to selectedCol] = existing.copy(bold = !existing.bold)
            sh.copy(cells = map)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.readerBackground)
    ) {
        // Formula Bar
        Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = selectedRef,
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = JetBrainsMono,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Rounded.Functions,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(6.dp))
                BasicTextField(
                    value = selectedCell?.raw.orEmpty(),
                    onValueChange = { setCellRaw(selectedRow, selectedCol, it) },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMono,
                        fontSize = 14.sp,
                        color = tokens.readerText
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(tokens.readerBackground, RoundedCornerShape(8.dp))
                                .border(1.dp, tokens.readerDivider, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            if (selectedCell?.raw.isNullOrEmpty()) {
                                Text(
                                    text = s.formulaHint,
                                    color = tokens.readerMutedText,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("xlsx_formula_input")
                )
                IconButton(onClick = { toggleCellBold() }) {
                    Icon(
                        Icons.Rounded.FormatBold,
                        contentDescription = s.docxBold,
                        tint = if (selectedCell?.bold == true) MaterialTheme.colorScheme.primary else tokens.readerText
                    )
                }
            }
        }
        HorizontalDivider(color = tokens.readerDivider)

        // Sticky grid header + quick row/col buttons
        val cellWidth = 108.dp
        val rowHeaderWidth = 42.dp
        val cellHeight = 40.dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.gridHeaderBackground)
        ) {
            Box(
                modifier = Modifier
                    .width(rowHeaderWidth)
                    .height(34.dp)
                    .border(0.5.dp, tokens.readerDivider)
            )
            Row(modifier = Modifier.horizontalScroll(hScroll)) {
                for (c in 0 until sheet.colCount) {
                    val isColSelected = c == selectedCol
                    Box(
                        modifier = Modifier
                            .width(cellWidth)
                            .height(34.dp)
                            .background(if (isColSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent)
                            .border(0.5.dp, tokens.readerDivider),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = FormulaEvaluator.colIndexToLetters(c),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMono,
                            color = if (isColSelected) MaterialTheme.colorScheme.primary else tokens.readerText
                        )
                    }
                }
            }
        }

        // Scrollable rows
        val evaluator: (Int, Int) -> String = remember(sheet) { { r, c -> sheet.cellRaw(r, c) } }

        LazyColumn(modifier = Modifier.weight(1f)) {
            items(sheet.rowCount) { r ->
                val isRowSelected = r == selectedRow
                Row(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .width(rowHeaderWidth)
                            .height(cellHeight)
                            .background(
                                if (isRowSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else tokens.gridHeaderBackground
                            )
                            .border(0.5.dp, tokens.readerDivider),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${r + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMono,
                            color = if (isRowSelected) MaterialTheme.colorScheme.primary else tokens.readerText
                        )
                    }
                    Row(modifier = Modifier.horizontalScroll(hScroll)) {
                        for (c in 0 until sheet.colCount) {
                            val cell = sheet.cells[r to c]
                            val isSelected = r == selectedRow && c == selectedCol
                            val raw = cell?.raw.orEmpty()
                            val display = remember(raw, sheet.cells) {
                                if (raw.startsWith("=")) FormulaEvaluator.evaluateDisplay(raw, evaluator, setOf(r to c))
                                else raw
                            }
                            val isFormula = raw.startsWith("=")
                            Box(
                                modifier = Modifier
                                    .width(cellWidth)
                                    .height(cellHeight)
                                    .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else tokens.readerSurface)
                                    .border(
                                        width = if (isSelected) 2.dp else 0.5.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else tokens.readerDivider
                                    )
                                    .clickable {
                                        selectedRow = r
                                        selectedCol = c
                                    }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = display,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (cell?.bold == true) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isFormula) MaterialTheme.colorScheme.primary else tokens.readerText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = tokens.readerDivider)

        // Sheet Tabs & Row/Col Actions
        Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                workbook.sheets.forEachIndexed { idx, sh ->
                    val active = idx == safeSheetIndex
                    Surface(
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else tokens.readerBackground,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else tokens.readerDivider,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                activeSheetIndex = idx
                                selectedRow = 0
                                selectedCol = 0
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, end = if (workbook.sheets.size > 1 && active) 2.dp else 12.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Text(
                                text = sh.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else tokens.readerText
                            )
                            if (workbook.sheets.size > 1 && active) {
                                IconButton(
                                    onClick = { sheetToDeleteIndex = idx }
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = s.deleteSheet, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
                IconButton(onClick = { showAddSheetDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = s.addSheet, tint = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = { updateSheet { it.copy(rowCount = it.rowCount + 5) } }) {
                    Text(s.addRow)
                }
                TextButton(onClick = { updateSheet { it.copy(colCount = it.colCount + 2) } }) {
                    Text(s.addCol)
                }
            }
        }
    }

    if (showAddSheetDialog) {
        var newName by remember { mutableStateOf("${s.sheetLabel} ${workbook.sheets.size + 1}") }
        AlertDialog(
            onDismissRequest = { showAddSheetDialog = false },
            title = { Text(s.addSheet) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        val added = XlsxSheet(name = newName.trim().take(31), rowCount = 20, colCount = 8)
                        onChange(workbook.copy(sheets = workbook.sheets + added))
                        activeSheetIndex = workbook.sheets.size
                        selectedRow = 0
                        selectedCol = 0
                        showAddSheetDialog = false
                    }
                ) { Text(s.add) }
            },
            dismissButton = {
                TextButton(onClick = { showAddSheetDialog = false }) { Text(s.cancel) }
            }
        )
    }

    sheetToDeleteIndex?.let { idx ->
        val sheetName = workbook.sheets.getOrNull(idx)?.name.orEmpty()
        AlertDialog(
            onDismissRequest = { sheetToDeleteIndex = null },
            title = { Text(s.deleteSheetConfirmTitle) },
            text = { Text(s.deleteSheetConfirmBody(sheetName)) },
            confirmButton = {
                Button(
                    onClick = {
                        if (workbook.sheets.size > 1 && idx in workbook.sheets.indices) {
                            val next = workbook.sheets.toMutableList().apply { removeAt(idx) }
                            activeSheetIndex = (idx - 1).coerceAtLeast(0)
                            selectedRow = 0
                            selectedCol = 0
                            onChange(workbook.copy(sheets = next))
                        }
                        sheetToDeleteIndex = null
                    }
                ) { Text(s.delete) }
            },
            dismissButton = {
                TextButton(onClick = { sheetToDeleteIndex = null }) { Text(s.cancel) }
            }
        )
    }
}
