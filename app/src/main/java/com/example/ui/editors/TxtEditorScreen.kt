package com.example.ui.editors

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LiterataSerif
import com.example.ui.theme.LocalFolioTokens
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun TxtEditorScreen(
    text: String,
    encoding: String,
    defaultFontSizeSp: Float,
    onChange: (String) -> Unit
) {
    val s = LocalAppStrings.current
    val tokens = LocalFolioTokens.current
    val locale = remember(s.language) {
        if (s.language == AppLanguage.TR) Locale("tr", "TR") else Locale.ENGLISH
    }
    var showLineNumbers by remember { mutableStateOf(false) }
    var useMonospace by remember { mutableStateOf(false) }
    var fontSize by remember { mutableFloatStateOf(defaultFontSizeSp) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }
    var activeMatchIdx by remember { mutableIntStateOf(0) }
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val lineStartOffsets = remember(text) {
        buildList {
            add(0)
            for (i in text.indices) {
                if (text[i] == '\n') add(i + 1)
            }
        }
    }
    val lineCount = lineStartOffsets.size
    val wordCount = remember(text) { text.split(Regex("\\s+")).count { it.isNotBlank() } }

    val matchRanges = remember(text, findQuery, matchCase, locale) {
        if (findQuery.isEmpty()) emptyList()
        else findLocaleAwareRanges(text, findQuery, matchCase, locale)
    }
    val safeMatchIdx = if (matchRanges.isEmpty()) 0 else activeMatchIdx.coerceIn(0, matchRanges.lastIndex)

    val vScroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    fun scrollToMatch(idx: Int) {
        val range = matchRanges.getOrNull(idx) ?: return
        val layout = textLayoutResult ?: return
        val line = layout.getLineForOffset(range.first.coerceIn(0, text.length))
        val targetY = layout.getLineTop(line).roundToInt().coerceAtLeast(0)
        scope.launch { vScroll.animateScrollTo(targetY) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.readerBackground)
    ) {
        // Toolbar
        Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = showLineNumbers,
                    onClick = { showLineNumbers = !showLineNumbers },
                    leadingIcon = { Icon(Icons.Rounded.FormatListNumbered, null, modifier = Modifier.size(16.dp)) },
                    label = { Text(s.txtLineNumbers) }
                )
                FilterChip(
                    selected = useMonospace,
                    onClick = { useMonospace = !useMonospace },
                    leadingIcon = { Icon(Icons.Rounded.Code, null, modifier = Modifier.size(16.dp)) },
                    label = { Text(s.txtMonospace) }
                )
                IconButton(onClick = { fontSize = (fontSize - 1f).coerceAtLeast(11f) }) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Smaller")
                }
                Text("${fontSize.toInt()}sp", style = MaterialTheme.typography.labelMedium, color = tokens.readerText)
                IconButton(onClick = { fontSize = (fontSize + 1f).coerceAtMost(28f) }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Larger")
                }
                IconButton(onClick = { showFindBar = !showFindBar }) {
                    Icon(Icons.Rounded.FindReplace, contentDescription = s.find)
                }
            }
        }
        HorizontalDivider(color = tokens.readerDivider)

        AnimatedVisibility(visible = showFindBar) {
            Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = {
                                findQuery = it
                                activeMatchIdx = 0
                            },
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = matchCase,
                                onClick = {
                                    matchCase = !matchCase
                                    activeMatchIdx = 0
                                },
                                label = { Text(s.matchCase) }
                            )
                            if (findQuery.isNotEmpty()) {
                                Text(
                                    text = if (matchRanges.isEmpty()) s.noMatches else "${safeMatchIdx + 1}/${matchRanges.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.readerMutedText
                                )
                            }
                            if (matchRanges.size > 1) {
                                IconButton(onClick = {
                                    val prev = if (safeMatchIdx == 0) matchRanges.lastIndex else safeMatchIdx - 1
                                    activeMatchIdx = prev
                                    scrollToMatch(prev)
                                }) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match")
                                }
                                IconButton(onClick = {
                                    val next = (safeMatchIdx + 1) % matchRanges.size
                                    activeMatchIdx = next
                                    scrollToMatch(next)
                                }) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match")
                                }
                            }
                        }
                        Button(
                            enabled = matchRanges.isNotEmpty(),
                            onClick = {
                                onChange(replaceLocaleAware(text, matchRanges, replaceQuery))
                                activeMatchIdx = 0
                            }
                        ) { Text(s.replaceAll) }
                    }
                }
            }
        }

        val fontFamily = if (useMonospace) JetBrainsMono else LiterataSerif
        val lineHeight = (fontSize * 1.55f).sp
        val gutterWidthDp = with(LocalDensity.current) {
            ((lineCount.toString().length.coerceAtLeast(2)) * fontSize * 0.68f + 12f).dp
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(vScroll)
                .padding(horizontal = 14.dp, vertical = 16.dp)
        ) {
            if (showLineNumbers) {
                Box(
                    modifier = Modifier
                        .width(gutterWidthDp)
                        .padding(end = 8.dp)
                ) {
                    val layout = textLayoutResult
                    if (layout != null && layout.layoutInput.text.text == text) {
                        lineStartOffsets.forEachIndexed { idx, charOffset ->
                            val clamped = charOffset.coerceIn(0, text.length)
                            val visualLine = layout.getLineForOffset(clamped)
                            val yPx = layout.getLineTop(visualLine).roundToInt()
                            Text(
                                text = "${idx + 1}",
                                style = TextStyle(
                                    fontFamily = JetBrainsMono,
                                    fontSize = fontSize.sp,
                                    lineHeight = lineHeight,
                                    color = tokens.readerMutedText.copy(alpha = 0.65f),
                                    textAlign = TextAlign.End
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset { IntOffset(0, yPx) }
                            )
                        }
                    } else {
                        Text(
                            text = (1..lineCount).joinToString("\n"),
                            style = TextStyle(
                                fontFamily = JetBrainsMono,
                                fontSize = fontSize.sp,
                                lineHeight = lineHeight,
                                color = tokens.readerMutedText.copy(alpha = 0.65f),
                                textAlign = TextAlign.End
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            BasicTextField(
                value = text,
                onValueChange = onChange,
                onTextLayout = { textLayoutResult = it },
                textStyle = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = fontSize.sp,
                    lineHeight = lineHeight,
                    color = tokens.readerText
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f)
            )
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
                text = "${s.lines(lineCount)} • ${s.words(wordCount)} • ${s.chars(text.length)}",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.readerMutedText
            )
            Text(
                text = encoding,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private fun findLocaleAwareRanges(
    haystack: String,
    needle: String,
    matchCase: Boolean,
    locale: Locale
): List<IntRange> {
    if (needle.isEmpty()) return emptyList()
    if (matchCase) {
        val result = mutableListOf<IntRange>()
        var idx = haystack.indexOf(needle, 0)
        while (idx >= 0) {
            result.add(idx until idx + needle.length)
            idx = haystack.indexOf(needle, idx + needle.length)
        }
        return result
    }
    val lowerHay = haystack.lowercase(locale)
    val lowerNeedle = needle.lowercase(locale)
    val result = mutableListOf<IntRange>()
    var idx = lowerHay.indexOf(lowerNeedle, 0)
    while (idx >= 0 && idx + lowerNeedle.length <= haystack.length) {
        result.add(idx until idx + lowerNeedle.length)
        idx = lowerHay.indexOf(lowerNeedle, idx + lowerNeedle.length)
    }
    return result
}

private fun replaceLocaleAware(
    source: String,
    ranges: List<IntRange>,
    replacement: String
): String {
    if (ranges.isEmpty()) return source
    val sb = StringBuilder(source.length)
    var cursor = 0
    for (range in ranges) {
        if (range.first < cursor) continue
        sb.append(source, cursor, range.first)
        sb.append(replacement)
        cursor = range.last + 1
    }
    if (cursor < source.length) sb.append(source, cursor, source.length)
    return sb.toString()
}
