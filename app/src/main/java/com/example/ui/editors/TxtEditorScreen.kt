package com.example.ui.editors

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatListNumbered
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LiterataSerif
import com.example.ui.theme.LocalFolioTokens

@Composable
fun TxtEditorScreen(
    text: String,
    encoding: String,
    defaultFontSizeSp: Float,
    onChange: (String) -> Unit
) {
    val s = LocalAppStrings.current
    val tokens = LocalFolioTokens.current
    var showLineNumbers by remember { mutableStateOf(false) }
    var useMonospace by remember { mutableStateOf(false) }
    var fontSize by remember { mutableFloatStateOf(defaultFontSizeSp) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }

    val lineCount = remember(text) { if (text.isEmpty()) 1 else text.count { it == '\n' } + 1 }
    val wordCount = remember(text) { text.split(Regex("\\s+")).count { it.isNotBlank() } }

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
                        onClick = { onChange(text.replace(findQuery, replaceQuery, ignoreCase = true)) },
                        modifier = Modifier.align(Alignment.End)
                    ) { Text(s.replaceAll) }
                }
            }
        }

        val vScroll = rememberScrollState()
        val fontFamily = if (useMonospace) JetBrainsMono else LiterataSerif
        val lineHeight = (fontSize * 1.55f).sp

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(vScroll)
                .padding(horizontal = 14.dp, vertical = 16.dp)
        ) {
            if (showLineNumbers) {
                val gutterText = remember(lineCount) { (1..lineCount).joinToString("\n") }
                Text(
                    text = gutterText,
                    style = TextStyle(
                        fontFamily = JetBrainsMono,
                        fontSize = fontSize.sp,
                        lineHeight = lineHeight,
                        color = tokens.readerMutedText.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
            BasicTextField(
                value = text,
                onValueChange = onChange,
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
