package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.SortOrder
import com.example.i18n.AppLanguage
import com.example.ui.theme.ReadingThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.folioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "foliodesk_prefs"
)

data class UserPrefsState(
    val language: AppLanguage = AppLanguage.TR,
    val readingTheme: ReadingThemeMode = ReadingThemeMode.LIGHT,
    val pdfInvertInDark: Boolean = true,
    val defaultFontSizeSp: Float = 16f,
    val libraryGridView: Boolean = false,
    val sortOrder: SortOrder = SortOrder.NEWEST,
    val autoSaveEnabled: Boolean = true,
    val hasSeededSamples: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val READING_THEME = stringPreferencesKey("reading_theme")
        val PDF_INVERT_DARK = booleanPreferencesKey("pdf_invert_dark")
        val DEFAULT_FONT_SIZE = floatPreferencesKey("default_font_size")
        val LIBRARY_GRID_VIEW = booleanPreferencesKey("library_grid_view")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
        val HAS_SEEDED_SAMPLES = booleanPreferencesKey("has_seeded_samples")
    }

    val prefsFlow: Flow<UserPrefsState> = context.folioDataStore.data.map { p ->
        UserPrefsState(
            language = AppLanguage.fromCode(p[Keys.LANGUAGE]),
            readingTheme = runCatching {
                ReadingThemeMode.valueOf(p[Keys.READING_THEME] ?: ReadingThemeMode.LIGHT.name)
            }.getOrDefault(ReadingThemeMode.LIGHT),
            pdfInvertInDark = p[Keys.PDF_INVERT_DARK] ?: true,
            defaultFontSizeSp = (p[Keys.DEFAULT_FONT_SIZE] ?: 16f).coerceIn(12f, 26f),
            libraryGridView = p[Keys.LIBRARY_GRID_VIEW] ?: false,
            sortOrder = runCatching {
                SortOrder.valueOf(p[Keys.SORT_ORDER] ?: SortOrder.NEWEST.name)
            }.getOrDefault(SortOrder.NEWEST),
            autoSaveEnabled = p[Keys.AUTO_SAVE] ?: true,
            hasSeededSamples = p[Keys.HAS_SEEDED_SAMPLES] ?: false
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.folioDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setReadingTheme(mode: ReadingThemeMode) {
        context.folioDataStore.edit { it[Keys.READING_THEME] = mode.name }
    }

    suspend fun setPdfInvertInDark(enabled: Boolean) {
        context.folioDataStore.edit { it[Keys.PDF_INVERT_DARK] = enabled }
    }

    suspend fun setDefaultFontSizeSp(sizeSp: Float) {
        context.folioDataStore.edit { it[Keys.DEFAULT_FONT_SIZE] = sizeSp.coerceIn(12f, 26f) }
    }

    suspend fun setLibraryGridView(grid: Boolean) {
        context.folioDataStore.edit { it[Keys.LIBRARY_GRID_VIEW] = grid }
    }

    suspend fun setSortOrder(order: SortOrder) {
        context.folioDataStore.edit { it[Keys.SORT_ORDER] = order.name }
    }

    suspend fun setAutoSaveEnabled(enabled: Boolean) {
        context.folioDataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun markSamplesSeeded() {
        context.folioDataStore.edit { it[Keys.HAS_SEEDED_SAMPLES] = true }
    }
}
