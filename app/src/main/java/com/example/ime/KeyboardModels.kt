package com.example.ime

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.example.data.clipboard.ClipboardEntry
import com.example.data.db.CustomPhraseEntity
import com.example.data.prefs.KeyboardLanguage
import com.example.data.prefs.KeyboardSettings
import com.example.data.prefs.ThemeMode
import com.example.engine.BanglaLiveFix
import com.example.engine.BanglaProofreadResult
import com.example.engine.SuggestionCandidate

enum class ShiftState {
    OFF,
    SHIFTED,
    CAPS_LOCK,
}

enum class KeyboardLayer {
    LETTERS,
    SYMBOLS_1,
    SYMBOLS_2,
    EMOJI,
    PHRASES,
    CLIPBOARD,
    GRAMMAR,
}

enum class VoiceTypingStatus {
    IDLE,
    LISTENING,
    PROCESSING,
    ERROR,
    NEEDS_PERMISSION,
    UNAVAILABLE,
}

@Immutable
data class VoiceTypingState(
    val status: VoiceTypingStatus = VoiceTypingStatus.IDLE,
    val languageTag: String = "bn-BD",
    val rmsLevel: Float = 0f,
    val partialText: String = "",
    val lastCommittedText: String = "",
    val errorMessage: String? = null,
    val softVoiceBoost: Boolean = true,
)

@Immutable
data class KeyboardUiState(
    val composingToken: String = "",
    val composingPreview: String = "",
    val suggestions: List<SuggestionCandidate> = emptyList(),
    val shiftState: ShiftState = ShiftState.OFF,
    val activeLayer: KeyboardLayer = KeyboardLayer.LETTERS,
    val settings: KeyboardSettings = KeyboardSettings(),
    val customPhrases: List<CustomPhraseEntity> = emptyList(),
    val recentCommittedWords: List<String> = emptyList(),
    val clipboardEntries: List<ClipboardEntry> = emptyList(),
    val voiceState: VoiceTypingState = VoiceTypingState(),
    val liveGrammarFix: BanglaLiveFix? = null,
    val grammarProofread: BanglaProofreadResult? = null,
    val hasGrammarIssues: Boolean = false,
)

@Immutable
data class KeyboardPalette(
    val boardBackground: Color,
    val stripBackground: Color,
    val keySurface: Color,
    val keyShadowLip: Color,
    val actionKeySurface: Color,
    val accentKeySurface: Color,
    val onAccentKey: Color,
    val keyText: Color,
    val hintText: Color,
    val pillBackground: Color,
    val pillActiveBackground: Color,
    val pillActiveText: Color,
    val divider: Color,
    val popupBackground: Color,
    val popupText: Color,
)

object KeyboardPalettes {
    val Light = KeyboardPalette(
        boardBackground = Color(0xFFECEFF4),
        stripBackground = Color(0xFFF5F7FA),
        keySurface = Color(0xFFFFFFFF),
        keyShadowLip = Color(0xFFCBD4E1),
        actionKeySurface = Color(0xFFD9E1EC),
        accentKeySurface = Color(0xFF1A73E8),
        onAccentKey = Color(0xFFFFFFFF),
        keyText = Color(0xFF1E2430),
        hintText = Color(0xFF5D687A),
        pillBackground = Color(0xFFE3E9F3),
        pillActiveBackground = Color(0xFFD3E3FD),
        pillActiveText = Color(0xFF0B57D0),
        divider = Color(0xFFD5DCE7),
        popupBackground = Color(0xFFFFFFFF),
        popupText = Color(0xFF1E2430),
    )

    val Dark = KeyboardPalette(
        boardBackground = Color(0xFF1B1C1E),
        stripBackground = Color(0xFF1B1C1E),
        keySurface = Color(0xFF313236),
        keyShadowLip = Color(0xFF1B1C1E),
        actionKeySurface = Color(0xFF28292E),
        accentKeySurface = Color(0xFFA8C7FA),
        onAccentKey = Color(0xFF062E6F),
        keyText = Color(0xFFE3E3E3),
        hintText = Color(0xFF9AA0A6),
        pillBackground = Color(0xFF2B2D32),
        pillActiveBackground = Color(0xFF283E63),
        pillActiveText = Color(0xFFA8C7FA),
        divider = Color(0xFF2E3035),
        popupBackground = Color(0xFF3C4048),
        popupText = Color(0xFFFFFFFF),
    )

