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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MarkdownBlock
import com.example.engine.MarkdownEngine
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LiterataSerif
import com.example.ui.theme.LocalFolioTokens

@Composable
fun MarkdownEditorScreen(
    markdown: String,
    defaultFontSizeSp: Float,
    onChange: (String) -> Unit,
    onExportPdf: () -> Unit
) {
    val s = LocalAppStrings.current
    val tokens = LocalFolioTokens.current
    var mode by remember { mutableIntStateOf(1) } // 0=Edit, 1=Preview, 2=Split
    var editorValue by remember { mutableStateOf(TextFieldValue(markdown, TextRange(markdown.length))) }

    // Keep editorValue synced if parent changes markdown externally (undo/redo/checklist toggle)
    LaunchedEffect(markdown) {
        if (editorValue.text != markdown) {
            val safeCursor = editorValue.selection.end.coerceIn(0, markdown.length)
            editorValue = TextFieldValue(markdown, TextRange(safeCursor))
        }
    }

    val blocks = remember(markdown) { MarkdownEngine.parse(markdown) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.readerBackground)
    ) {
        // Mode Switcher Bar
        Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    val labels = listOf(s.editMode, s.previewMode, s.splitMode)
                    labels.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = mode == idx,
                            onClick = { mode = idx },
                            shape = SegmentedButtonDefaults.itemShape(idx, labels.size)
                        ) { Text(label, maxLines = 1) }
                    }
                }
                IconButton(onClick = onExportPdf) {
                    Icon(
                        Icons.Rounded.PictureAsPdf,
                        contentDescription = s.mdExportPdf,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Quick Insert Ribbon (for Edit / Split)
        if (mode == 0 || mode == 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.readerSurface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val snippets = listOf(
                    "H1" to "\n# ",
                    "H2" to "\n## ",
                    "B" to "**bold**",
                    "I" to "*italic*",
                    "Task" to "\n- [ ] ",
                    "Quote" to "\n> ",
                    "Code" to "\n```\n\n```\n",
                    "Table" to "\n| A | B |\n| --- | --- |\n| 1 | 2 |\n"
                )
                snippets.forEach { (label, snippet) ->
                    TextButton(onClick = {
                        val cur = editorValue
                        val start = cur.selection.min.coerceIn(0, cur.text.length)
                        val end = cur.selection.max.coerceIn(0, cur.text.length)
                        val updated = cur.text.replaceRange(start, end, snippet)
                        val nextCursor = (start + snippet.length).coerceIn(0, updated.length)
                        editorValue = TextFieldValue(updated, TextRange(nextCursor))
                        onChange(updated)
                    }) {
                        Text(label, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        HorizontalDivider(color = tokens.readerDivider)

        when (mode) {
            0 -> MarkdownRawEditor(
                value = editorValue,
                onValueChange = { next ->
                    editorValue = next
                    if (next.text != markdown) onChange(next.text)
                },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            1 -> MarkdownPreview(
                blocks = blocks,
                fontSizeSp = defaultFontSizeSp,
                onToggleChecklist = { lineIdx ->
                    onChange(MarkdownEngine.toggleChecklistLine(markdown, lineIdx))
                },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            else -> Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                MarkdownRawEditor(
                    value = editorValue,
                    onValueChange = { next ->
                        editorValue = next
                        if (next.text != markdown) onChange(next.text)
                    },
                    modifier = Modifier.weight(0.45f).fillMaxWidth()
                )
                HorizontalDivider(color = tokens.readerDivider, thickness = 2.dp)
                MarkdownPreview(
                    blocks = blocks,
                    fontSizeSp = defaultFontSizeSp,
                    onToggleChecklist = { lineIdx ->
                        onChange(MarkdownEngine.toggleChecklistLine(markdown, lineIdx))
                    },
                    modifier = Modifier.weight(0.55f).fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun MarkdownRawEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    Box(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(
                fontFamily = JetBrainsMono,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                color = tokens.readerText
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun MarkdownPreview(
    blocks: List<MarkdownBlock>,
    fontSizeSp: Float,
    onToggleChecklist: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val sz = when (block.level) {
                        1 -> fontSizeSp + 10f
                        2 -> fontSizeSp + 6f
                        3 -> fontSizeSp + 3f
                        else -> fontSizeSp + 1f
                    }
                    Text(
                        text = styledInline(block.text, MaterialTheme.colorScheme.primary, tokens.codeBackground),
                        fontSize = sz.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.readerText,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    if (block.level == 1) HorizontalDivider(color = tokens.readerDivider)
                }
                is MarkdownBlock.Paragraph -> Text(
                    text = styledInline(block.text, MaterialTheme.colorScheme.primary, tokens.codeBackground),
                    fontFamily = LiterataSerif,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.55f).sp,
                    color = tokens.readerText
                )
                is MarkdownBlock.BulletItem -> Row {
                    Text("•  ", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text(
                        text = styledInline(block.text, MaterialTheme.colorScheme.primary, tokens.codeBackground),
                        fontSize = fontSizeSp.sp,
                        color = tokens.readerText,
                        modifier = Modifier.weight(1f)
                    )
                }
                is MarkdownBlock.NumberedItem -> Row {
                    Text("${block.number}. ", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text(
                        text = styledInline(block.text, MaterialTheme.colorScheme.primary, tokens.codeBackground),
                        fontSize = fontSizeSp.sp,
                        color = tokens.readerText,
                        modifier = Modifier.weight(1f)
                    )
                }
                is MarkdownBlock.ChecklistItem -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleChecklist(block.lineIndex) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (block.checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                        contentDescription = null,
                        tint = if (block.checked) MaterialTheme.colorScheme.primary else tokens.readerMutedText,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = styledInline(block.text, MaterialTheme.colorScheme.primary, tokens.codeBackground),
                        fontSize = fontSizeSp.sp,
                        textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (block.checked) tokens.readerMutedText else tokens.readerText
                    )
                }
                is MarkdownBlock.Blockquote -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.readerSurface, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(24.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = styledInline(block.text, MaterialTheme.colorScheme.primary, tokens.codeBackground),
                        fontFamily = LiterataSerif,
                        fontStyle = FontStyle.Italic,
                        fontSize = fontSizeSp.sp,
                        color = tokens.readerMutedText
                    )
                }
                is MarkdownBlock.CodeBlock -> Surface(
                    color = tokens.codeBackground,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, tokens.readerDivider, RoundedCornerShape(10.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        if (block.language.isNotBlank()) {
                            Text(
                                text = block.language.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(4.dp))
                        }
                        Text(
                            text = block.code,
                            fontFamily = JetBrainsMono,
                            fontSize = 13.sp,
                            color = tokens.readerText
                        )
                    }
                }
                is MarkdownBlock.Table -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .border(1.dp, tokens.readerDivider, RoundedCornerShape(8.dp))
                ) {
                    Row(modifier = Modifier.background(tokens.gridHeaderBackground)) {
                        block.headers.forEach { h ->
                            Text(
                                text = styledInline(h, MaterialTheme.colorScheme.primary, tokens.codeBackground),
                                fontWeight = FontWeight.Bold,
                                color = tokens.readerText,
                                modifier = Modifier
                                    .width(120.dp)
                                    .border(0.5.dp, tokens.readerDivider)
                                    .padding(8.dp)
                            )
                        }
                    }
                    block.rows.forEach { r ->
                        Row {
                            r.forEach { c ->
                                Text(
                                    text = styledInline(c, MaterialTheme.colorScheme.primary, tokens.codeBackground),
                                    color = tokens.readerText,
                                    modifier = Modifier
                                        .width(120.dp)
                                        .border(0.5.dp, tokens.readerDivider)
                                        .padding(8.dp)
                                )
                            }
                        }
                    }
                }
                MarkdownBlock.Divider -> HorizontalDivider(
                    color = tokens.readerDivider,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }
}

private fun styledInline(
    raw: String,
    accent: androidx.compose.ui.graphics.Color,
    codeBg: androidx.compose.ui.graphics.Color
): AnnotatedString = buildAnnotatedString {
    val pattern = Regex("(!\\[([^\\]]*)\\]\\(([^)]+)\\)|\\[([^\\]]+)\\]\\(([^)]+)\\)|\\*\\*(.+?)\\*\\*|\\*(.+?)\\*|`([^`]+)`|~~(.+?)~~)")
    var cursor = 0
    for (match in pattern.findAll(raw)) {
        if (match.range.first > cursor) {
            append(raw.substring(cursor, match.range.first))
        }
        val imageAlt = match.groups[2]?.value
        val linkText = match.groups[4]?.value
        val boldText = match.groups[6]?.value
        val italicText = match.groups[7]?.value
        val codeText = match.groups[8]?.value
        val strikeText = match.groups[9]?.value
        when {
            imageAlt != null -> {
                val start = length
                append("[${imageAlt.ifBlank { "Image" }}]")
                addStyle(SpanStyle(fontStyle = FontStyle.Italic, color = accent, background = codeBg), start, length)
            }
            linkText != null -> {
                val start = length
                append(linkText)
                addStyle(SpanStyle(color = accent, textDecoration = TextDecoration.Underline), start, length)
            }
            boldText != null -> {
                val start = length
                append(boldText)
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
            }
            italicText != null -> {
                val start = length
                append(italicText)
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
            }
            codeText != null -> {
                val start = length
                append(codeText)
                addStyle(SpanStyle(fontFamily = JetBrainsMono, background = codeBg, color = accent), start, length)
            }
            strikeText != null -> {
                val start = length
                append(strikeText)
                addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, length)
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) append(raw.substring(cursor))
}
