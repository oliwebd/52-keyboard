package com.example.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BornoKeyApplication
import com.example.data.db.CustomPhraseEntity
import com.example.data.db.PersonalWordEntity
import com.example.data.prefs.KeyboardLanguage
import com.example.data.prefs.KeyboardSettings
import com.example.data.prefs.ThemeMode
import com.example.engine.BanglaGrammarEngine
import com.example.engine.BanglaProofreadResult
import com.example.ime.BornoInputMethodService
import com.example.ime.KeyboardInputTarget
import com.example.ime.KeyboardSessionController
import com.example.ime.VoiceRecognizerController
import com.example.ime.VoiceTypingStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImeSetupStatus(
    val isEnabled: Boolean = false,
    val isSelected: Boolean = false,
)

data class PlaygroundEditorState(
    val committedText: String = "",
    val composingText: String = "",
    val messages: List<String> = listOf(
        "আসসালামু আলাইকুম! কেমন আছেন?",
        "Type \"ki obsta\", \"ki khbr\", or \"Ami vlo aci\" below 👇",
    ),
)

class BornoViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BornoKeyApplication
    private val prefsRepo = app.preferencesRepository
    private val phraseRepo = app.phraseRepository
    private val personalRepo = app.personalDictionaryRepository

    val settings: StateFlow<KeyboardSettings> = prefsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), KeyboardSettings())

    val customPhrases: StateFlow<List<CustomPhraseEntity>> = phraseRepo.allPhrases
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val learnedWords: StateFlow<List<PersonalWordEntity>> = personalRepo.learnedWords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val learnedItemCount: StateFlow<Int> = combine(
        personalRepo.personalWordCount,
        customPhrases,
    ) { wordCount, phrases ->
        wordCount + phrases.count { it.isAutoLearned }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _imeStatus = MutableStateFlow(ImeSetupStatus())
    val imeStatus: StateFlow<ImeSetupStatus> = _imeStatus.asStateFlow()

    private val _playgroundEditor = MutableStateFlow(PlaygroundEditorState())
    val playgroundEditor: StateFlow<PlaygroundEditorState> = _playgroundEditor.asStateFlow()

    val playgroundProofread: StateFlow<BanglaProofreadResult?> = combine(
        _playgroundEditor,
        settings,
    ) { editor, currentSettings ->
        if (!currentSettings.banglaSpellingGrammarCheck || editor.committedText.isBlank()) {
            null
        } else {
            val result = BanglaGrammarEngine.proofread(
                inputText = editor.committedText,
                convertPhoneticRoman = true,
            )
            if (result.hasChanges) result else null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private var sessionRawDraftTokens = mutableListOf<String>()

    private val clipboardRepo = app.clipboardRepository

    private val _micPermissionRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val micPermissionRequests: SharedFlow<Unit> = _micPermissionRequests.asSharedFlow()

    private val voiceController: VoiceRecognizerController by lazy {
        VoiceRecognizerController(
            context = app,
            onPartialResult = { partial ->
                playgroundController.onVoicePartialText(partial, playgroundInputTarget)
            },
            onFinalResult = { finalText ->
                playgroundController.onVoiceFinalText(finalText, playgroundInputTarget)
            },
            onCancelled = {
                playgroundController.onVoiceClearPartial(playgroundInputTarget)
            },
        )
    }

    val playgroundController: KeyboardSessionController = KeyboardSessionController(
        onIncrementPhraseUsage = { phraseId ->
            viewModelScope.launch(Dispatchers.IO) {
                phraseRepo.recordUsage(phraseId)
            }
        },
        onPersistLanguage = { lang ->
            viewModelScope.launch(Dispatchers.IO) {
                prefsRepo.setActiveLanguage(lang)
            }
        },
        onObserveCommittedPhrase = { rawShortcut, expansion, lang ->
            val cat = if (lang == KeyboardLanguage.BANGLA_PHONETIC) "Bangla" else "English"
            viewModelScope.launch(Dispatchers.IO) {
                phraseRepo.observeCommittedPhrase(rawShortcut, expansion, cat)
            }
        },
        onObserveCommittedWord = { word, priorContext, _ ->
            viewModelScope.launch(Dispatchers.IO) {
                personalRepo.observeCommittedWord(word, priorContext)
            }
        },
        onLearnChoice = { roman, choice ->
            viewModelScope.launch(Dispatchers.IO) {
                personalRepo.learnChoice(roman, choice)
            }
        },
        onToggleClipboardPinCallback = { id ->
            clipboardRepo.togglePin(id)
        },
        onDeleteClipboardEntryCallback = { id ->
            clipboardRepo.removeEntry(id)
        },
        onBatchDeleteClipboardCallback = { ids ->
            clipboardRepo.removeEntries(ids)
        },
        onBatchPinClipboardCallback = { ids ->
            clipboardRepo.pinEntries(ids)
        },
        onClearClipboardCallback = {
            clipboardRepo.clearUnpinned()
        },
        onSetClipboardEnabledCallback = { enabled ->
            setClipboardEnabled(enabled)
        },
        onRefreshClipboardCallback = {
            clipboardRepo.refreshFromSystemClipboard()
        },
        onStartVoiceCallback = { tag ->
            voiceController.startListening(tag)
        },
        onStopVoiceCallback = {
            voiceController.stopListening()
        },
        onCancelVoiceCallback = {
            voiceController.cancelListening()
        },
        onSetVoiceLanguageCallback = { tag ->
            voiceController.setLanguageTag(tag)
        },
        onSetVoiceSoftBoostCallback = { enabled ->
            voiceController.setSoftVoiceBoost(enabled, restartIfListening = true)
            setVoiceSoftBoost(enabled)
        },
        onRequestMicPermissionCallback = {
            _micPermissionRequests.tryEmit(Unit)
        },
    )

    val playgroundInputTarget = object : KeyboardInputTarget {
        override fun setComposingText(text: String) {
            _playgroundEditor.update { it.copy(composingText = text) }
        }

        override fun commitText(text: String) {
            _playgroundEditor.update {
                it.copy(
                    committedText = it.committedText + text,
                    composingText = "",
                )
            }
        }

        override fun finishComposingText() {
            _playgroundEditor.update {
                it.copy(
                    committedText = it.committedText + it.composingText,
                    composingText = "",
                )
            }
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
            _playgroundEditor.update { state ->
                val safeDrop = beforeLength.coerceAtMost(state.committedText.length)
                state.copy(committedText = state.committedText.dropLast(safeDrop))
            }
        }

        override fun getTextBeforeCursor(maxChars: Int): String {
            return _playgroundEditor.value.committedText.takeLast(maxChars)
        }

        override fun sendEnter() {
            sendPlaygroundMessage()
        }

        override fun switchSystemKeyboard() {
            val imm = app.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }
    }

    init {
        refreshImeStatus()
        refreshClipboard()
        viewModelScope.launch {
            settings.collect { s ->
                clipboardRepo.isEnabled = s.clipboardEnabled
                voiceController.setSoftVoiceBoost(s.voiceSoftBoost, restartIfListening = false)
                playgroundController.updateSettings(s)
            }
        }
        viewModelScope.launch {
            customPhrases.collect { list ->
                playgroundController.updateCustomPhrases(list)
            }
        }
        viewModelScope.launch {
            clipboardRepo.entries.collect { entries ->
                playgroundController.updateClipboardEntries(entries)
            }
        }
        viewModelScope.launch {
            combine(
                personalRepo.personalWordsMap,
                personalRepo.personalBigramsMap,
            ) { words, bigrams -> words to bigrams }.collect { (words, bigrams) ->
                playgroundController.updatePersonalDictionary(words, bigrams)
            }
        }
        viewModelScope.launch {
            voiceController.voiceState.collect { vs ->
                playgroundController.updateVoiceState(vs)
            }
        }
    }

    fun onMicPermissionResult(granted: Boolean) {
        val wasNeedsPermission = playgroundController.state.value.voiceState.status == VoiceTypingStatus.NEEDS_PERMISSION
        voiceController.refreshPermissionState()
        if (granted && wasNeedsPermission) {
            playgroundController.startOrRetryVoiceTyping()
        }
    }

    override fun onCleared() {
        voiceController.destroy()
        super.onCleared()
    }

    fun refreshClipboard() {
        clipboardRepo.refreshFromSystemClipboard()
    }

    fun refreshImeStatus() {
        val imm = app.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val expectedComponent = ComponentName(app, BornoInputMethodService::class.java)
        val enabledList = imm?.enabledInputMethodList.orEmpty()
        val isEnabled = enabledList.any {
            it.packageName == app.packageName && it.serviceName == BornoInputMethodService::class.java.name
        }
        val defaultIme = Settings.Secure.getString(
            app.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        )
        val isSelected = defaultIme == expectedComponent.flattenToShortString() ||
            defaultIme == expectedComponent.flattenToString()

        _imeStatus.value = ImeSetupStatus(isEnabled = isEnabled, isSelected = isSelected)
    }

    fun sendPlaygroundMessage() {
        val state = _playgroundEditor.value
        val full = (state.committedText + state.composingText).trim()
        if (full.isEmpty()) return
        val lang = settings.value.activeLanguage
        val cat = if (lang == KeyboardLanguage.BANGLA_PHONETIC) "Bangla" else "English"
        val rawShortcut = sessionRawDraftTokens.joinToString(" ").ifEmpty { full.lowercase() }
        viewModelScope.launch(Dispatchers.IO) {
            phraseRepo.observeCommittedPhrase(
                rawShortcut = rawShortcut,
                expansion = full,
                category = cat,
            )
        }
        sessionRawDraftTokens.clear()
        _playgroundEditor.update {
            it.copy(
                committedText = "",
                composingText = "",
                messages = it.messages + full,
            )
        }
        playgroundController.clearSessionHistory()
    }

    fun savePlaygroundDraftToDictionary() {
        val state = _playgroundEditor.value
        val full = (state.committedText + state.composingText).trim()
        if (full.isEmpty()) return
        val lang = settings.value.activeLanguage
        val cat = if (lang == KeyboardLanguage.BANGLA_PHONETIC) "Bangla" else "English"
        val shortcut = sessionRawDraftTokens.joinToString(" ")
            .ifEmpty { full.lowercase().take(24) }
        viewModelScope.launch(Dispatchers.IO) {
            phraseRepo.addPhrase(
                shortcut = shortcut,
                expansion = full,
                category = cat,
                isAutoLearned = false,
            )
        }
    }

    fun clearPlaygroundDraft() {
        sessionRawDraftTokens.clear()
        _playgroundEditor.update { it.copy(committedText = "", composingText = "") }
        playgroundController.clearSessionHistory()
    }

    fun applyPlaygroundProofreadFix() {
        val committed = _playgroundEditor.value.committedText
        if (committed.isBlank()) return
        val proof = BanglaGrammarEngine.proofread(committed, convertPhoneticRoman = true)
        if (!proof.hasChanges) return
        _playgroundEditor.update {
            it.copy(
                committedText = proof.correctedText,
                composingText = "",
            )
        }
        playgroundController.resetComposing()
    }

    fun simulateSampleTyping(sampleRoman: String) {
        clearPlaygroundDraft()
        sessionRawDraftTokens.addAll(sampleRoman.lowercase().split(" ").filter { it.isNotBlank() })
        if (settings.value.activeLanguage != KeyboardLanguage.BANGLA_PHONETIC) {
            setActiveLanguage(KeyboardLanguage.BANGLA_PHONETIC)
        }
        for (ch in sampleRoman) {
            if (ch == ' ') {
                playgroundController.onSpace(playgroundInputTarget)
            } else {
                playgroundController.onKeyPress(ch.toString(), playgroundInputTarget)
            }
        }
        // Finish with space so user sees auto-corrected result immediately, while keeping multi-word suggestion if any
        val currentSuggestions = playgroundController.state.value.suggestions
        val multiCustom = currentSuggestions.firstOrNull { it.isCustomPhrase && it.replaceRecentWordCount > 0 }
        if (multiCustom != null) {
            playgroundController.onSuggestionSelected(multiCustom, playgroundInputTarget)
        } else {
            playgroundController.onSpace(playgroundInputTarget)
        }
    }

    fun toggleThemeQuick() {
        val next = when (settings.value.themeMode) {
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.AMOLED
            ThemeMode.AMOLED -> ThemeMode.LIGHT
            ThemeMode.SYSTEM -> ThemeMode.DARK
        }
        setThemeMode(next)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setThemeMode(mode) }
    }

    fun setActiveLanguage(language: KeyboardLanguage) {
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setActiveLanguage(language) }
    }

    fun setBanglaAutoCorrect(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setBanglaAutoCorrect(enabled) }
    }

    fun setEnglishAutoCorrect(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setEnglishAutoCorrect(enabled) }
    }

    fun setBanglaSpellingGrammarCheck(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setBanglaSpellingGrammarCheck(enabled) }
    }

    fun setShowNumberRow(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setShowNumberRow(enabled) }
    }

    fun setShowBanglaHints(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setShowBanglaHints(enabled) }
    }

    fun setShowKeyPopup(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setShowKeyPopup(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setHapticFeedback(enabled) }
    }

    fun setDoubleSpaceDari(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setDoubleSpaceDari(enabled) }
    }

    fun setClipboardEnabled(enabled: Boolean) {
        clipboardRepo.isEnabled = enabled
        if (!enabled) {
            clipboardRepo.clearUnpinned()
        } else {
            clipboardRepo.refreshFromSystemClipboard()
        }
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setClipboardEnabled(enabled) }
    }

    fun setVoiceSoftBoost(enabled: Boolean) {
        voiceController.setSoftVoiceBoost(enabled, restartIfListening = true)
        viewModelScope.launch(Dispatchers.IO) { prefsRepo.setVoiceSoftBoost(enabled) }
    }

    fun addPhrase(shortcut: String, expansion: String, category: String) {
        viewModelScope.launch(Dispatchers.IO) {
            phraseRepo.addPhrase(shortcut, expansion, category)
        }
    }

    fun updatePhrase(phrase: CustomPhraseEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            phraseRepo.updatePhrase(phrase)
        }
    }

    fun deletePhrase(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            phraseRepo.deletePhrase(id)
        }
    }

    fun deleteLearnedWord(normalizedWord: String) {
        viewModelScope.launch(Dispatchers.IO) {
            personalRepo.deleteWord(normalizedWord)
        }
    }

    fun clearLearnedDictionary() {
        viewModelScope.launch(Dispatchers.IO) {
            personalRepo.clearAllLearnedData()
        }
    }
}
