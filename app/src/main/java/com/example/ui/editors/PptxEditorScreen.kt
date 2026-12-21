package com.example.ui.editors

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PptxPresentation
import com.example.data.model.PptxSlide
import com.example.data.model.SlideTheme
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.LocalFolioTokens

@Composable
fun PptxEditorScreen(
    presentation: PptxPresentation,
    initialSlideIndex: Int,
    onProgress: (slideIdx: Int, total: Int) -> Unit,
    onChange: (PptxPresentation) -> Unit
) {
    val s = LocalAppStrings.current
    val tokens = LocalFolioTokens.current
    var activeIndex by remember { mutableIntStateOf(initialSlideIndex.coerceIn(0, (presentation.slides.size - 1).coerceAtLeast(0))) }
    var playMode by remember { mutableStateOf(false) }

    val safeIdx = activeIndex.coerceIn(0, (presentation.slides.size - 1).coerceAtLeast(0))
    val slide = presentation.slides[safeIdx]

    LaunchedEffect(safeIdx, presentation.slides.size) {
        onProgress(safeIdx, presentation.slides.size)
    }

    fun updateSlide(transform: (PptxSlide) -> PptxSlide) {
        val next = presentation.slides.mapIndexed { idx, sl -> if (idx == safeIdx) transform(sl) else sl }
        onChange(presentation.copy(slides = next))
    }

    if (playMode) {
        BackHandler { playMode = false }
        val pagerState = rememberPagerState(initialPage = safeIdx, pageCount = { presentation.slides.size })
        var showNotes by remember { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val pSlide = presentation.slides[page]
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SlideCanvas(
                        slide = pSlide,
                        slideNumber = page + 1,
                        totalSlides = presentation.slides.size,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = CircleShape
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${presentation.slides.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
                IconButton(onClick = { showNotes = !showNotes }) {
                    Icon(Icons.AutoMirrored.Rounded.Notes, contentDescription = s.speakerNotes, tint = Color.White)
                }
                IconButton(onClick = { playMode = false }) {
                    Icon(Icons.Rounded.Close, contentDescription = s.close, tint = Color.White)
                }
            }

            if (showNotes) {
                Surface(
                    color = Color.Black.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        text = presentation.slides[pagerState.currentPage].notes.ifBlank { s.speakerNotesHint },
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.readerBackground)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Slide Preview
            SlideCanvas(
                slide = slide,
                slideNumber = safeIdx + 1,
                totalSlides = presentation.slides.size,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )

            // Quick Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { playMode = true },
                    modifier = Modifier.testTag("pptx_present_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.present)
                }
                IconButton(onClick = {
                    if (safeIdx > 0) {
                        val list = presentation.slides.toMutableList()
                        val item = list.removeAt(safeIdx)
                        list.add(safeIdx - 1, item)
                        activeIndex = safeIdx - 1
                        onChange(presentation.copy(slides = list))
                    }
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.moveUp)
                }
                IconButton(onClick = {
                    if (safeIdx < presentation.slides.lastIndex) {
                        val list = presentation.slides.toMutableList()
                        val item = list.removeAt(safeIdx)
                        list.add(safeIdx + 1, item)
                        activeIndex = safeIdx + 1
                        onChange(presentation.copy(slides = list))
                    }
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = s.moveDown)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    val copy = slide.copy(id = java.util.UUID.randomUUID().toString())
                    val list = presentation.slides.toMutableList()
                    list.add(safeIdx + 1, copy)
                    activeIndex = safeIdx + 1
                    onChange(presentation.copy(slides = list))
                }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = s.duplicateSlide)
                }
                IconButton(
                    enabled = presentation.slides.size > 1,
                    onClick = {
                        val list = presentation.slides.toMutableList().apply { removeAt(safeIdx) }
                        activeIndex = (safeIdx - 1).coerceAtLeast(0)
                        onChange(presentation.copy(slides = list))
                    }
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = s.deleteSlide)
                }
            }

            // Theme Picker
            Text(s.slideTheme, style = MaterialTheme.typography.labelLarge, color = tokens.readerMutedText)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SlideTheme.entries.forEach { th ->
                    val selected = slide.theme == th
                    Surface(
                        color = Color(th.bgHex),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else tokens.readerDivider,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { updateSlide { it.copy(theme = th) } }
                    ) {
                        Text(
                            text = if (s.language == AppLanguage.TR) th.displayTr else th.displayEn,
                            color = Color(th.titleHex),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // Editor fields
            OutlinedTextField(
                value = slide.title,
                onValueChange = { t -> updateSlide { it.copy(title = t) } },
                label = { Text(s.slideTitleHint) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = slide.bullets.joinToString("\n"),
                onValueChange = { raw ->
                    updateSlide { it.copy(bullets = raw.split("\n")) }
                },
                label = { Text(s.slideBodyHint) },
                minLines = 4,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = slide.notes,
                onValueChange = { n -> updateSlide { it.copy(notes = n) } },
                label = { Text(s.speakerNotes) },
                placeholder = { Text(s.speakerNotesHint) },
                minLines = 2,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Slide Thumbnail Strip
        Surface(
            color = tokens.readerSurface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                presentation.slides.forEachIndexed { idx, sl ->
                    val selected = idx == safeIdx
                    Surface(
                        color = Color(sl.theme.bgHex),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .width(96.dp)
                            .height(58.dp)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else tokens.readerDivider,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { activeIndex = idx }
                    ) {
                        Column(
                            modifier = Modifier.padding(6.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = sl.title.ifBlank { "${idx + 1}" },
                                color = Color(sl.theme.titleHex),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${idx + 1}",
                                color = Color(sl.theme.accentHex),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            val newSlide = PptxSlide(
                                title = "${s.slides} ${presentation.slides.size + 1}",
                                bullets = listOf(""),
                                theme = slide.theme
                            )
                            onChange(presentation.copy(slides = presentation.slides + newSlide))
                            activeIndex = presentation.slides.size
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, contentDescription = s.addSlide, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun SlideCanvas(
    slide: PptxSlide,
    slideNumber: Int,
    totalSlides: Int,
    modifier: Modifier = Modifier
) {
    val bg = Color(slide.theme.bgHex)
    val titleColor = Color(slide.theme.titleHex)
    val bodyColor = Color(slide.theme.bodyHex)
    val accent = Color(slide.theme.accentHex)

    Surface(
        color = bg,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 4.dp,
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(accent)
                    .align(Alignment.TopCenter)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = slide.title.ifBlank { "—" },
                    color = titleColor,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                slide.bullets.filter { it.isNotBlank() }.take(6).forEach { line ->
                    Row(modifier = Modifier.padding(vertical = 2.dp)) {
                        Text(text = "• ", color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            text = line,
                            color = bodyColor,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Text(
                text = "$slideNumber / $totalSlides",
                color = bodyColor.copy(alpha = 0.65f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            )
        }
    }
}
