package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pinkLinePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pink_line_preferences"
)

data class UserPreferences(
    val outputLanguage: OutputLanguage = OutputLanguage.ENGLISH,
    val direction: TravelDirection = TravelDirection.TOWARDS_DISTRICT_COURT,
    val textScale: TextScalePreset = TextScalePreset.STANDARD,
    val highContrast: Boolean = false,
    val darkTheme: Boolean = false
)

/**
 * Client-only preference storage (no database, no login, no audio stored).
 * Remembers language, travel direction, and accessibility display controls across sessions.
 */
class PreferencesRepository(private val context: Context) {

    private object Keys {
        val OUTPUT_LANGUAGE = stringPreferencesKey("output_language")
        val DIRECTION = stringPreferencesKey("travel_direction")
        val TEXT_SCALE = stringPreferencesKey("text_scale")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
    }

    val preferencesFlow: Flow<UserPreferences> = context.pinkLinePrefsDataStore.data.map { prefs ->
        UserPreferences(
            outputLanguage = OutputLanguage.fromCode(prefs[Keys.OUTPUT_LANGUAGE]),
            direction = TravelDirection.fromName(prefs[Keys.DIRECTION]),
            textScale = TextScalePreset.fromName(prefs[Keys.TEXT_SCALE]),
            highContrast = prefs[Keys.HIGH_CONTRAST] ?: false,
            darkTheme = prefs[Keys.DARK_THEME] ?: false
        )
    }

    suspend fun setLanguage(language: OutputLanguage) {
        context.pinkLinePrefsDataStore.edit { it[Keys.OUTPUT_LANGUAGE] = language.code }
    }

    suspend fun setDirection(direction: TravelDirection) {
        context.pinkLinePrefsDataStore.edit { it[Keys.DIRECTION] = direction.name }
    }

    suspend fun setTextScale(scale: TextScalePreset) {
        context.pinkLinePrefsDataStore.edit { it[Keys.TEXT_SCALE] = scale.name }
    }

    suspend fun setHighContrast(enabled: Boolean) {
        context.pinkLinePrefsDataStore.edit { it[Keys.HIGH_CONTRAST] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.pinkLinePrefsDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }
}
