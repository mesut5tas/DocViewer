package com.example.ui.editors

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Title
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DocxAlign
import com.example.data.model.DocxBlock
import com.example.data.model.DocxDocument
import com.example.data.model.DocxListType
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.LiterataSerif
import com.example.ui.theme.LocalFolioTokens
import java.util.Locale
import kotlin.math.max

@Composable
fun DocxEditorScreen(
    document: DocxDocument,
    fontSizeSp: Float,
    onChange: (DocxDocument) -> Unit
) {
    val s = LocalAppStrings.current
    val tokens = LocalFolioTokens.current
    var focusedIndex by remember { mutableIntStateOf(0) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }

    val locale = remember(s.language) {
        if (s.language == AppLanguage.TR) Locale("tr", "TR") else Locale.ENGLISH
    }
    val safeFocusedIndex = focusedIndex.coerceIn(0, (document.blocks.size - 1).coerceAtLeast(0))
    val selectedPara = document.blocks.getOrNull(safeFocusedIndex) as? DocxBlock.Paragraph

    fun updateParagraph(index: Int, transform: (DocxBlock.Paragraph) -> DocxBlock.Paragraph) {
        val list = document.blocks.toMutableList()
        val item = list.getOrNull(index) as? DocxBlock.Paragraph ?: return
        list[index] = transform(item)
        onChange(document.copy(blocks = list))
    }

    fun updateTable(index: Int, newRows: List<List<String>>) {
        val list = document.blocks.toMutableList()
        val tbl = list.getOrNull(index) as? DocxBlock.Table ?: return
        list[index] = tbl.copy(rows = newRows)
        onChange(document.copy(blocks = list))
    }

    fun addBlock(block: DocxBlock) {
        val list = document.blocks.toMutableList()
        val insertAt = (focusedIndex + 1).coerceIn(0, list.size)
        list.add(insertAt, block)
        focusedIndex = insertAt
        onChange(document.copy(blocks = list))
    }

    fun removeBlock(index: Int) {
        if (document.blocks.size <= 1) return
        val list = document.blocks.toMutableList()
        list.removeAt(index)
        focusedIndex = (index - 1).coerceAtLeast(0)
        onChange(document.copy(blocks = list))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.readerBackground)
    ) {
        // Formatting Ribbon
        Surface(
            color = tokens.readerSurface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = {
                        selectedPara?.let {
                            updateParagraph(focusedIndex) { p -> p.copy(bold = !p.bold) }
                        }
                    },
                    modifier = Modifier.testTag("docx_bold_btn")
                ) {
                    Icon(
                        Icons.Rounded.FormatBold,
                        contentDescription = s.docxBold,
                        tint = if (selectedPara?.bold == true) MaterialTheme.colorScheme.primary else tokens.readerText
                    )
                }
                IconButton(
                    onClick = {
                        selectedPara?.let {
                            updateParagraph(focusedIndex) { p -> p.copy(italic = !p.italic) }
                        }
                    }
                ) {
                    Icon(
                        Icons.Rounded.FormatItalic,
                        contentDescription = s.docxItalic,
                        tint = if (selectedPara?.italic == true) MaterialTheme.colorScheme.primary else tokens.readerText
                    )
                }
                IconButton(
                    onClick = {
                        selectedPara?.let {
                            updateParagraph(focusedIndex) { p -> p.copy(underline = !p.underline) }
                        }
                    }
                ) {
                    Icon(
                        Icons.Rounded.FormatUnderlined,
                        contentDescription = s.docxUnderline,
                        tint = if (selectedPara?.underline == true) MaterialTheme.colorScheme.primary else tokens.readerText
                    )
                }
                IconButton(
                    onClick = {
                        selectedPara?.let {
                            updateParagraph(focusedIndex) { p -> p.copy(highlight = !p.highlight) }
                        }
                    }
                ) {
                    Icon(
                        Icons.Rounded.Highlight,
                        contentDescription = "Highlight",
                        tint = if (selectedPara?.highlight == true) MaterialTheme.colorScheme.tertiary else tokens.readerText
                    )
                }
                // Cycle heading level 0->1->2->3->0
                FilterChip(
                    selected = (selectedPara?.headingLevel ?: 0) > 0,
                    onClick = {
                        selectedPara?.let { p ->
                            val next = (p.headingLevel + 1) % 4
                            updateParagraph(focusedIndex) { it.copy(headingLevel = next) }
                        }
                    },
                    label = {
                        Text(
                            if ((selectedPara?.headingLevel ?: 0) == 0) "P"
                            else "H${selectedPara?.headingLevel}"
                        )
                    }
                )
                IconButton(
                    onClick = {
                        selectedPara?.let { p ->
                            val next = if (p.listType == DocxListType.BULLET) DocxListType.NONE else DocxListType.BULLET
                            updateParagraph(focusedIndex) { it.copy(listType = next) }
                        }
                    }
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = s.docxBulletList,
                        tint = if (selectedPara?.listType == DocxListType.BULLET) MaterialTheme.colorScheme.primary else tokens.readerText
                    )
                }
                IconButton(
                    onClick = {
                        selectedPara?.let { p ->
                            val next = if (p.listType == DocxListType.NUMBERED) DocxListType.NONE else DocxListType.NUMBERED
                            updateParagraph(focusedIndex) { it.copy(listType = next) }
                        }
                    }
                ) {
                    Icon(
                        Icons.Rounded.FormatListNumbered,
                        contentDescription = s.docxNumberedList,
                        tint = if (selectedPara?.listType == DocxListType.NUMBERED) MaterialTheme.colorScheme.primary else tokens.readerText
                    )
                }
                IconButton(onClick = {
                    selectedPara?.let { updateParagraph(focusedIndex) { p -> p.copy(align = DocxAlign.LEFT) } }
                }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.FormatAlignLeft,
                        contentDescription = s.docxAlignLeft,
                        tint = if (selectedPara?.align == DocxAlign.LEFT) MaterialTheme.colorScheme.primary else tokens.readerText
                    )
                }
                IconButton(onClick = {
                    selectedPara?.let { updateParagraph(focusedIndex) { p -> p.copy(align = DocxAlign.CENTER) } }
                }) {
                    Icon(
                        Icons.Rounded.FormatAlignCenter,
                        contentDescription = s.docxAlignCenter,
                        tint = if (selectedPara?.align == DocxAlign.CENTER) MaterialTheme.colorScheme.primary else tokens.readerText
                    )
                }
                IconButton(onClick = {
                    selectedPara?.let { updateParagraph(focusedIndex) { p -> p.copy(align = DocxAlign.RIGHT) } }
                }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.FormatAlignRight,
                        contentDescription = s.docxAlignRight,
                        tint = if (selectedPara?.align == DocxAlign.RIGHT) MaterialTheme.colorScheme.primary else tokens.readerText
                    )
                }
                IconButton(onClick = { showFindBar = !showFindBar }) {
                    Icon(
                        Icons.Rounded.FindReplace,
                        contentDescription = s.find,
                        tint = if (showFindBar) MaterialTheme.colorScheme.primary else tokens.readerText
                    )
                }
            }
        }
        HorizontalDivider(color = tokens.readerDivider)

        // Find & Replace Drawer
        AnimatedVisibility(visible = showFindBar) {
            Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = { findQuery = it },
                            label = { Text(s.find) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = { replaceQuery = it },
                            label = { Text(s.replace) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showFindBar = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = s.close)
                        }
                    }
                    Button(
                        enabled = findQuery.isNotEmpty(),
                        onClick = {
                            val updated = document.blocks.map { block ->
                                when (block) {
                                    is DocxBlock.Paragraph -> block.copy(text = replaceDocxLocaleAware(block.text, findQuery, replaceQuery, locale))
                                    is DocxBlock.Table -> block.copy(rows = block.rows.map { r -> r.map { c -> replaceDocxLocaleAware(c, findQuery, replaceQuery, locale) } })
                                }
                            }
                            onChange(document.copy(blocks = updated))
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) { Text(s.replaceAll) }
                }
            }
        }

        // Document Sheet
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(document.blocks, key = { _, block -> block.id }) { idx, block ->
                val isFocused = idx == focusedIndex
                when (block) {
                    is DocxBlock.Paragraph -> {
                        val size = when (block.headingLevel) {
                            1 -> (fontSizeSp + 9f).sp
                            2 -> (fontSizeSp + 5f).sp
                            3 -> (fontSizeSp + 2f).sp
                            else -> fontSizeSp.sp
                        }
                        val weight = if (block.bold || block.headingLevel in 1..3) FontWeight.Bold else FontWeight.Normal
                        val style = if (block.italic) FontStyle.Italic else FontStyle.Normal
                        val decoration = if (block.underline) TextDecoration.Underline else TextDecoration.None
                        val textAlign = when (block.align) {
                            DocxAlign.LEFT -> TextAlign.Start
                            DocxAlign.CENTER -> TextAlign.Center
                            DocxAlign.RIGHT -> TextAlign.End
                        }
                        val fgColor = if (!tokens.isDark && block.textColorHex != null && block.textColorHex.length == 6) {
                            runCatching { Color(android.graphics.Color.parseColor("#${block.textColorHex}")) }
                                .getOrDefault(tokens.readerText)
                        } else tokens.readerText

                        val bgColor = when {
                            block.highlight -> tokens.readerHighlight
                            isFocused -> tokens.readerSurface
                            else -> Color.Transparent
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(bgColor)
                                .then(
                                    if (isFocused) Modifier.border(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                        RoundedCornerShape(10.dp)
                                    ) else Modifier
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            when (block.listType) {
                                DocxListType.BULLET -> Text(
                                    text = "• ",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = size,
                                    fontWeight = FontWeight.Bold
                                )
                                DocxListType.NUMBERED -> {
                                    var listNum = 1
                                    var cursor = idx - 1
                                    while (cursor >= 0) {
                                        val prev = document.blocks[cursor] as? DocxBlock.Paragraph
                                        if (prev?.listType == DocxListType.NUMBERED) {
                                            listNum++
                                            cursor--
                                        } else break
                                    }
                                    Text(
                                        text = "$listNum. ",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = size,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                DocxListType.NONE -> {}
                            }
                            BasicTextField(
                                value = block.text,
                                onValueChange = { txt -> updateParagraph(idx) { it.copy(text = txt) } },
                                textStyle = TextStyle(
                                    fontFamily = if (block.headingLevel in 1..2) MaterialTheme.typography.titleLarge.fontFamily else LiterataSerif,
                                    fontSize = size,
                                    lineHeight = (size.value * 1.48f).sp,
                                    fontWeight = weight,
                                    fontStyle = style,
                                    textDecoration = decoration,
                                    textAlign = textAlign,
                                    color = fgColor
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { if (it.isFocused) focusedIndex = idx }
                            )
                            if (isFocused && document.blocks.size > 1) {
                                IconButton(
                                    onClick = { removeBlock(idx) },
                                    modifier = Modifier.padding(start = 2.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = s.delete,
                                        tint = tokens.readerMutedText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    is DocxBlock.Table -> {
                        Surface(
                            color = tokens.readerSurface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, tokens.readerDivider, RoundedCornerShape(12.dp))
                                .clickable { focusedIndex = idx }
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                    block.rows.forEachIndexed { rIdx, row ->
                                        Row {
                                            row.forEachIndexed { cIdx, cellText ->
                                                BasicTextField(
                                                    value = cellText,
                                                    onValueChange = { updatedText ->
                                                        val newRows = block.rows.mapIndexed { ri, rr ->
                                                            if (ri != rIdx) rr else rr.mapIndexed { ci, cc ->
                                                                if (ci != cIdx) cc else updatedText
                                                            }
                                                        }
                                                        updateTable(idx, newRows)
                                                    },
                                                    textStyle = TextStyle(
                                                        color = tokens.readerText,
                                                        fontWeight = if (rIdx == 0) FontWeight.Bold else FontWeight.Normal,
                                                        fontSize = 13.sp
                                                    ),
                                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                    modifier = Modifier
                                                        .width(120.dp)
                                                        .background(if (rIdx == 0) tokens.gridHeaderBackground else Color.Transparent)
                                                        .border(0.5.dp, tokens.readerDivider)
                                                        .padding(8.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        val cols = block.rows.firstOrNull()?.size ?: 2
                                        updateTable(idx, block.rows + listOf(List(cols) { "" }))
                                    }) { Text(s.docxAddRow) }
                                    TextButton(onClick = {
                                        updateTable(idx, block.rows.map { it + "" })
                                    }) { Text(s.docxAddCol) }
                                    Spacer(Modifier.weight(1f))
                                    if (document.blocks.size > 1) {
                                        IconButton(onClick = { removeBlock(idx) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = s.delete, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Insert block actions
            item {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = tokens.readerSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, tokens.readerDivider, RoundedCornerShape(12.dp))
                            .clickable { addBlock(DocxBlock.Paragraph(text = "")) }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                            Text(s.docxAddParagraph, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Surface(
                        color = tokens.readerSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, tokens.readerDivider, RoundedCornerShape(12.dp))
                            .clickable { addBlock(DocxBlock.Paragraph(text = "", headingLevel = 2, bold = true)) }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Title, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                            Text(s.docxAddHeading, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Surface(
                        color = tokens.readerSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, tokens.readerDivider, RoundedCornerShape(12.dp))
                            .clickable {
                                addBlock(
                                    DocxBlock.Table(
                                        rows = listOf(listOf(s.columnLabel(1), s.columnLabel(2)), listOf("", ""))
                                    )
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.TableChart, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                            Text(s.docxAddTable, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Bottom Stats Bar
        val words = document.wordCount()
        val chars = document.charCount()
        val readMin = max(1, (words + 199) / 200)
        HorizontalDivider(color = tokens.readerDivider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.readerSurface)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${s.words(words)} • ${s.chars(chars)}",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.readerMutedText
            )
            Text(
                text = s.readMinutes(readMin),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.readerMutedText
            )
        }
    }
}

private fun replaceDocxLocaleAware(
    source: String,
    needle: String,
    replacement: String,
    locale: Locale
): String {
    if (needle.isEmpty()) return source
    val lowerSource = source.lowercase(locale)
    val lowerNeedle = needle.lowercase(locale)
    val sb = StringBuilder(source.length)
    var cursor = 0
    var idx = lowerSource.indexOf(lowerNeedle, cursor)
    while (idx >= 0 && idx + lowerNeedle.length <= source.length) {
        sb.append(source, cursor, idx)
        sb.append(replacement)
        cursor = idx + lowerNeedle.length
        idx = lowerSource.indexOf(lowerNeedle, cursor)
    }
    if (cursor < source.length) sb.append(source, cursor, source.length)
    return sb.toString()
}
