package com.example.ime

import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.BornoKeyApplication
import com.example.MainActivity
import com.example.data.prefs.ThemeMode
import com.example.ui.theme.BornoKeyTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * System Android InputMethodService exposing BornoKey across all apps on the device.
 */
class BornoInputMethodService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private lateinit var controller: KeyboardSessionController
    private lateinit var voiceController: VoiceRecognizerController

    private val inputTarget = object : KeyboardInputTarget {
        override fun setComposingText(text: String) {
            currentInputConnection?.setComposingText(text, 1)
        }

        override fun commitText(text: String) {
            currentInputConnection?.commitText(text, 1)
        }

        override fun finishComposingText() {
            currentInputConnection?.finishComposingText()
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
            currentInputConnection?.deleteSurroundingText(beforeLength, afterLength)
        }

        override fun getTextBeforeCursor(maxChars: Int): String {
            return currentInputConnection?.getTextBeforeCursor(maxChars, 0)?.toString().orEmpty()
        }

        override fun sendEnter() {
            val ic = currentInputConnection ?: return
            val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
                ?: EditorInfo.IME_ACTION_NONE
            if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(action)
            } else {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        }

        override fun switchSystemKeyboard() {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }

        override fun openSettings() {
            val intent = Intent(this@BornoInputMethodService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        val app = application as BornoKeyApplication
        voiceController = VoiceRecognizerController(
            context = this,
            onPartialResult = { partial ->
                controller.onVoicePartialText(partial, inputTarget)
            },
            onFinalResult = { finalText ->
                controller.onVoiceFinalText(finalText, inputTarget)
            },
            onCancelled = {
                controller.onVoiceClearPartial(inputTarget)
            },
        )

        controller = KeyboardSessionController(
            onIncrementPhraseUsage = { phraseId ->
                serviceScope.launch(Dispatchers.IO) {
                    app.phraseRepository.recordUsage(phraseId)
                }
            },
            onPersistLanguage = { lang ->
                serviceScope.launch(Dispatchers.IO) {
                    app.preferencesRepository.setActiveLanguage(lang)
                }
            },
            onObserveCommittedPhrase = { rawShortcut, expansion, lang ->
                val cat = if (lang == com.example.data.prefs.KeyboardLanguage.BANGLA_PHONETIC) "Bangla" else "English"
                serviceScope.launch(Dispatchers.IO) {
                    app.phraseRepository.observeCommittedPhrase(rawShortcut, expansion, cat)
                }
            },
            onObserveCommittedWord = { word, priorContext, _ ->
                serviceScope.launch(Dispatchers.IO) {
                    app.personalDictionaryRepository.observeCommittedWord(word, priorContext)
                }
            },
            onLearnChoice = { roman, choice ->
                serviceScope.launch(Dispatchers.IO) {
                    app.personalDictionaryRepository.learnChoice(roman, choice)
                }
            },
            onToggleClipboardPinCallback = { id ->
                app.clipboardRepository.togglePin(id)
            },
            onDeleteClipboardEntryCallback = { id ->
                app.clipboardRepository.removeEntry(id)
            },
            onBatchDeleteClipboardCallback = { ids ->
                app.clipboardRepository.removeEntries(ids)
            },
            onBatchPinClipboardCallback = { ids ->
                app.clipboardRepository.pinEntries(ids)
            },
            onClearClipboardCallback = {
                app.clipboardRepository.clearUnpinned()
            },
            onSetClipboardEnabledCallback = { enabled ->
                app.clipboardRepository.isEnabled = enabled
                if (!enabled) {
                    app.clipboardRepository.clearUnpinned()
                } else {
                    app.clipboardRepository.refreshFromSystemClipboard()
                }
                serviceScope.launch(Dispatchers.IO) {
                    app.preferencesRepository.setClipboardEnabled(enabled)
                }
            },
            onRefreshClipboardCallback = {
                app.clipboardRepository.refreshFromSystemClipboard()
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
                serviceScope.launch(Dispatchers.IO) {
                    app.preferencesRepository.setVoiceSoftBoost(enabled)
                }
            },
            onRequestMicPermissionCallback = {
                val intent = Intent(this@BornoInputMethodService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(MainActivity.EXTRA_REQUEST_MIC_PERMISSION, true)
                }
                startActivity(intent)
            },
        )

        serviceScope.launch {
            voiceController.voiceState.collect { vs ->
                controller.updateVoiceState(vs)
            }
        }

        serviceScope.launch {
            app.preferencesRepository.settingsFlow.collect { settings ->
                app.clipboardRepository.isEnabled = settings.clipboardEnabled
                voiceController.setSoftVoiceBoost(settings.voiceSoftBoost, restartIfListening = false)
                controller.updateSettings(settings)
            }
        }
        serviceScope.launch {
            app.phraseRepository.allPhrases.collect { phrases ->
                controller.updateCustomPhrases(phrases)
            }
        }
        serviceScope.launch {
            app.clipboardRepository.entries.collect { entries ->
                controller.updateClipboardEntries(entries)
            }
        }
        serviceScope.launch {
            combine(
                app.personalDictionaryRepository.personalWordsMap,
                app.personalDictionaryRepository.personalBigramsMap,
            ) { words, bigrams -> words to bigrams }.collect { (words, bigrams) ->
                controller.updatePersonalDictionary(words, bigrams)
            }
        }
    }

    override fun onCreateInputView(): View {
        val decorView = window?.window?.decorView
        decorView?.setViewTreeLifecycleOwner(this)
        decorView?.setViewTreeViewModelStoreOwner(this)
        decorView?.setViewTreeSavedStateRegistryOwner(this)

        val app = application as BornoKeyApplication

        return ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@BornoInputMethodService)
            setViewTreeViewModelStoreOwner(this@BornoInputMethodService)
            setViewTreeSavedStateRegistryOwner(this@BornoInputMethodService)

            setContent {
                val state by controller.state.collectAsState()
                val palette = KeyboardPalettes.resolve(state.settings.themeMode, isSystemInDarkTheme())
                BornoKeyTheme(themeMode = state.settings.themeMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.boardBackground)
                            .navigationBarsPadding()
                            .padding(bottom = 12.dp),
                    ) {
                        GboardKeyboardView(
                            state = state,
                            controller = controller,
                            target = inputTarget,
                            onToggleThemeQuick = {
                                val nextTheme = when (state.settings.themeMode) {
                                    ThemeMode.LIGHT -> ThemeMode.DARK
                                    ThemeMode.DARK -> ThemeMode.AMOLED
                                    ThemeMode.AMOLED -> ThemeMode.LIGHT
                                    ThemeMode.SYSTEM -> ThemeMode.DARK
                                }
                                serviceScope.launch(Dispatchers.IO) {
                                    app.preferencesRepository.setThemeMode(nextTheme)
                                }
                            },
                            onOpenSettings = { inputTarget.openSettings() },
                        )
                    }
                }
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        val app = application as BornoKeyApplication
        app.clipboardRepository.refreshFromSystemClipboard()
        voiceController.refreshPermissionState()
        if (!restarting) {
            controller.clearSessionHistory()
            controller.setLayer(KeyboardLayer.LETTERS)
        } else {
            controller.resetComposing()
        }
    }

    override fun onWindowShown() {
        super.onWindowShown()
        (application as BornoKeyApplication).clipboardRepository.refreshFromSystemClipboard()
        voiceController.refreshPermissionState()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        voiceController.cancelListening()
        controller.resetComposing()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }

    override fun onDestroy() {
        voiceController.destroy()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        serviceScope.cancel()
        super.onDestroy()
    }
}
