package com.example.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DocumentFormat
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.AmoledOnSurface
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkOnSurface
import com.example.ui.theme.PaperBackground
import com.example.ui.theme.PaperOnSurface
import com.example.ui.theme.ReadingThemeMode
import com.example.ui.theme.SepiaBackground
import com.example.ui.theme.SepiaOnSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun DocumentFormat.icon(): ImageVector = when (this) {
    DocumentFormat.DOCX -> Icons.Rounded.Description
    DocumentFormat.XLSX -> Icons.Rounded.TableChart
    DocumentFormat.PPTX -> Icons.Rounded.Slideshow
    DocumentFormat.PDF -> Icons.Rounded.PictureAsPdf
    DocumentFormat.EPUB -> Icons.Rounded.AutoStories
    DocumentFormat.TXT -> Icons.AutoMirrored.Rounded.TextSnippet
    DocumentFormat.CSV -> Icons.Rounded.TableView
    DocumentFormat.MD -> Icons.Rounded.Code
}

fun DocumentFormat.label(lang: AppLanguage): String =
    if (lang == AppLanguage.TR) displayNameTr else displayNameEn

@Composable
fun FormatIconBadge(
    format: DocumentFormat,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(format.accentColor.copy(alpha = 0.13f))
            .border(1.dp, format.accentColor.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = format.icon(),
            contentDescription = format.badge,
            tint = format.accentColor,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

@Composable
fun FormatPill(
    format: DocumentFormat,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = format.accentColor.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = format.badge,
            style = MaterialTheme.typography.labelSmall,
            color = format.accentColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
fun ReadingModeSelectorStrip(
    current: ReadingThemeMode,
    onSelect: (ReadingThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val items = listOf(
        Triple(ReadingThemeMode.LIGHT, s.themeLight, PaperBackground to PaperOnSurface),
        Triple(ReadingThemeMode.SEPIA, s.themeSepia, SepiaBackground to SepiaOnSurface),
        Triple(ReadingThemeMode.DARK, s.themeDark, DarkBackground to DarkOnSurface),
        Triple(ReadingThemeMode.AMOLED, s.themeAmoled, AmoledBackground to AmoledOnSurface)
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for ((mode, label, colors) in items) {
            val selected = mode == current
            val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            val borderWidth = if (selected) 2.dp else 1.dp
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.first)
                    .border(borderWidth, borderColor, RoundedCornerShape(14.dp))
                    .clickable { onSelect(mode) }
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(colors.second.copy(alpha = 0.16f))
                        .border(1.dp, colors.second.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aa",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.second,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.second,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1.0) return "$bytes B"
    val mb = kb / 1024.0
    if (mb < 1.0) return String.format(Locale.US, "%.1f KB", kb)
    return String.format(Locale.US, "%.2f MB", mb)
}

fun formatRelativeDate(timestamp: Long, lang: AppLanguage): String {
    if (timestamp <= 0L) return ""
    val diff = System.currentTimeMillis() - timestamp
    val min = diff / 60_000L
    val hrs = min / 60L
    val days = hrs / 24L
    return when {
        min < 1 -> if (lang == AppLanguage.TR) "Az önce" else "Just now"
        min < 60 -> if (lang == AppLanguage.TR) "$min dk önce" else "${min}m ago"
        hrs < 24 -> if (lang == AppLanguage.TR) "$hrs sa önce" else "${hrs}h ago"
        days < 7 -> if (lang == AppLanguage.TR) "$days gün önce" else "${days}d ago"
        else -> SimpleDateFormat("dd MMM yyyy", if (lang == AppLanguage.TR) Locale.forLanguageTag("tr-TR") else Locale.US).format(Date(timestamp))
    }
}

fun launchShareChooser(context: Context, intent: Intent, chooserTitle: String): Boolean =
    runCatching {
        context.startActivity(Intent.createChooser(intent, chooserTitle))
        true
    }.getOrDefault(false)