    val Amoled = Dark.copy(
        boardBackground = Color(0xFF000000),
        stripBackground = Color(0xFF0A0B0D),
        keySurface = Color(0xFF17191E),
        keyShadowLip = Color(0xFF050507),
        actionKeySurface = Color(0xFF252830),
        divider = Color(0xFF22252B),
    )

    fun resolve(themeMode: ThemeMode, isSystemDark: Boolean): KeyboardPalette = when (themeMode) {
        ThemeMode.LIGHT -> Light
        ThemeMode.DARK -> Dark
        ThemeMode.AMOLED -> Amoled
        ThemeMode.SYSTEM -> if (isSystemDark) Dark else Light
    }
}

object KeyboardLayouts {
    val numberRowKeys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    val banglaDigitHints = mapOf(
        "1" to "১", "2" to "২", "3" to "৩", "4" to "৪", "5" to "৫",
        "6" to "৬", "7" to "৭", "8" to "৮", "9" to "৯", "0" to "০",
    )

    val qwertyRow1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
    val qwertyRow1DigitHints = mapOf(
        "q" to "1", "w" to "2", "e" to "3", "r" to "4", "t" to "5",
        "y" to "6", "u" to "7", "i" to "8", "o" to "9", "p" to "0",
    )
    val qwertyRow2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
    val qwertyRow3 = listOf("z", "x", "c", "v", "b", "n", "m")

    // Subtle Bangla phonetic key hints shown on English keys in Bangla mode
    val banglaKeyHints = mapOf(
        "q" to "ক", "w" to "ব", "e" to "এ", "r" to "র", "t" to "ত",
        "y" to "য়", "u" to "উ", "i" to "ই", "o" to "অ", "p" to "প",
        "a" to "আ", "s" to "স", "d" to "দ", "f" to "ফ", "g" to "গ",
        "h" to "হ", "j" to "জ", "k" to "ক", "l" to "ল",
        "z" to "য", "x" to "ক্স", "c" to "চ", "v" to "ভ", "b" to "ব",
        "n" to "ন", "m" to "ম",
    )

    val banglaShiftedKeyHints = mapOf(
        "t" to "ট", "d" to "ড", "n" to "ণ", "s" to "শ", "r" to "ড়",
        "o" to "ও", "i" to "ঈ", "u" to "ঊ", "e" to "এ", "a" to "আ",
        "z" to "্য", "x" to "ক্ষ",
    )

    val symbols1Row1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    val symbols1Row2 = listOf("@", "#", "৳", "_", "&", "-", "+", "(", ")", "/")
    val symbols1Row3 = listOf("*", "\"", "'", ":", ";", "!", "?")

    val symbols2Row1 = listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "∆")
    val symbols2Row2 = listOf("£", "€", "$", "¢", "^", "°", "=", "{", "}", "\\")
    val symbols2Row3 = listOf("%", "©", "®", "™", "✓", "[", "]")

    val quickEmojis = listOf(
        "😀", "😂", "🥰", "😍", "😊", "🙏", "👍", "❤️",
        "🔥", "😭", "😅", "🤝", "✨", "🎉", "🇧🇩", "🌙",
        "☀️", "☕", "👏", "🤔", "😎", "💯", "🌹", "💫",
    )

    val banglaQuickReactions = listOf(
        "আসসালামু আলাইকুম",
        "ভালো আছি।",
        "কেমন আছো?",
        "অনেক ধন্যবাদ!",
        "ইনশাআল্লাহ",
        "শুভ সকাল ☀️",
        "শুভ রাত্রি 🌙",
        "ভালো থেকো",
    )
}
