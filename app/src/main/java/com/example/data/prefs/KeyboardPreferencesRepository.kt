package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "bornokey_prefs")

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED"),
}

enum class KeyboardLanguage(val shortLabel: String, val fullLabel: String) {
    BANGLA_PHONETIC("BN", "Bangla (Phonetic)"),
    ENGLISH("EN", "English (QWERTY)"),
}

data class KeyboardSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val activeLanguage: KeyboardLanguage = KeyboardLanguage.BANGLA_PHONETIC,
    val banglaAutoCorrect: Boolean = false,
    val englishAutoCorrect: Boolean = false,
    val banglaSpellingGrammarCheck: Boolean = true,
    val showNumberRow: Boolean = false,
    val showBanglaHints: Boolean = true,
    val showKeyPopup: Boolean = true,
    val hapticFeedback: Boolean = true,
    val soundFeedback: Boolean = false,
    val doubleSpaceDari: Boolean = true,
    val clipboardEnabled: Boolean = true,
    val voiceSoftBoost: Boolean = true,
)

class KeyboardPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACTIVE_LANGUAGE = stringPreferencesKey("active_language")
        val BANGLA_AUTOCORRECT = booleanPreferencesKey("bangla_autocorrect")
        val ENGLISH_AUTOCORRECT = booleanPreferencesKey("english_autocorrect")
        val BANGLA_SPELLING_GRAMMAR = booleanPreferencesKey("bangla_spelling_grammar")
        val SHOW_NUMBER_ROW = booleanPreferencesKey("show_number_row")
        val SHOW_BANGLA_HINTS = booleanPreferencesKey("show_bangla_hints")
        val SHOW_KEY_POPUP = booleanPreferencesKey("show_key_popup")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val SOUND_FEEDBACK = booleanPreferencesKey("sound_feedback")
        val DOUBLE_SPACE_DARI = booleanPreferencesKey("double_space_dari")
        val CLIPBOARD_ENABLED = booleanPreferencesKey("clipboard_enabled")
        val VOICE_SOFT_BOOST = booleanPreferencesKey("voice_soft_boost")
    }

    val settingsFlow: Flow<KeyboardSettings> = context.dataStore.data.map { prefs ->
        KeyboardSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                ThemeMode.entries.firstOrNull { it.name == name }
            } ?: ThemeMode.SYSTEM,
            activeLanguage = prefs[Keys.ACTIVE_LANGUAGE]?.let { name ->
                KeyboardLanguage.entries.firstOrNull { it.name == name }
            } ?: KeyboardLanguage.BANGLA_PHONETIC,
            banglaAutoCorrect = prefs[Keys.BANGLA_AUTOCORRECT] ?: false,
            englishAutoCorrect = prefs[Keys.ENGLISH_AUTOCORRECT] ?: false,
            banglaSpellingGrammarCheck = prefs[Keys.BANGLA_SPELLING_GRAMMAR] ?: true,
            showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: false,
            showBanglaHints = prefs[Keys.SHOW_BANGLA_HINTS] ?: true,
            showKeyPopup = prefs[Keys.SHOW_KEY_POPUP] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            soundFeedback = prefs[Keys.SOUND_FEEDBACK] ?: false,
            doubleSpaceDari = prefs[Keys.DOUBLE_SPACE_DARI] ?: true,
            clipboardEnabled = prefs[Keys.CLIPBOARD_ENABLED] ?: true,
            voiceSoftBoost = prefs[Keys.VOICE_SOFT_BOOST] ?: true,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setActiveLanguage(language: KeyboardLanguage) {
        context.dataStore.edit { it[Keys.ACTIVE_LANGUAGE] = language.name }
    }

    suspend fun setBanglaAutoCorrect(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BANGLA_AUTOCORRECT] = enabled }
    }

    suspend fun setEnglishAutoCorrect(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ENGLISH_AUTOCORRECT] = enabled }
    }

    suspend fun setBanglaSpellingGrammarCheck(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BANGLA_SPELLING_GRAMMAR] = enabled }
    }

    suspend fun setShowNumberRow(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_NUMBER_ROW] = enabled }
    }

    suspend fun setShowBanglaHints(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_BANGLA_HINTS] = enabled }
    }

    suspend fun setShowKeyPopup(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_KEY_POPUP] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setSoundFeedback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SOUND_FEEDBACK] = enabled }
    }

    suspend fun setDoubleSpaceDari(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DOUBLE_SPACE_DARI] = enabled }
    }

    suspend fun setClipboardEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CLIPBOARD_ENABLED] = enabled }
    }

    suspend fun setVoiceSoftBoost(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VOICE_SOFT_BOOST] = enabled }
    }
}
