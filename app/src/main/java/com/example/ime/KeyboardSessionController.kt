package com.example.ime

import com.example.data.clipboard.ClipboardEntry
import com.example.data.db.CustomPhraseEntity
import com.example.data.prefs.KeyboardLanguage
import com.example.data.prefs.KeyboardSettings
import com.example.engine.BanglaGrammarEngine
import com.example.engine.BornoSuggestionEngine
import com.example.engine.EngineOutput
import com.example.engine.PersonalWordEntry
import com.example.engine.SuggestionCandidate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Abstraction bridging either Android InputConnection (system IME) or an in-app text editor.
 */
interface KeyboardInputTarget {
    fun setComposingText(text: String)
    fun commitText(text: String)
    fun finishComposingText()
    fun deleteSurroundingText(beforeLength: Int, afterLength: Int)
    fun getTextBeforeCursor(maxChars: Int): String
    fun sendEnter()
    fun switchSystemKeyboard() {}
    fun openSettings() {}
}

/**
 * Shared stateful controller powering both the real system IME and the in-app Playground keyboard.
 */
class KeyboardSessionController(
    private val engine: BornoSuggestionEngine = BornoSuggestionEngine(),
    private val onIncrementPhraseUsage: (Int) -> Unit = {},
    private val onPersistLanguage: (KeyboardLanguage) -> Unit = {},
    private val onObserveCommittedPhrase: (rawShortcut: String, expansion: String, language: KeyboardLanguage) -> Unit = { _, _, _ -> },
    private val onObserveCommittedWord: (word: String, recentContextWords: List<String>, language: KeyboardLanguage) -> Unit = { _, _, _ -> },
    private val onLearnChoice: (roman: String, choice: String) -> Unit = { _, _ -> },
    private val onToggleClipboardPinCallback: (Long) -> Unit = {},
    private val onDeleteClipboardEntryCallback: (Long) -> Unit = {},
    private val onBatchDeleteClipboardCallback: (Set<Long>) -> Unit = {},
    private val onBatchPinClipboardCallback: (Set<Long>) -> Unit = {},
    private val onClearClipboardCallback: () -> Unit = {},
    private val onSetClipboardEnabledCallback: (Boolean) -> Unit = {},
    private val onRefreshClipboardCallback: () -> Unit = {},
    private val onStartVoiceCallback: (languageTag: String) -> Unit = {},
    private val onStopVoiceCallback: () -> Unit = {},
    private val onCancelVoiceCallback: () -> Unit = {},
    private val onSetVoiceLanguageCallback: (String) -> Unit = {},
    private val onSetVoiceSoftBoostCallback: (Boolean) -> Unit = {},
    private val onRequestMicPermissionCallback: () -> Unit = {},
) {
    private val _state = MutableStateFlow(KeyboardUiState())
    val state: StateFlow<KeyboardUiState> = _state.asStateFlow()

    private var recentRawTokens: List<String> = emptyList()
    private var lastSpaceMs: Long = 0L
    private var lastOutput: EngineOutput = EngineOutput("", emptyList(), null)
    private var personalWords: Map<String, PersonalWordEntry> = emptyMap()
    private var personalBigrams: Map<String, List<Pair<String, Int>>> = emptyMap()

    fun updateSettings(settings: KeyboardSettings) {
        _state.update {
            it.copy(
                settings = settings,
                voiceState = it.voiceState.copy(softVoiceBoost = settings.voiceSoftBoost),
            )
        }
        recomputeSuggestions()
    }

    fun updateCustomPhrases(phrases: List<CustomPhraseEntity>) {
        _state.update { it.copy(customPhrases = phrases) }
        recomputeSuggestions()
    }

    fun updateClipboardEntries(entries: List<ClipboardEntry>) {
        _state.update { it.copy(clipboardEntries = entries) }
    }

    fun updatePersonalDictionary(
        words: Map<String, PersonalWordEntry>,
        bigrams: Map<String, List<Pair<String, Int>>>,
    ) {
        personalWords = words
        personalBigrams = bigrams
        recomputeSuggestions()
    }

    fun updateVoiceState(voiceState: VoiceTypingState) {
        _state.update { it.copy(voiceState = voiceState) }
    }

    fun openVoiceTyping(target: KeyboardInputTarget) {
        commitCurrentComposingIfAny(target)
        val defaultLangTag = if (_state.value.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC) {
            "bn-BD"
        } else {
            "en-US"
        }
        _state.update {
            it.copy(
                activeLayer = KeyboardLayer.LETTERS,
                voiceState = it.voiceState.copy(languageTag = defaultLangTag),
            )
        }
        onStartVoiceCallback(defaultLangTag)
    }

    fun startOrRetryVoiceTyping() {
        val tag = _state.value.voiceState.languageTag
        onStartVoiceCallback(tag)
    }

    fun stopVoiceTyping() {
        onStopVoiceCallback()
    }

    fun closeVoiceTyping(target: KeyboardInputTarget) {
        onCancelVoiceCallback()
        onVoiceClearPartial(target)
        recomputeSuggestions()
    }

    fun cancelOrDismissVoice(target: KeyboardInputTarget) {
        onCancelVoiceCallback()
        onVoiceClearPartial(target)
        recomputeSuggestions()
    }

    fun toggleVoiceLanguage() {
        val nextTag = if (_state.value.voiceState.languageTag.startsWith("bn")) "en-US" else "bn-BD"
        onSetVoiceLanguageCallback(nextTag)
    }

    fun toggleVoiceSoftBoost() {
        val next = !_state.value.voiceState.softVoiceBoost
        _state.update {
            it.copy(
                settings = it.settings.copy(voiceSoftBoost = next),
                voiceState = it.voiceState.copy(softVoiceBoost = next),
            )
        }
        onSetVoiceSoftBoostCallback(next)
    }

    fun requestMicPermission() {
        onRequestMicPermissionCallback()
    }

    fun onVoicePartialText(partial: String, target: KeyboardInputTarget) {
        if (partial.isBlank()) return
        target.setComposingText(partial)
    }

    fun onVoiceFinalText(finalText: String, target: KeyboardInputTarget) {
        val cleaned = finalText.trim()
        if (cleaned.isEmpty()) return
        target.commitText("$cleaned ")
        val words = cleaned.split(Regex("\\s+")).filter { it.isNotEmpty() }
        for (w in words) {
            recordCommitted(word = w, raw = w)
        }
        recomputeSuggestions()
        refreshLiveGrammarFix(target)
    }

    fun onVoiceClearPartial(target: KeyboardInputTarget) {
        if (_state.value.composingToken.isEmpty()) {
            target.setComposingText("")
            target.finishComposingText()
        }
    }

    fun openGrammarAssistant(target: KeyboardInputTarget) {
        commitCurrentComposingIfAny(target)
        val before = target.getTextBeforeCursor(800)
        val proof = BanglaGrammarEngine.proofread(before, convertPhoneticRoman = true)
        _state.update {
            it.copy(
                activeLayer = KeyboardLayer.GRAMMAR,
                grammarProofread = proof,
                hasGrammarIssues = proof.hasChanges,
            )
        }
    }

    fun refreshGrammarAssistant(target: KeyboardInputTarget) {
        val before = target.getTextBeforeCursor(800)
        val proof = BanglaGrammarEngine.proofread(before, convertPhoneticRoman = true)
        _state.update {
            it.copy(
                grammarProofread = proof,
                hasGrammarIssues = proof.hasChanges,
            )
        }
    }

    fun applyFullGrammarCorrection(target: KeyboardInputTarget): Boolean {
        val proof = _state.value.grammarProofread ?: return false
        if (!proof.hasChanges || proof.originalText.isEmpty()) return false
        val before = target.getTextBeforeCursor(proof.originalText.length + 10)
        if (!before.endsWith(proof.originalText)) {
            // Re-proofread fresh text to avoid index drift
            val fresh = BanglaGrammarEngine.proofread(before, convertPhoneticRoman = true)
            if (!fresh.hasChanges) return false
            target.deleteSurroundingText(before.length, 0)
            target.commitText(fresh.correctedText)
        } else {
            target.deleteSurroundingText(proof.originalText.length, 0)
            target.commitText(proof.correctedText)
        }
        val words = proof.correctedText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.takeLast(6)
        _state.update {
            it.copy(
                recentCommittedWords = words,
                liveGrammarFix = null,
                grammarProofread = null,
                hasGrammarIssues = false,
                activeLayer = KeyboardLayer.LETTERS,
            )
        }
        recomputeSuggestions()
        return true
    }

    fun onApplyLiveGrammarFix(target: KeyboardInputTarget): Boolean {
        val fix = _state.value.liveGrammarFix ?: return false
        commitCurrentComposingIfAny(target)
        val before = target.getTextBeforeCursor(fix.replaceCharCount + 4)
        if (before.length < fix.replaceCharCount) {
            _state.update { it.copy(liveGrammarFix = null, hasGrammarIssues = false) }
            return false
        }
        target.deleteSurroundingText(fix.replaceCharCount, 0)
        target.commitText(fix.replacement)
        val updatedWords = target.getTextBeforeCursor(160)
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .takeLast(6)
        _state.update {
            it.copy(
                recentCommittedWords = updatedWords,
                liveGrammarFix = null,
            )
        }
        recomputeSuggestions()
        refreshLiveGrammarFix(target)
        return true
    }

    fun resetComposing() {
        _state.update {
            it.copy(
                composingToken = "",
                composingPreview = "",
            )
        }
        recomputeSuggestions()
    }

    fun clearSessionHistory() {
        recentRawTokens = emptyList()
        _state.update {
            it.copy(
                composingToken = "",
                composingPreview = "",
                recentCommittedWords = emptyList(),
                liveGrammarFix = null,
                hasGrammarIssues = false,
            )
        }
        recomputeSuggestions()
    }

    fun onKeyPress(key: String, target: KeyboardInputTarget) {
        val current = _state.value
        if (current.voiceState.status != VoiceTypingStatus.IDLE || current.voiceState.errorMessage != null) {
            onCancelVoiceCallback()
            onVoiceClearPartial(target)
        }
        val activeLang = current.settings.activeLanguage

        // Symbol or digit when in symbol/number row
        if (current.activeLayer == KeyboardLayer.SYMBOLS_1 || current.activeLayer == KeyboardLayer.SYMBOLS_2 || key.length == 1 && key[0].isDigit()) {
            commitCurrentComposingIfAny(target)
            val charToCommit = if (activeLang == KeyboardLanguage.BANGLA_PHONETIC && key.length == 1 && key[0].isDigit()) {
                KeyboardLayouts.banglaDigitHints[key] ?: key
            } else {
                key
            }
            target.commitText(charToCommit)
            recomputeSuggestions()
            refreshLiveGrammarFix(target)
            return
        }

        // Punctuation keys (. / । / , / ? / !)
        if (key == "." || key == "।" || key == "," || key == "?" || key == "!") {
            commitCurrentComposingIfAny(target)
            val out = if (key == "." && activeLang == KeyboardLanguage.BANGLA_PHONETIC) "।" else key
            target.commitText(out)
            if (out == "." || out == "?" || out == "!" || out == "।") {
                val curState = _state.value
                if (curState.recentCommittedWords.size >= 2) {
                    val phraseWords = curState.recentCommittedWords.takeLast(3)
                    val rawTokens = recentRawTokens.takeLast(phraseWords.size)
                    onObserveCommittedPhrase(
                        rawTokens.joinToString(" "),
                        phraseWords.joinToString(" "),
                        curState.settings.activeLanguage,
                    )
                }
                _state.update { state ->
                    val updated = if (state.recentCommittedWords.isNotEmpty()) {
                        state.recentCommittedWords.dropLast(1) + (state.recentCommittedWords.last() + out)
                    } else {
                        state.recentCommittedWords
                    }
                    state.copy(recentCommittedWords = updated)
                }
            }
            recomputeSuggestions()
            refreshLiveGrammarFix(target)
            return
        }

        // Letter key
        val effectiveKey = when (current.shiftState) {
            ShiftState.OFF -> key.lowercase()
            ShiftState.SHIFTED, ShiftState.CAPS_LOCK -> key.uppercase()
        }

        val newToken = current.composingToken + effectiveKey
        val nextShift = if (current.shiftState == ShiftState.SHIFTED) ShiftState.OFF else current.shiftState

        val output = evaluateEngine(
            token = newToken,
            recentCommitted = current.recentCommittedWords,
            settings = current.settings,
            phrases = current.customPhrases,
        )
        lastOutput = output

        val displayComposing = if (activeLang == KeyboardLanguage.BANGLA_PHONETIC) {
            output.composingBanglaPreview.ifEmpty { newToken }
        } else {
            newToken
        }

        target.setComposingText(displayComposing)

        _state.update {
            it.copy(
                composingToken = newToken,
                composingPreview = displayComposing,
                suggestions = output.candidates,
                shiftState = nextShift,
                liveGrammarFix = null,
            )
        }
    }

    fun onSpace(target: KeyboardInputTarget) {
        val current = _state.value
        val now = System.currentTimeMillis()

        if (current.composingToken.isNotEmpty()) {
            val isAutoCorrectActive = when (current.settings.activeLanguage) {
                KeyboardLanguage.BANGLA_PHONETIC -> current.settings.banglaAutoCorrect
                KeyboardLanguage.ENGLISH -> current.settings.englishAutoCorrect
            }
            val topCustomSingle = if (isAutoCorrectActive) {
                current.suggestions.firstOrNull {
                    it.isCustomPhrase && it.replaceRecentWordCount == 0 && it.isPrimaryAutoCorrect
                }
            } else {
                null
            }
            val commitWord = when {
                topCustomSingle != null -> {
                    topCustomSingle.customPhraseId?.let(onIncrementPhraseUsage)
                    topCustomSingle.text
                }
                isAutoCorrectActive && lastOutput.autoCommitTextOnSpace != null -> lastOutput.autoCommitTextOnSpace!!
                current.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC ->
                    current.composingPreview.ifEmpty { current.composingToken }
                else -> current.composingToken
            }

            target.commitText("$commitWord ")
            recordCommitted(word = commitWord, raw = current.composingToken)
            lastSpaceMs = now
            recomputeSuggestions()
            refreshLiveGrammarFix(target)
            return
        }

        // Double-space shortcut -> '। ' in Bangla or '. ' in English
        if (current.settings.doubleSpaceDari && now - lastSpaceMs < 420L) {
            val before = target.getTextBeforeCursor(3)
            if (before.endsWith(" ") && before.length >= 2 && !before[before.length - 2].isWhitespace()) {
                val punct = if (current.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC) "।" else "."
                if (!before[before.length - 2].let { it == '।' || it == '.' || it == '?' || it == '!' }) {
                    target.deleteSurroundingText(1, 0)
                    target.commitText("$punct ")
                    lastSpaceMs = 0L
                    refreshLiveGrammarFix(target)
                    return
                }
            }
        }

        target.commitText(" ")
        lastSpaceMs = now
        recomputeSuggestions()
        refreshLiveGrammarFix(target)
    }

    fun onSuggestionSelected(candidate: SuggestionCandidate, target: KeyboardInputTarget) {
        val current = _state.value

        if (candidate.replaceRecentWordCount > 0) {
            // Clear active composing first so surrounding text measurement is exact
            if (current.composingToken.isNotEmpty()) {
                target.setComposingText("")
                target.finishComposingText()
            }
            val before = target.getTextBeforeCursor(140)
            val charsToDelete = countCharsForLastWords(before, candidate.replaceRecentWordCount)
            if (charsToDelete > 0) {
                target.deleteSurroundingText(charsToDelete, 0)
            }
        }

        val addSpace = !candidate.text.endsWith("।") &&
            !candidate.text.endsWith("?") &&
            !candidate.text.endsWith("!") &&
            !candidate.text.endsWith(".")
        val textToCommit = if (addSpace) "${candidate.text} " else "${candidate.text} "

        target.commitText(textToCommit)
        candidate.customPhraseId?.let(onIncrementPhraseUsage)

        if (current.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC &&
            current.composingToken.isNotEmpty() &&
            !candidate.isCustomPhrase &&
            candidate.replaceRecentWordCount == 0
        ) {
            onLearnChoice(current.composingToken, candidate.text)
        }

        val raw = current.composingToken.ifEmpty { candidate.text }
        recordCommitted(word = candidate.text, raw = raw)
        recomputeSuggestions()
        refreshLiveGrammarFix(target)
    }

    fun onQuickInsertText(text: String, target: KeyboardInputTarget, phraseId: Int? = null) {
        commitCurrentComposingIfAny(target)
        target.commitText("$text ")
        phraseId?.let(onIncrementPhraseUsage)
        recordCommitted(word = text, raw = text)
        recomputeSuggestions()
        refreshLiveGrammarFix(target)
    }

    fun onPasteClipboardText(text: String, target: KeyboardInputTarget) {
        if (text.isEmpty()) return
        commitCurrentComposingIfAny(target)
        target.commitText(text)
        _state.update {
            it.copy(
                composingToken = "",
                composingPreview = "",
                activeLayer = KeyboardLayer.LETTERS,
            )
        }
        recomputeSuggestions()
        refreshLiveGrammarFix(target)
    }

    fun onPasteLatestClipboard(target: KeyboardInputTarget): Boolean {
        val latest = _state.value.clipboardEntries.firstOrNull()?.text ?: return false
        onPasteClipboardText(latest, target)
        return true
    }

    fun onToggleClipboardPin(id: Long) {
        onToggleClipboardPinCallback(id)
    }

    fun onDeleteClipboardEntry(id: Long) {
        onDeleteClipboardEntryCallback(id)
    }

    fun onBatchDeleteClipboard(ids: Set<Long>) {
        if (ids.isEmpty()) return
        onBatchDeleteClipboardCallback(ids)
    }

    fun onBatchPinClipboard(ids: Set<Long>) {
        if (ids.isEmpty()) return
        onBatchPinClipboardCallback(ids)
    }

    fun onClearClipboard() {
        onClearClipboardCallback()
    }

    fun onSetClipboardEnabled(enabled: Boolean) {
        _state.update {
            it.copy(settings = it.settings.copy(clipboardEnabled = enabled))
        }
        onSetClipboardEnabledCallback(enabled)
    }

    fun refreshClipboardNow() {
        onRefreshClipboardCallback()
    }

    fun onBackspace(target: KeyboardInputTarget) {
        val current = _state.value
        if (current.voiceState.status != VoiceTypingStatus.IDLE || current.voiceState.errorMessage != null) {
            onCancelVoiceCallback()
            onVoiceClearPartial(target)
        }
        if (current.composingToken.isNotEmpty()) {
            val reduced = current.composingToken.dropLast(1)
            if (reduced.isEmpty()) {
                target.setComposingText("")
                target.finishComposingText()
                _state.update {
                    it.copy(composingToken = "", composingPreview = "")
                }
                recomputeSuggestions()
                refreshLiveGrammarFix(target)
            } else {
                val output = evaluateEngine(
                    token = reduced,
                    recentCommitted = current.recentCommittedWords,
                    settings = current.settings,
                    phrases = current.customPhrases,
                )
                lastOutput = output
                val preview = if (current.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC) {
                    output.composingBanglaPreview.ifEmpty { reduced }
                } else {
                    reduced
                }
                target.setComposingText(preview)
                _state.update {
                    it.copy(
                        composingToken = reduced,
                        composingPreview = preview,
                        suggestions = output.candidates,
                    )
                }
            }
        } else {
            target.deleteSurroundingText(1, 0)
            refreshLiveGrammarFix(target)
        }
    }

    fun onBackspaceWord(target: KeyboardInputTarget) {
        val current = _state.value
        if (current.composingToken.isNotEmpty()) {
            target.setComposingText("")
            target.finishComposingText()
            _state.update { it.copy(composingToken = "", composingPreview = "") }
            recomputeSuggestions()
            return
        }
        val before = target.getTextBeforeCursor(60)
        if (before.isEmpty()) return
        val deleteLen = countCharsForLastWords(before, 1).coerceAtLeast(1)
        target.deleteSurroundingText(deleteLen, 0)
    }

    fun onEnter(target: KeyboardInputTarget) {
        commitCurrentComposingIfAny(target)
        val current = _state.value
        if (current.recentCommittedWords.size >= 2) {
            val phraseWords = current.recentCommittedWords.takeLast(3)
            val rawTokens = recentRawTokens.takeLast(phraseWords.size)
            onObserveCommittedPhrase(
                rawTokens.joinToString(" "),
                phraseWords.joinToString(" "),
                current.settings.activeLanguage,
            )
        }
        target.sendEnter()
        recomputeSuggestions()
        refreshLiveGrammarFix(target)
    }

    fun onShiftToggle() {
        _state.update { state ->
            val next = when (state.shiftState) {
                ShiftState.OFF -> ShiftState.SHIFTED
                ShiftState.SHIFTED -> ShiftState.CAPS_LOCK
                ShiftState.CAPS_LOCK -> ShiftState.OFF
            }
            state.copy(shiftState = next)
        }
    }

    fun onLanguageToggle(target: KeyboardInputTarget? = null) {
        if (target != null) {
            commitCurrentComposingIfAny(target)
        }
        val nextLang = if (_state.value.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC) {
            KeyboardLanguage.ENGLISH
        } else {
            KeyboardLanguage.BANGLA_PHONETIC
        }
        val nextVoiceTag = if (nextLang == KeyboardLanguage.BANGLA_PHONETIC) "bn-BD" else "en-US"
        _state.update {
            it.copy(
                settings = it.settings.copy(activeLanguage = nextLang),
                shiftState = ShiftState.OFF,
                voiceState = it.voiceState.copy(languageTag = nextVoiceTag),
            )
        }
        onSetVoiceLanguageCallback(nextVoiceTag)
        onPersistLanguage(nextLang)
        recomputeSuggestions()
        if (target != null) {
            refreshLiveGrammarFix(target)
        } else if (nextLang != KeyboardLanguage.BANGLA_PHONETIC) {
            _state.update { it.copy(liveGrammarFix = null, hasGrammarIssues = false) }
        }
    }

    fun setLayer(layer: KeyboardLayer) {
        _state.update { it.copy(activeLayer = layer) }
    }

    private fun commitCurrentComposingIfAny(target: KeyboardInputTarget) {
        val current = _state.value
        if (current.composingToken.isEmpty()) return
        val text = if (current.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC) {
            lastOutput.autoCommitTextOnSpace ?: current.composingPreview.ifEmpty { current.composingToken }
        } else {
            current.composingToken
        }
        target.commitText(text)
        recordCommitted(word = text, raw = current.composingToken)
    }

    private fun recordCommitted(word: String, raw: String) {
        val cleanWord = word.trim()
        val priorWords = _state.value.recentCommittedWords
        val updatedWords = (priorWords + cleanWord).takeLast(6)
        recentRawTokens = (recentRawTokens + raw.trim().lowercase()).takeLast(6)
        if (cleanWord.isNotEmpty()) {
            onObserveCommittedWord(cleanWord, priorWords, _state.value.settings.activeLanguage)
        }
        _state.update {
            it.copy(
                composingToken = "",
                composingPreview = "",
                recentCommittedWords = updatedWords,
            )
        }
    }

    private fun recomputeSuggestions() {
        val current = _state.value
        val output = evaluateEngine(
            token = current.composingToken,
            recentCommitted = current.recentCommittedWords,
            settings = current.settings,
            phrases = current.customPhrases,
        )
        lastOutput = output
        _state.update { it.copy(suggestions = output.candidates) }
    }

    private fun evaluateEngine(
        token: String,
        recentCommitted: List<String>,
        settings: KeyboardSettings,
        phrases: List<CustomPhraseEntity>,
    ): EngineOutput = engine.computeSuggestions(
        composingToken = token,
        recentCommittedWords = recentCommitted,
        recentRawTokens = recentRawTokens,
        language = settings.activeLanguage,
        customPhrases = phrases,
        banglaAutoCorrect = settings.banglaAutoCorrect,
        englishAutoCorrect = settings.englishAutoCorrect,
        personalWords = personalWords,
        personalBigrams = personalBigrams,
    )

    private fun refreshLiveGrammarFix(target: KeyboardInputTarget) {
        val current = _state.value
        if (!current.settings.banglaSpellingGrammarCheck ||
            current.settings.activeLanguage != KeyboardLanguage.BANGLA_PHONETIC ||
            current.composingToken.isNotEmpty()
        ) {
            if (current.liveGrammarFix != null || (current.hasGrammarIssues && !current.settings.banglaSpellingGrammarCheck)) {
                _state.update {
                    it.copy(
                        liveGrammarFix = null,
                        hasGrammarIssues = if (current.settings.banglaSpellingGrammarCheck &&
                            current.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC
                        ) {
                            it.hasGrammarIssues
                        } else {
                            false
                        },
                    )
                }
            }
            return
        }
        val before = target.getTextBeforeCursor(280)
        val fix = BanglaGrammarEngine.detectLatestFix(before)
        val hasIssues = fix != null || BanglaGrammarEngine.hasGrammarIssues(before)
        _state.update {
            it.copy(
                liveGrammarFix = fix,
                hasGrammarIssues = hasIssues,
            )
        }
    }

    private fun countCharsForLastWords(beforeCursor: String, wordCount: Int): Int {
        if (beforeCursor.isEmpty() || wordCount <= 0) return 0
        var idx = beforeCursor.length - 1
        var wordsSeen = 0
        // Skip trailing whitespace
        while (idx >= 0 && beforeCursor[idx].isWhitespace()) {
            idx--
        }
        while (idx >= 0 && wordsSeen < wordCount) {
            while (idx >= 0 && !beforeCursor[idx].isWhitespace()) {
                idx--
            }
            wordsSeen++
            if (wordsSeen < wordCount) {
                while (idx >= 0 && beforeCursor[idx].isWhitespace()) {
                    idx--
                }
            }
        }
        return beforeCursor.length - 1 - idx
    }
}
