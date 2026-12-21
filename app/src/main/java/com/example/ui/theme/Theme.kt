package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ReadingThemeMode {
    LIGHT,
    SEPIA,
    DARK,
    AMOLED;

    val isDark: Boolean get() = this == DARK || this == AMOLED
}

@Immutable
data class FolioThemeTokens(
    val mode: ReadingThemeMode,
    val readerBackground: Color,
    val readerSurface: Color,
    val readerText: Color,
    val readerMutedText: Color,
    val readerDivider: Color,
    val readerHighlight: Color,
    val gridHeaderBackground: Color,
    val codeBackground: Color,
    val isDark: Boolean
)

val LocalFolioTokens = staticCompositionLocalOf {
    FolioThemeTokens(
        mode = ReadingThemeMode.LIGHT,
        readerBackground = PaperBackground,
        readerSurface = PaperSurface,
        readerText = PaperOnSurface,
        readerMutedText = PaperOnSurfaceMuted,
        readerDivider = PaperOutline,
        readerHighlight = Color(0xFFFFF3B0),
        gridHeaderBackground = PaperSurfaceVariant,
        codeBackground = Color(0xFFEFECE4),
        isDark = false
    )
}

private val LightColors = lightColorScheme(
    primary = PetrolPrimaryLight,
    onPrimary = PetrolOnPrimaryLight,
    primaryContainer = PetrolContainerLight,
    onPrimaryContainer = PetrolOnContainerLight,
    secondary = TerracottaAccent,
    onSecondary = Color.White,
    tertiary = WarmAmber,
    onTertiary = Color.White,
    background = PaperBackground,
    onBackground = PaperOnSurface,
    surface = PaperSurface,
    onSurface = PaperOnSurface,
    surfaceVariant = PaperSurfaceVariant,
    onSurfaceVariant = PaperOnSurfaceMuted,
    outline = PaperOutline,
    outlineVariant = PaperOutline.copy(alpha = 0.6f),
    error = ErrorCrimson,
    onError = Color.White
)

private val SepiaColors = lightColorScheme(
    primary = SepiaPrimary,
    onPrimary = Color.White,
    primaryContainer = SepiaPrimaryContainer,
    onPrimaryContainer = SepiaOnSurface,
    secondary = TerracottaAccent,
    onSecondary = Color.White,
    tertiary = WarmAmber,
    onTertiary = Color.White,
    background = SepiaBackground,
    onBackground = SepiaOnSurface,
    surface = SepiaSurface,
    onSurface = SepiaOnSurface,
    surfaceVariant = SepiaSurfaceVariant,
    onSurfaceVariant = SepiaOnSurfaceMuted,
    outline = SepiaOutline,
    outlineVariant = SepiaOutline.copy(alpha = 0.6f),
    error = ErrorCrimson,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = Color(0xFFE59876),
    onSecondary = Color(0xFF2D160B),
    tertiary = Color(0xFFF0B467),
    onTertiary = Color(0xFF2B1B05),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = DarkOutline,
    outlineVariant = DarkOutline.copy(alpha = 0.6f),
    error = Color(0xFFF87171),
    onError = Color(0xFF3A0A0A)
)

private val AmoledColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = Color(0xFF0E2F38),
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = Color(0xFFE59876),
    onSecondary = Color(0xFF2D160B),
    tertiary = Color(0xFFF0B467),
    onTertiary = Color(0xFF2B1B05),
    background = AmoledBackground,
    onBackground = AmoledOnSurface,
    surface = AmoledSurface,
    onSurface = AmoledOnSurface,
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = AmoledOnSurfaceMuted,
    outline = AmoledOutline,
    outlineVariant = AmoledOutline.copy(alpha = 0.7f),
    error = Color(0xFFF87171),
    onError = Color(0xFF3A0A0A)
)

private val FolioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun FolioDeskTheme(
    readingMode: ReadingThemeMode = ReadingThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val colorScheme = when (readingMode) {
        ReadingThemeMode.LIGHT -> LightColors
        ReadingThemeMode.SEPIA -> SepiaColors
        ReadingThemeMode.DARK -> DarkColors
        ReadingThemeMode.AMOLED -> AmoledColors
    }

    val tokens = when (readingMode) {
        ReadingThemeMode.LIGHT -> FolioThemeTokens(
            mode = readingMode,
            readerBackground = PaperBackground,
            readerSurface = PaperSurface,
            readerText = PaperOnSurface,
            readerMutedText = PaperOnSurfaceMuted,
            readerDivider = PaperOutline,
            readerHighlight = Color(0xFFFFF0A6),
            gridHeaderBackground = PaperSurfaceVariant,
            codeBackground = Color(0xFFEFECE4),
            isDark = false
        )
        ReadingThemeMode.SEPIA -> FolioThemeTokens(
            mode = readingMode,
            readerBackground = SepiaBackground,
            readerSurface = SepiaSurface,
            readerText = SepiaOnSurface,
            readerMutedText = SepiaOnSurfaceMuted,
            readerDivider = SepiaOutline,
            readerHighlight = Color(0xFFE7CC80),
            gridHeaderBackground = SepiaSurfaceVariant,
            codeBackground = Color(0xFFE6D5B8),
            isDark = false
        )
        ReadingThemeMode.DARK -> FolioThemeTokens(
            mode = readingMode,
            readerBackground = DarkBackground,
            readerSurface = DarkSurface,
            readerText = DarkOnSurface,
            readerMutedText = DarkOnSurfaceMuted,
            readerDivider = DarkOutline,
            readerHighlight = Color(0xFF5A4E1A),
            gridHeaderBackground = DarkSurfaceVariant,
            codeBackground = Color(0xFF0E1316),
            isDark = true
        )
        ReadingThemeMode.AMOLED -> FolioThemeTokens(
            mode = readingMode,
            readerBackground = AmoledBackground,
            readerSurface = AmoledSurface,
            readerText = AmoledOnSurface,
            readerMutedText = AmoledOnSurfaceMuted,
            readerDivider = AmoledOutline,
            readerHighlight = Color(0xFF4F4312),
            gridHeaderBackground = AmoledSurfaceVariant,
            codeBackground = Color(0xFF0C1012),
            isDark = true
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !readingMode.isDark
            controller.isAppearanceLightNavigationBars = !readingMode.isDark
        }
    }

    CompositionLocalProvider(LocalFolioTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = FolioShapes,
            content = content
        )
    }
}
