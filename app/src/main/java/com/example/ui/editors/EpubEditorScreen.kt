package com.example.ui.editors

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentNoteEntity
import com.example.data.model.EpubBook
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.LiterataSerif
import com.example.ui.theme.LocalFolioTokens
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpubEditorScreen(
    book: EpubBook,
    initialChapter: Int,
    defaultFontSizeSp: Float,
    notes: List<DocumentNoteEntity>,
    onAddNote: (chapterIndex: Int, chapterTitle: String, text: String) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onProgress: (chapterIndex: Int, total: Int) -> Unit,
    onChange: (EpubBook) -> Unit
) {
    val s = LocalAppStrings.current
    val tokens = LocalFolioTokens.current
    val safeCount = book.chapters.size.coerceAtLeast(1)
    var chapterIndex by remember { mutableIntStateOf(initialChapter.coerceIn(0, safeCount - 1)) }
    var fontSize by remember { mutableFloatStateOf(defaultFontSizeSp.coerceIn(13f, 26f)) }
    var lineHeightMultiplier by remember { mutableFloatStateOf(1.62f) }
    var editMode by remember { mutableStateOf(false) }

    var showToc by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var showTypography by remember { mutableStateOf(false) }

    val chapter = book.chapters[chapterIndex.coerceIn(0, safeCount - 1)]

    LaunchedEffect(chapterIndex, safeCount) {
        onProgress(chapterIndex, safeCount)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.readerBackground)
    ) {
        // Chapter Toolbar
        Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showToc = true }) {
                    Icon(Icons.AutoMirrored.Rounded.List, contentDescription = s.epubToc)
                }
                Text(
                    text = s.epubChapter(chapterIndex + 1, safeCount),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.readerText,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = { showTypography = true }) {
                    Icon(Icons.Rounded.FormatSize, contentDescription = s.epubTypography)
                }
                IconButton(onClick = { showNotes = true }) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = s.epubNotes)
                }
                IconButton(onClick = { editMode = !editMode }) {
                    Icon(
                        if (editMode) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.Edit,
                        contentDescription = if (editMode) s.readMode else s.epubEditChapter,
                        tint = if (editMode) MaterialTheme.colorScheme.primary else tokens.readerText
                    )
                }
            }
        }
        HorizontalDivider(color = tokens.readerDivider)

        // Reader / Chapter Editor
        if (editMode) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = chapter.title,
                    onValueChange = { t ->
                        val updated = book.chapters.mapIndexed { i, c -> if (i == chapterIndex) c.copy(title = t) else c }
                        onChange(book.copy(chapters = updated))
                    },
                    label = { Text(s.slideTitleHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = chapter.text,
                    onValueChange = { txt ->
                        val updated = book.chapters.mapIndexed { i, c -> if (i == chapterIndex) c.copy(text = txt) else c }
                        onChange(book.copy(chapters = updated))
                    },
                    minLines = 16,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            val scrollState = rememberScrollState()
            LaunchedEffect(chapterIndex) { scrollState.scrollTo(0) }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp, vertical = 22.dp)
            ) {
                if (book.author.isNotBlank() && chapterIndex == 0) {
                    Text(
                        text = book.author.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.2.sp
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    text = chapter.title,
                    fontFamily = LiterataSerif,
                    fontSize = (fontSize + 7f).sp,
                    lineHeight = ((fontSize + 7f) * 1.3f).sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.readerText
                )
                Spacer(Modifier.height(18.dp))
                val paragraphs = remember(chapter.text) {
                    chapter.text.split(Regex("\n\\s*\n")).map { it.trim() }.filter { it.isNotEmpty() }
                }
                paragraphs.forEach { para ->
                    Text(
                        text = para,
                        fontFamily = LiterataSerif,
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize * lineHeightMultiplier).sp,
                        color = tokens.readerText,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        // Bottom Chapter Scrubber
        HorizontalDivider(color = tokens.readerDivider)
        Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(enabled = chapterIndex > 0, onClick = { chapterIndex-- }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous chapter")
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = chapter.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.readerMutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (safeCount > 1) {
                        Slider(
                            value = chapterIndex.toFloat(),
                            onValueChange = { chapterIndex = it.toInt().coerceIn(0, safeCount - 1) },
                            valueRange = 0f..(safeCount - 1).toFloat(),
                            steps = (safeCount - 2).coerceAtLeast(0),
                            modifier = Modifier.height(20.dp)
                        )
                    }
                }
                IconButton(enabled = chapterIndex < safeCount - 1, onClick = { chapterIndex++ }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next chapter")
                }
            }
        }
    }

    if (showToc) {
        ModalBottomSheet(onDismissRequest = { showToc = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Text(s.epubToc, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(book.chapters) { idx, ch ->
                        val active = idx == chapterIndex
                        Surface(
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    chapterIndex = idx
                                    showToc = false
                                }
                        ) {
                            Text(
                                text = "${idx + 1}. ${ch.title}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTypography) {
        ModalBottomSheet(onDismissRequest = { showTypography = false }) {
            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
                Text(s.epubTypography, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(14.dp))
                Text("${s.settingsFontSize}: ${fontSize.roundToInt()} sp")
                Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 13f..26f)
                Spacer(Modifier.height(8.dp))
                Text("${s.epubLineHeight}: ${String.format(Locale.US, "%.2f", lineHeightMultiplier)}")
                Slider(value = lineHeightMultiplier, onValueChange = { lineHeightMultiplier = it }, valueRange = 1.25f..2.1f)
            }
        }
    }

    if (showNotes) {
        var newNote by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showNotes = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(s.epubNotes, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = newNote,
                    onValueChange = { newNote = it },
                    label = { Text(s.epubNoteHint) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    enabled = newNote.isNotBlank(),
                    onClick = {
                        onAddNote(chapterIndex, chapter.title, newNote)
                        newNote = ""
                    },
                    modifier = Modifier.align(Alignment.End)
                ) { Text(s.epubAddNote) }
                Spacer(Modifier.height(12.dp))
                if (notes.isEmpty()) {
                    Text(
                        text = s.epubNoNotes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(220.dp)
                    ) {
                        items(notes, key = { it.id }) { note ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = note.sectionTitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(note.noteText, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    IconButton(onClick = { onDeleteNote(note.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = s.delete, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
