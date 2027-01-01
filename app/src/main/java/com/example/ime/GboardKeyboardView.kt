package com.example.ime

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.North
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.clipboard.ClipboardEntry
import com.example.data.db.CustomPhraseEntity
import com.example.data.prefs.KeyboardLanguage
import com.example.data.prefs.ThemeMode
import com.example.engine.SuggestionCandidate
import com.example.ui.theme.HindSiliguriFamily
import com.example.ui.theme.PlusJakartaSansFamily
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun GboardKeyboardView(
    state: KeyboardUiState,
    controller: KeyboardSessionController,
    target: KeyboardInputTarget,
    onToggleThemeQuick: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    showSettingsButton: Boolean = true,
) {
    val systemDark = isSystemInDarkTheme()
    val palette = KeyboardPalettes.resolve(state.settings.themeMode, systemDark)
    val isDarkResolved = when (state.settings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val view = LocalView.current
    val context = LocalContext.current
    val hapticHelper = remember(context) { KeyboardHapticHelper(context) }

    val triggerTouchDownHaptic: () -> Unit = {
        if (state.settings.hapticFeedback) {
            hapticHelper.triggerKeyDown(view)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.boardBackground)
            .padding(bottom = 8.dp)
            .testTag("gboard_keyboard_root"),
    ) {
        // Top Gboard-style Paste/Clipboard + Animated Suggestions + Quick Toolbar Strip
        KeyboardTopStrip(
            state = state,
            palette = palette,
            isDarkResolved = isDarkResolved,
            showSettingsButton = showSettingsButton,
            onSuggestionClick = { candidate ->
                triggerTouchDownHaptic()
                controller.onSuggestionSelected(candidate, target)
            },
            onOpenClipboard = {
                triggerTouchDownHaptic()
                if (state.voiceState.status != VoiceTypingStatus.IDLE) {
                    controller.cancelOrDismissVoice(target)
                }
                val next = if (state.activeLayer == KeyboardLayer.CLIPBOARD) {
                    KeyboardLayer.LETTERS
                } else {
                    controller.refreshClipboardNow()
                    KeyboardLayer.CLIPBOARD
                }
                controller.setLayer(next)
            },
            onQuickPasteLatest = {
                triggerTouchDownHaptic()
                controller.onPasteLatestClipboard(target)
            },
            onOpenPhrases = {
                triggerTouchDownHaptic()
                if (state.voiceState.status != VoiceTypingStatus.IDLE) {
                    controller.cancelOrDismissVoice(target)
                }
                val next = if (state.activeLayer == KeyboardLayer.PHRASES) KeyboardLayer.LETTERS else KeyboardLayer.PHRASES
                controller.setLayer(next)
            },
            onOpenEmoji = {
                triggerTouchDownHaptic()
                if (state.voiceState.status != VoiceTypingStatus.IDLE) {
                    controller.cancelOrDismissVoice(target)
                }
                val next = if (state.activeLayer == KeyboardLayer.EMOJI) KeyboardLayer.LETTERS else KeyboardLayer.EMOJI
                controller.setLayer(next)
            },
            onToggleTheme = {
                triggerTouchDownHaptic()
                onToggleThemeQuick()
            },
            onOpenSettings = {
                triggerTouchDownHaptic()
                if (state.voiceState.status != VoiceTypingStatus.IDLE) {
                    controller.cancelOrDismissVoice(target)
                }
                onOpenSettings()
            },
            onOpenVoice = {
                triggerTouchDownHaptic()
                when (state.voiceState.status) {
                    VoiceTypingStatus.LISTENING -> controller.stopVoiceTyping()
                    VoiceTypingStatus.NEEDS_PERMISSION -> controller.requestMicPermission()
                    else -> controller.openVoiceTyping(target)
                }
            },
            onDismissVoice = {
                triggerTouchDownHaptic()
                controller.cancelOrDismissVoice(target)
            },
            onGrantMicPermission = {
                triggerTouchDownHaptic()
                controller.requestMicPermission()
            },
            onOpenGrammar = {
                triggerTouchDownHaptic()
                if (state.voiceState.status != VoiceTypingStatus.IDLE) {
                    controller.cancelOrDismissVoice(target)
                }
                if (state.activeLayer == KeyboardLayer.GRAMMAR) {
                    controller.setLayer(KeyboardLayer.LETTERS)
                } else {
                    controller.openGrammarAssistant(target)
                }
            },
            onApplyLiveGrammarFix = {
                triggerTouchDownHaptic()
                controller.onApplyLiveGrammarFix(target)
            },
        )

        Spacer(modifier = Modifier.height(4.dp))

        when (state.activeLayer) {
            KeyboardLayer.CLIPBOARD -> {
                ClipboardPanel(
                    entries = state.clipboardEntries,
                    clipboardEnabled = state.settings.clipboardEnabled,
                    palette = palette,
                    onToggleEnabled = { enabled ->
                        triggerTouchDownHaptic()
                        controller.onSetClipboardEnabled(enabled)
                    },
                    onPasteEntry = { entry ->
                        triggerTouchDownHaptic()
                        controller.onPasteClipboardText(entry.text, target)
                    },
                    onTogglePin = { id ->
                        triggerTouchDownHaptic()
                        controller.onToggleClipboardPin(id)
                    },
                    onDeleteEntry = { id ->
                        triggerTouchDownHaptic()
                        controller.onDeleteClipboardEntry(id)
                    },
                    onBatchPin = { ids ->
                        triggerTouchDownHaptic()
                        controller.onBatchPinClipboard(ids)
                    },
                    onBatchDelete = { ids ->
                        triggerTouchDownHaptic()
                        controller.onBatchDeleteClipboard(ids)
                    },
                    onClearUnpinned = {
                        triggerTouchDownHaptic()
                        controller.onClearClipboard()
                    },
                    onBackToLetters = {
                        triggerTouchDownHaptic()
                        controller.setLayer(KeyboardLayer.LETTERS)
                    },
                )
            }

            KeyboardLayer.EMOJI -> {
                EmojiAndReactionsPanel(
                    palette = palette,
                    onPressHaptic = triggerTouchDownHaptic,
                    onEmojiClick = { emoji ->
                        triggerTouchDownHaptic()
                        controller.onQuickInsertText(emoji, target)
                    },
                    onReactionClick = { reaction ->
                        triggerTouchDownHaptic()
                        controller.onQuickInsertText(reaction, target)
                    },
                    onBackToLetters = { controller.setLayer(KeyboardLayer.LETTERS) },
                    onBackspace = { controller.onBackspace(target) },
                )
            }

            KeyboardLayer.PHRASES -> {
                QuickPhrasesPanel(
                    phrases = state.customPhrases,
                    palette = palette,
                    onPhraseClick = { phrase ->
                        triggerTouchDownHaptic()
                        controller.onQuickInsertText(phrase.expansion, target, phrase.id)
                    },
                    onBackToLetters = {
                        triggerTouchDownHaptic()
                        controller.setLayer(KeyboardLayer.LETTERS)
                    },
                    onOpenSettings = onOpenSettings,
                )
            }

            KeyboardLayer.SYMBOLS_1, KeyboardLayer.SYMBOLS_2 -> {
                SymbolsKeyboardGrid(
                    isPage2 = state.activeLayer == KeyboardLayer.SYMBOLS_2,
                    palette = palette,
                    isBangla = state.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC,
                    showPopup = state.settings.showKeyPopup,
                    onPressHaptic = triggerTouchDownHaptic,
                    onKey = { key -> controller.onKeyPress(key, target) },
                    onTogglePage = {
                        controller.setLayer(
                            if (state.activeLayer == KeyboardLayer.SYMBOLS_1) KeyboardLayer.SYMBOLS_2 else KeyboardLayer.SYMBOLS_1
                        )
                    },
                    onBackToLetters = { controller.setLayer(KeyboardLayer.LETTERS) },
                    onBackspace = { controller.onBackspace(target) },
                    onBackspaceRepeat = { controller.onBackspace(target) },
                    onSpace = { controller.onSpace(target) },
                    onEnter = { controller.onEnter(target) },
                )
            }

            KeyboardLayer.GRAMMAR -> {
                GrammarAssistantPanel(
                    proofread = state.grammarProofread,
                    palette = palette,
                    onPressHaptic = triggerTouchDownHaptic,
                    onApplyFixes = { controller.applyFullGrammarCorrection(target) },
                    onRefresh = { controller.refreshGrammarAssistant(target) },
                    onBackToLetters = { controller.setLayer(KeyboardLayer.LETTERS) },
                )
            }

            KeyboardLayer.LETTERS -> {
                LettersKeyboardGrid(
                    state = state,
                    palette = palette,
                    onPressHaptic = triggerTouchDownHaptic,
                    onKey = { key -> controller.onKeyPress(key, target) },
                    onShift = { controller.onShiftToggle() },
                    onBackspace = { controller.onBackspace(target) },
                    onBackspaceRepeat = { controller.onBackspace(target) },
                    onSwitchSymbols = { controller.setLayer(KeyboardLayer.SYMBOLS_1) },
                    onSwitchLanguage = { controller.onLanguageToggle(target) },
                    onSpace = { controller.onSpace(target) },
                    onSpaceLong = { target.switchSystemKeyboard() },
                    onEnter = { controller.onEnter(target) },
                )
            }
        }
    }
}

@Composable
private fun KeyboardTopStrip(
    state: KeyboardUiState,
    palette: KeyboardPalette,
    isDarkResolved: Boolean,
    showSettingsButton: Boolean,
    onSuggestionClick: (SuggestionCandidate) -> Unit,
    onOpenClipboard: () -> Unit,
    onQuickPasteLatest: () -> Unit,
    onOpenPhrases: () -> Unit,
    onOpenEmoji: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVoice: () -> Unit,
    onDismissVoice: () -> Unit,
    onGrantMicPermission: () -> Unit,
    onOpenGrammar: () -> Unit,
    onApplyLiveGrammarFix: () -> Unit,
) {
    val isComposing = state.composingToken.isNotEmpty()
    val isVoiceStripActive = state.voiceState.status != VoiceTypingStatus.IDLE ||
        !state.voiceState.errorMessage.isNullOrBlank()
    val latestClip = state.clipboardEntries.firstOrNull()
    val stripMode = when {
        isComposing -> 1
        isVoiceStripActive -> 2
        else -> 0
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(palette.stripBackground)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        AnimatedContent(
            targetState = stripMode,
            transitionSpec = {
                (fadeIn(tween(140)) + slideInVertically(tween(140)) { it / 4 }) togetherWith
                    (fadeOut(tween(100)) + slideOutVertically(tween(100)) { -it / 4 })
            },
            label = "top_strip_mode",
        ) { mode ->
            when (mode) {
                1 -> {
                    // Full-width animated Top 3 Predictive / Auto-Correct Suggestions
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val visibleCandidates = state.suggestions.take(3)
                        visibleCandidates.forEachIndexed { index, candidate ->
                            if (index > 0) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(20.dp)
                                        .background(palette.divider),
                                )
                            }
                            SuggestionChipItem(
                                candidate = candidate,
                                palette = palette,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("suggestion_chip_$index"),
                                onClick = { onSuggestionClick(candidate) },
                            )
                        }
                        if (visibleCandidates.isEmpty()) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                2 -> {
                    InlineVoiceTopBar(
                        voiceState = state.voiceState,
                        palette = palette,
                        onMicOrRetryClick = onOpenVoice,
                        onGrantMicPermission = onGrantMicPermission,
                        onDismissVoice = onDismissVoice,
                    )
                }

                else -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Top-Left: Clipboard + 1-tap Paste chip
                    StripIconButton(
                        icon = Icons.Filled.ContentPaste,
                        contentDesc = "Clipboard & paste",
                        active = state.activeLayer == KeyboardLayer.CLIPBOARD,
                        palette = palette,
                        testTag = "keyboard_clipboard_btn",
                        onClick = onOpenClipboard,
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    val liveFix = state.liveGrammarFix
                    val showLiveGrammarFix = liveFix != null &&
                        state.settings.banglaSpellingGrammarCheck &&
                        state.activeLayer == KeyboardLayer.LETTERS
                    val showNextWordPredictions = !showLiveGrammarFix &&
                        state.activeLayer == KeyboardLayer.LETTERS &&
                        state.recentCommittedWords.isNotEmpty() &&
                        state.suggestions.isNotEmpty()

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showLiveGrammarFix,
                            enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.94f, animationSpec = tween(140)),
                            exit = fadeOut(tween(100)),
                        ) {
                            if (liveFix != null) {
                                val origTrim = liveFix.originalSnippet.trim()
                                val replTrim = liveFix.replacement.trim()
                                val chipLabel = if (origTrim.isNotEmpty() && origTrim != replTrim && origTrim.length + replTrim.length <= 16) {
                                    "$origTrim → $replTrim"
                                } else {
                                    replTrim
                                }
                                Surface(
                                    color = palette.pillActiveBackground,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(onClick = onApplyLiveGrammarFix)
                                        .semantics { contentDescription = liveFix.reason }
                                        .testTag("keyboard_live_grammar_fix_chip"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoFixHigh,
                                            contentDescription = null,
                                            tint = palette.pillActiveText,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = chipLabel,
                                            fontFamily = HindSiliguriFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = palette.pillActiveText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = !showLiveGrammarFix &&
                                !showNextWordPredictions &&
                                state.settings.clipboardEnabled &&
                                latestClip != null &&
                                state.activeLayer != KeyboardLayer.CLIPBOARD,
                            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.94f, animationSpec = tween(150)),
                            exit = fadeOut(tween(100)),
                        ) {
                            if (latestClip != null) {
                                val clipLabel = if (latestClip.isSensitive) {
                                    "Paste ••••"
                                } else {
                                    latestClip.text.replace('\n', ' ').trim()
                                }
                                Surface(
                                    color = palette.pillBackground,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(onClick = onQuickPasteLatest)
                                        .testTag("keyboard_quick_paste_chip"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Text(
                                            text = "Paste",
                                            fontFamily = PlusJakartaSansFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = palette.pillActiveText,
                                            maxLines = 1,
                                        )
                                        Text(
                                            text = clipLabel,
                                            fontFamily = HindSiliguriFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 12.sp,
                                            color = palette.keyText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = showNextWordPredictions,
                            enter = fadeIn(tween(140)),
                            exit = fadeOut(tween(100)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                state.suggestions.take(3).forEachIndexed { index, candidate ->
                                    if (index > 0) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(18.dp)
                                                .background(palette.divider),
                                        )
                                    }
                                    SuggestionChipItem(
                                        candidate = candidate,
                                        palette = palette,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("suggestion_chip_$index"),
                                        onClick = { onSuggestionClick(candidate) },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(3.dp))

                    // Right Quick Toolbar (Language switch on bottom Globe key)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        StripIconButton(
                            icon = Icons.Filled.Spellcheck,
                            contentDesc = "Bangla spelling & grammar check",
                            active = state.activeLayer == KeyboardLayer.GRAMMAR,
                            palette = palette,
                            testTag = "keyboard_grammar_btn",
                            showBadgeDot = state.hasGrammarIssues &&
                                state.settings.banglaSpellingGrammarCheck &&
                                state.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC,
                            onClick = onOpenGrammar,
                        )
                        StripIconButton(
                            icon = Icons.Filled.Bolt,
                            contentDesc = "Quick phrases",
                            active = state.activeLayer == KeyboardLayer.PHRASES,
                            palette = palette,
                            testTag = "keyboard_phrases_btn",
                            onClick = onOpenPhrases,
                        )
                        StripIconButton(
                            icon = Icons.Filled.EmojiEmotions,
                            contentDesc = "Emoji",
                            active = state.activeLayer == KeyboardLayer.EMOJI,
                            palette = palette,
                            testTag = "keyboard_emoji_btn",
                            onClick = onOpenEmoji,
                        )
                        StripIconButton(
                            icon = if (isDarkResolved) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDesc = "Toggle dark mode",
                            active = false,
                            palette = palette,
                            testTag = "keyboard_theme_btn",
                            onClick = onToggleTheme,
                        )
                        if (showSettingsButton) {
                            StripIconButton(
                                icon = Icons.Filled.Settings,
                                contentDesc = "Keyboard settings",
                                active = false,
                                palette = palette,
                                testTag = "keyboard_settings_btn",
                                onClick = onOpenSettings,
                            )
                        }
                        StripIconButton(
                            icon = Icons.Filled.Mic,
                            contentDesc = "Voice typing",
                            active = state.voiceState.status == VoiceTypingStatus.LISTENING,
                            palette = palette,
                            testTag = "keyboard_voice_btn",
                            onClick = onOpenVoice,
                        )
                    }
                }
            }
        }
    }
}
}

@Composable
private fun InlineVoiceTopBar(
    voiceState: VoiceTypingState,
    palette: KeyboardPalette,
    onMicOrRetryClick: () -> Unit,
    onGrantMicPermission: () -> Unit,
    onDismissVoice: () -> Unit,
) {
    val isListening = voiceState.status == VoiceTypingStatus.LISTENING
    val isBangla = voiceState.languageTag.startsWith("bn")
    val isNeedsPermission = voiceState.status == VoiceTypingStatus.NEEDS_PERMISSION
    val animatedRms by animateFloatAsState(
        targetValue = if (isListening) voiceState.rmsLevel else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "inline_voice_rms",
    )

    val statusText = when {
        voiceState.partialText.isNotBlank() -> voiceState.partialText
        isNeedsPermission -> if (isBangla) "মাইক অনুমতি দিন (Tap)" else "Allow Microphone (Tap)"
        isListening && isBangla -> "বলুন… (থামাতে ■)"
        isListening -> "Listening… tap ■ to stop"
        voiceState.status == VoiceTypingStatus.PROCESSING -> if (isBangla) "প্রসেসিং হচ্ছে…" else "Processing…"
        !voiceState.errorMessage.isNullOrBlank() -> voiceState.errorMessage
        else -> if (isBangla) "আবার বলতে ট্যাপ করুন" else "Tap mic to speak"
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .testTag("voice_inline_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            color = if (isListening) palette.pillActiveBackground else palette.pillBackground,
            shape = RoundedCornerShape(17.dp),
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .clickable {
                    if (isNeedsPermission) onGrantMicPermission() else onMicOrRetryClick()
                }
                .testTag(if (isNeedsPermission) "voice_grant_mic_btn" else "voice_inline_status_pill"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = if (isListening || isNeedsPermission) palette.accentKeySurface else palette.hintText,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer {
                            val s = if (isListening) (1f + animatedRms * 0.35f).coerceAtMost(1.35f) else 1f
                            scaleX = s
                            scaleY = s
                        },
                )
                Text(
                    text = statusText,
                    fontFamily = HindSiliguriFamily,
                    fontWeight = if (voiceState.partialText.isNotBlank() || isNeedsPermission) {
                        FontWeight.SemiBold
                    } else {
                        FontWeight.Medium
                    },
                    fontSize = 13.sp,
                    color = if (isListening || isNeedsPermission) palette.pillActiveText else palette.keyText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        StripIconButton(
            icon = Icons.Filled.Close,
            contentDesc = "Cancel voice typing",
            active = false,
            palette = palette,
            testTag = "voice_inline_cancel_btn",
            onClick = onDismissVoice,
        )

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (isListening) palette.accentKeySurface else palette.pillActiveBackground)
                .clickable(onClick = if (isNeedsPermission) onGrantMicPermission else onMicOrRetryClick)
                .testTag("keyboard_voice_btn"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                contentDescription = if (isListening) "Stop voice typing" else "Start voice typing",
                tint = if (isListening) palette.onAccentKey else palette.pillActiveText,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SuggestionChipItem(
    candidate: SuggestionCandidate,
    palette: KeyboardPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val targetBg = when {
        candidate.isCustomPhrase -> palette.pillActiveBackground
        candidate.isPrimaryAutoCorrect -> palette.pillBackground
        else -> Color.Transparent
    }
    val targetTextColor = when {
        candidate.isCustomPhrase || candidate.isPrimaryAutoCorrect -> palette.pillActiveText
        else -> palette.keyText
    }
    val animatedBg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(120),
        label = "suggestion_bg",
    )
    val animatedText by animateColorAsState(
        targetValue = targetTextColor,
        animationSpec = tween(120),
        label = "suggestion_text",
    )

    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(animatedBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = candidate.text,
            transitionSpec = {
                (fadeIn(tween(115)) + scaleIn(initialScale = 0.94f, animationSpec = tween(115))) togetherWith
                    fadeOut(tween(80))
            },
            label = "suggestion_word",
        ) { displayWord ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (candidate.isCustomPhrase) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = palette.pillActiveText,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text(
                    text = displayWord,
                    fontFamily = HindSiliguriFamily,
                    fontWeight = if (candidate.isPrimaryAutoCorrect || candidate.isCustomPhrase) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 15.sp,
                    color = animatedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StripIconButton(
    icon: ImageVector,
    contentDesc: String,
    active: Boolean,
    palette: KeyboardPalette,
    testTag: String,
    showBadgeDot: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(30.dp)
            .height(34.dp)
            .clip(CircleShape)
            .background(if (active) palette.pillActiveBackground else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = if (active) palette.pillActiveText else palette.hintText,
            modifier = Modifier.size(18.dp),
        )
        if (showBadgeDot && !active) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 4.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(palette.accentKeySurface),
            )
        }
    }
}

@Composable
private fun LettersKeyboardGrid(
    state: KeyboardUiState,
    palette: KeyboardPalette,
    onPressHaptic: () -> Unit,
    onKey: (String) -> Unit,
    onShift: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceRepeat: () -> Unit,
    onSwitchSymbols: () -> Unit,
    onSwitchLanguage: () -> Unit,
    onSpace: () -> Unit,
    onSpaceLong: () -> Unit,
    onEnter: () -> Unit,
) {
    val isBangla = state.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC
    val isShifted = state.shiftState != ShiftState.OFF
    val showPopup = state.settings.showKeyPopup
    val showHints = isBangla && state.settings.showBanglaHints

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 5.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        // Optional Number Row
        if (state.settings.showNumberRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.5.dp),
            ) {
                KeyboardLayouts.numberRowKeys.forEach { digit ->
                    val hint = if (isBangla) KeyboardLayouts.banglaDigitHints[digit] else null
                    LetterKey(
                        label = if (isBangla) (hint ?: digit) else digit,
                        subHint = if (isBangla) digit else null,
                        palette = palette,
                        showPopup = showPopup,
                        height = 38.dp,
                        modifier = Modifier.weight(1f),
                        onPressDown = onPressHaptic,
                        onClick = { onKey(digit) },
                    )
                }
            }
        }

        // Row 1: Q W E R T Y U I O P
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.5.dp),
        ) {
            KeyboardLayouts.qwertyRow1.forEach { raw ->
                val label = if (isShifted) raw.uppercase() else raw
                val hint = when {
                    showHints -> (if (isShifted) KeyboardLayouts.banglaShiftedKeyHints[raw] else null)
                        ?: KeyboardLayouts.banglaKeyHints[raw]
                    !state.settings.showNumberRow -> KeyboardLayouts.qwertyRow1DigitHints[raw]
                    else -> null
                }
                LetterKey(
                    label = label,
                    subHint = hint,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("key_$raw"),
                    onPressDown = onPressHaptic,
                    onClick = { onKey(raw) },
                )
            }
        }

        // Row 2: A S D F G H J K L (Gboard centered half-key indent)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(5.5.dp),
        ) {
            KeyboardLayouts.qwertyRow2.forEach { raw ->
                val label = if (isShifted) raw.uppercase() else raw
                val hint = if (showHints) {
                    (if (isShifted) KeyboardLayouts.banglaShiftedKeyHints[raw] else null)
                        ?: KeyboardLayouts.banglaKeyHints[raw]
                } else null
                LetterKey(
                    label = label,
                    subHint = hint,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("key_$raw"),
                    onPressDown = onPressHaptic,
                    onClick = { onKey(raw) },
                )
            }
        }

        // Row 3: Shift | Z X C V B N M | Backspace
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.5.dp),
        ) {
            ActionKey(
                icon = if (state.shiftState == ShiftState.CAPS_LOCK) Icons.Filled.KeyboardCapslock else Icons.Filled.North,
                contentDesc = "Shift",
                palette = palette,
                isHighlighted = state.shiftState != ShiftState.OFF,
                cornerRadius = 18.dp,
                modifier = Modifier
                    .weight(1.45f)
                    .testTag("key_shift"),
                onPressDown = onPressHaptic,
                onClick = onShift,
            )

            KeyboardLayouts.qwertyRow3.forEach { raw ->
                val label = if (isShifted) raw.uppercase() else raw
                val hint = if (showHints) {
                    (if (isShifted) KeyboardLayouts.banglaShiftedKeyHints[raw] else null)
                        ?: KeyboardLayouts.banglaKeyHints[raw]
                } else null
                LetterKey(
                    label = label,
                    subHint = hint,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("key_$raw"),
                    onPressDown = onPressHaptic,
                    onClick = { onKey(raw) },
                )
            }

            ActionKey(
                icon = Icons.AutoMirrored.Filled.Backspace,
                contentDesc = "Backspace",
                palette = palette,
                cornerRadius = 18.dp,
                modifier = Modifier
                    .weight(1.45f)
                    .testTag("key_backspace"),
                onPressDown = onPressHaptic,
                onClick = onBackspace,
                onRepeat = onBackspaceRepeat,
            )
        }

        // Bottom Row: ?123 | , | Globe | Space | । / . | Enter
        BottomSpaceRow(
            leftModeLabel = "?123",
            isBangla = isBangla,
            palette = palette,
            onPressHaptic = onPressHaptic,
            onLeftModeClick = onSwitchSymbols,
            onComma = { onKey(",") },
            onGlobe = onSwitchLanguage,
            onSpace = onSpace,
            onSpaceLong = onSpaceLong,
            onPeriod = { onKey(".") },
            onEnter = onEnter,
        )
    }
}

@Composable
private fun SymbolsKeyboardGrid(
    isPage2: Boolean,
    palette: KeyboardPalette,
    isBangla: Boolean,
    showPopup: Boolean,
    onPressHaptic: () -> Unit,
    onKey: (String) -> Unit,
    onTogglePage: () -> Unit,
    onBackToLetters: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceRepeat: () -> Unit,
    onSpace: () -> Unit,
    onEnter: () -> Unit,
) {
    val row1 = if (isPage2) KeyboardLayouts.symbols2Row1 else KeyboardLayouts.symbols1Row1
    val row2 = if (isPage2) KeyboardLayouts.symbols2Row2 else KeyboardLayouts.symbols1Row2
    val row3 = if (isPage2) KeyboardLayouts.symbols2Row3 else KeyboardLayouts.symbols1Row3

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            row1.forEach { sym ->
                LetterKey(
                    label = sym,
                    subHint = null,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier.weight(1f),
                    onPressDown = onPressHaptic,
                    onClick = { onKey(sym) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            row2.forEach { sym ->
                LetterKey(
                    label = sym,
                    subHint = null,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier.weight(1f),
                    onPressDown = onPressHaptic,
                    onClick = { onKey(sym) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ActionTextKey(
                label = if (isPage2) "?123" else "=\\<",
                palette = palette,
                modifier = Modifier.weight(1.45f),
                onPressDown = onPressHaptic,
                onClick = onTogglePage,
            )

            row3.forEach { sym ->
                LetterKey(
                    label = sym,
                    subHint = null,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier.weight(1f),
                    onPressDown = onPressHaptic,
                    onClick = { onKey(sym) },
                )
            }

            ActionKey(
                icon = Icons.AutoMirrored.Filled.Backspace,
                contentDesc = "Backspace",
                palette = palette,
                modifier = Modifier.weight(1.45f),
                onPressDown = onPressHaptic,
                onClick = onBackspace,
                onRepeat = onBackspaceRepeat,
            )
        }

        BottomSpaceRow(
            leftModeLabel = "ABC",
            isBangla = isBangla,
            palette = palette,
            onPressHaptic = onPressHaptic,
            onLeftModeClick = onBackToLetters,
            onComma = { onKey(",") },
            onGlobe = onBackToLetters,
            onSpace = onSpace,
            onSpaceLong = {},
            onPeriod = { onKey(".") },
            onEnter = onEnter,
        )
    }
}

@Composable
private fun BottomSpaceRow(
    leftModeLabel: String,
    isBangla: Boolean,
    palette: KeyboardPalette,
    onPressHaptic: () -> Unit,
    onLeftModeClick: () -> Unit,
    onComma: () -> Unit,
    onGlobe: () -> Unit,
    onSpace: () -> Unit,
    onSpaceLong: () -> Unit,
    onPeriod: () -> Unit,
    onEnter: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionTextKey(
            label = leftModeLabel,
            palette = palette,
            cornerRadius = 23.dp,
            modifier = Modifier
                .weight(1.4f)
                .testTag("key_symbols"),
            onPressDown = onPressHaptic,
            onClick = onLeftModeClick,
        )

        LetterKey(
            label = ",",
            subHint = null,
            palette = palette,
            showPopup = false,
            isActionTone = true,
            cornerRadius = 23.dp,
            height = 46.dp,
            modifier = Modifier.weight(0.85f),
            onPressDown = onPressHaptic,
            onClick = onComma,
        )

        ActionKey(
            icon = Icons.Filled.Language,
            contentDesc = "Switch language",
            palette = palette,
            cornerRadius = 23.dp,
            height = 46.dp,
            modifier = Modifier
                .weight(0.95f)
                .testTag("key_globe"),
            onPressDown = onPressHaptic,
            onClick = onGlobe,
        )

        // Spacebar with instant touch-down haptic + zero-lag release commit
        var isSpacePressed by remember { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .weight(4.25f)
                .height(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSpacePressed) palette.pillActiveBackground else palette.keySurface)
                .fastKeyboardLongPressTap(
                    onPressDown = onPressHaptic,
                    onTap = onSpace,
                    onLongPress = onSpaceLong,
                    onPressedChange = { isSpacePressed = it },
                )
                .semantics {
                    contentDescription = "Space"
                    onClick { onSpace(); true }
                }
                .testTag("key_space"),
            contentAlignment = Alignment.Center,
        ) {
            val spaceLabel = remember(isBangla) {
                if (isBangla) {
                    buildAnnotatedString {
                        append("Bangla ")
                        withStyle(SpanStyle(fontSize = 10.sp)) {
                            append("(Phonetic)")
                        }
                    }
                } else {
                    AnnotatedString("English")
                }
            }
            Text(
                text = spaceLabel,
                fontFamily = HindSiliguriFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = palette.hintText,
                maxLines = 1,
            )
        }

        LetterKey(
            label = if (isBangla) "।" else ".",
            subHint = if (isBangla) "." else null,
            palette = palette,
            showPopup = false,
            isActionTone = true,
            cornerRadius = 23.dp,
            height = 46.dp,
            modifier = Modifier
                .weight(0.85f)
                .testTag("key_period"),
            onPressDown = onPressHaptic,
            onClick = onPeriod,
        )

        // Gboard Primary Blue Enter / Search / Send Key
        var isEnterPressed by remember { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .weight(1.55f)
                .height(46.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(
                    if (isEnterPressed) palette.accentKeySurface.copy(alpha = 0.82f)
                    else palette.accentKeySurface
                )
                .fastKeyboardTap(
                    onPressDown = onPressHaptic,
                    onReleaseTap = onEnter,
                    onPressedChange = { isEnterPressed = it },
                )
                .semantics {
                    contentDescription = "Enter"
                    onClick { onEnter(); true }
                }
                .testTag("key_enter"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                contentDescription = "Enter",
                tint = palette.onAccentKey,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun EmojiAndReactionsPanel(
    palette: KeyboardPalette,
    onPressHaptic: () -> Unit,
    onEmojiClick: (String) -> Unit,
    onReactionClick: (String) -> Unit,
    onBackToLetters: () -> Unit,
    onBackspace: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Quick Bangla Reactions",
            fontFamily = PlusJakartaSansFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.hintText,
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(KeyboardLayouts.banglaQuickReactions) { reaction ->
                Surface(
                    color = palette.keySurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onReactionClick(reaction) },
                ) {
                    Text(
                        text = reaction,
                        fontFamily = HindSiliguriFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.keyText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        // Emoji 8-column grid
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            KeyboardLayouts.quickEmojis.chunked(8).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    row.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onEmojiClick(emoji) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ActionTextKey(
                label = "ABC",
                palette = palette,
                modifier = Modifier.width(72.dp),
                onPressDown = onPressHaptic,
                onClick = onBackToLetters,
            )
            ActionKey(
                icon = Icons.AutoMirrored.Filled.Backspace,
                contentDesc = "Backspace",
                palette = palette,
                modifier = Modifier.width(64.dp),
                onPressDown = onPressHaptic,
                onClick = onBackspace,
                onRepeat = onBackspace,
            )
        }
    }
}

@Composable
private fun QuickPhrasesPanel(
    phrases: List<CustomPhraseEntity>,
    palette: KeyboardPalette,
    onPhraseClick: (CustomPhraseEntity) -> Unit,
    onBackToLetters: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
            .padding(horizontal = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Custom Dictionary Quick Phrases",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.hintText,
            )
            Text(
                text = "ABC",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = palette.pillActiveText,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.pillActiveBackground)
                    .clickable(onClick = onBackToLetters)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (phrases.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Add quick phrases in Dictionary tab",
                    fontSize = 13.sp,
                    color = palette.hintText,
                    modifier = Modifier.clickable(onClick = onOpenSettings),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(phrases, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.keySurface)
                            .clickable { onPhraseClick(item) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.expansion,
                                fontFamily = HindSiliguriFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = palette.keyText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Shortcut: ${item.shortcut}",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 11.sp,
                                color = palette.hintText,
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = palette.pillActiveText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipboardPanel(
    entries: List<ClipboardEntry>,
    clipboardEnabled: Boolean,
    palette: KeyboardPalette,
    onToggleEnabled: (Boolean) -> Unit,
    onPasteEntry: (ClipboardEntry) -> Unit,
    onTogglePin: (Long) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onBatchPin: (Set<Long>) -> Unit,
    onBatchDelete: (Set<Long>) -> Unit,
    onClearUnpinned: () -> Unit,
    onBackToLetters: () -> Unit,
) {
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }

    val pinnedEntries = remember(entries) { entries.filter { it.isPinned } }
    val recentEntries = remember(entries) { entries.filterNot { it.isPinned } }

    fun toggleSelected(id: Long) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
            .padding(horizontal = 8.dp),
    ) {
        // Gboard-style Clipboard Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable {
                                selectionMode = false
                                selectedIds = emptySet()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Cancel selection",
                            tint = palette.keyText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = "${selectedIds.size} selected",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.keyText,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (selectedIds.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(palette.pillBackground)
                                .clickable {
                                    onBatchPin(selectedIds)
                                    selectionMode = false
                                    selectedIds = emptySet()
                                }
                                .testTag("clipboard_batch_pin_btn"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PushPin,
                                contentDescription = "Pin selected clips",
                                tint = palette.pillActiveText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(palette.pillBackground)
                                .clickable {
                                    onBatchDelete(selectedIds)
                                    selectionMode = false
                                    selectedIds = emptySet()
                                }
                                .testTag("clipboard_batch_delete_btn"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Delete selected clips",
                                tint = palette.keyText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = "Done",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.pillActiveText,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.pillActiveBackground)
                            .clickable {
                                selectionMode = false
                                selectedIds = emptySet()
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onBackToLetters)
                            .testTag("clipboard_back_btn"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to keyboard",
                            tint = palette.keyText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = "Clipboard",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.keyText,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (clipboardEnabled && entries.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable {
                                    selectionMode = true
                                    selectedIds = emptySet()
                                }
                                .testTag("clipboard_edit_btn"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Manage clipboard items",
                                tint = palette.hintText,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }

                    // Compact Gboard-style ON / OFF Toggle Pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (clipboardEnabled) palette.pillActiveBackground else palette.pillBackground)
                            .clickable { onToggleEnabled(!clipboardEnabled) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("clipboard_toggle_switch"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (clipboardEnabled) palette.pillActiveText else palette.hintText),
                        )
                        Text(
                            text = if (clipboardEnabled) "ON" else "OFF",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (clipboardEnabled) palette.pillActiveText else palette.hintText,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        when {
            !clipboardEnabled -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(palette.pillBackground),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = null,
                                tint = palette.pillActiveText,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = "Clipboard is turned off",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.keyText,
                        )
                        Text(
                            text = "Turn on to save copied text & pin items for instant paste",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 11.sp,
                            color = palette.hintText,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(palette.accentKeySurface)
                                .clickable { onToggleEnabled(true) }
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                                .testTag("clipboard_turn_on_btn"),
                        ) {
                            Text(
                                text = "Turn on Clipboard",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.onAccentKey,
                            )
                        }
                    }
                }
            }

            entries.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentPaste,
                            contentDescription = null,
                            tint = palette.hintText.copy(alpha = 0.7f),
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = "Text you copy will appear here",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.keyText,
                        )
                        Text(
                            text = "Pin important clips so they stay saved",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 11.sp,
                            color = palette.hintText,
                        )
                    }
                }
            }

            else -> {
                val pinnedRows = remember(pinnedEntries) { pinnedEntries.chunked(2) }
                val recentRows = remember(recentEntries) { recentEntries.chunked(2) }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (pinnedEntries.isNotEmpty()) {
                        item(key = "header_pinned") {
                            Text(
                                text = "PINNED",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = palette.pillActiveText,
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                            )
                        }
                        items(pinnedRows, key = { row -> "p_${row.joinToString("_") { it.id.toString() }}" }) { pair ->
                            ClipboardCardRow(
                                pair = pair,
                                palette = palette,
                                selectionMode = selectionMode,
                                selectedIds = selectedIds,
                                onCardClick = { entry ->
                                    if (selectionMode) toggleSelected(entry.id) else onPasteEntry(entry)
                                },
                                onTogglePin = onTogglePin,
                                onDelete = onDeleteEntry,
                            )
                        }
                    }

                    if (recentEntries.isNotEmpty()) {
                        item(key = "header_recent") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "RECENT",
                                    fontFamily = PlusJakartaSansFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                    color = palette.hintText,
                                )
                                if (!selectionMode) {
                                    Text(
                                        text = "Clear all",
                                        fontFamily = PlusJakartaSansFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.pillActiveText,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(onClick = onClearUnpinned)
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                            .testTag("clipboard_clear_btn"),
                                    )
                                }
                            }
                        }
                        items(recentRows, key = { row -> "r_${row.joinToString("_") { it.id.toString() }}" }) { pair ->
                            ClipboardCardRow(
                                pair = pair,
                                palette = palette,
                                selectionMode = selectionMode,
                                selectedIds = selectedIds,
                                onCardClick = { entry ->
                                    if (selectionMode) toggleSelected(entry.id) else onPasteEntry(entry)
                                },
                                onTogglePin = onTogglePin,
                                onDelete = onDeleteEntry,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipboardCardRow(
    pair: List<ClipboardEntry>,
    palette: KeyboardPalette,
    selectionMode: Boolean,
    selectedIds: Set<Long>,
    onCardClick: (ClipboardEntry) -> Unit,
    onTogglePin: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        pair.forEach { entry ->
            ClipboardClipCard(
                entry = entry,
                palette = palette,
                selectionMode = selectionMode,
                isSelected = entry.id in selectedIds,
                modifier = Modifier.weight(1f),
                onCardClick = { onCardClick(entry) },
                onTogglePin = { onTogglePin(entry.id) },
                onDelete = { onDelete(entry.id) },
            )
        }
        if (pair.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ClipboardClipCard(
    entry: ClipboardEntry,
    palette: KeyboardPalette,
    selectionMode: Boolean,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onCardClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
    val borderColor = when {
        selectionMode && isSelected -> palette.accentKeySurface
        entry.isPinned -> palette.pillActiveText.copy(alpha = 0.5f)
        else -> Color.Transparent
    }
    val cardBg = if (selectionMode && isSelected) palette.pillActiveBackground else palette.keySurface

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(
                width = if (borderColor != Color.Transparent) 1.2.dp else 0.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onCardClick)
            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 10.dp)
            .testTag("clipboard_item_${entry.id}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                    contentDescription = if (isSelected) "Selected" else "Not selected",
                    tint = if (isSelected) palette.pillActiveText else palette.hintText,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePin),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (entry.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (entry.isPinned) "Unpin clip" else "Pin clip",
                        tint = if (entry.isPinned) palette.pillActiveText else palette.hintText,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Delete clip",
                        tint = palette.hintText,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(3.dp))

        Text(
            text = if (entry.isSensitive) "•••• (Sensitive clip)" else entry.text,
            fontFamily = HindSiliguriFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            color = palette.keyText,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LetterKey(
    label: String,
    subHint: String?,
    palette: KeyboardPalette,
    showPopup: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 47.dp,
    cornerRadius: Dp = 7.dp,
    isActionTone: Boolean = false,
    onPressDown: () -> Unit,
    onClick: () -> Unit,
) {
    var isPressed by remember { mutableStateOf(false) }
    val surfaceColor = if (isActionTone) palette.actionKeySurface else palette.keySurface

    Box(
        modifier = modifier
            .height(height)
            .graphicsLayer {
                if (isPressed && showPopup) {
                    scaleX = 1.07f
                    scaleY = 1.07f
                    translationY = -4f
                }
            }
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (isPressed) palette.pillActiveBackground else surfaceColor)
            .fastKeyboardTap(
                onPressDown = onPressDown,
                onReleaseTap = onClick,
                onPressedChange = { isPressed = it },
            )
            .semantics {
                contentDescription = label
                onClick { onClick(); true }
            },
    ) {
        Text(
            text = label,
            fontFamily = HindSiliguriFamily,
            fontSize = 22.sp,
            fontWeight = FontWeight.Normal,
            color = if (isPressed && showPopup) palette.pillActiveText else palette.keyText,
            modifier = Modifier.align(Alignment.Center),
        )
        if (subHint != null) {
            Text(
                text = subHint,
                fontFamily = HindSiliguriFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                color = palette.hintText,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.5.dp, end = 4.dp),
            )
        }
    }
}

@Composable
private fun ActionKey(
    icon: ImageVector,
    contentDesc: String,
    palette: KeyboardPalette,
    modifier: Modifier = Modifier,
    height: Dp = 47.dp,
    cornerRadius: Dp = 7.dp,
    isHighlighted: Boolean = false,
    onPressDown: () -> Unit,
    onClick: () -> Unit,
    onRepeat: (() -> Unit)? = null,
) {
    var isPressed by remember { mutableStateOf(false) }
    val bg = when {
        isPressed || isHighlighted -> palette.pillActiveBackground
        else -> palette.actionKeySurface
    }
    val tint = if (isPressed || isHighlighted) palette.pillActiveText else palette.keyText

    val touchModifier = if (onRepeat != null) {
        Modifier.fastKeyboardRepeat(
            onPressDown = onPressDown,
            onTap = onClick,
            onRepeat = onRepeat,
            onPressedChange = { isPressed = it },
        )
    } else {
        Modifier.fastKeyboardTap(
            onPressDown = onPressDown,
            onReleaseTap = onClick,
            onPressedChange = { isPressed = it },
        )
    }

    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg)
            .then(touchModifier)
            .semantics {
                contentDescription = contentDesc
                onClick { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = tint,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun ActionTextKey(
    label: String,
    palette: KeyboardPalette,
    modifier: Modifier = Modifier,
    height: Dp = 46.dp,
    cornerRadius: Dp = 7.dp,
    onPressDown: () -> Unit,
    onClick: () -> Unit,
) {
    var isPressed by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (isPressed) palette.pillActiveBackground else palette.actionKeySurface)
            .fastKeyboardTap(
                onPressDown = onPressDown,
                onReleaseTap = onClick,
                onPressedChange = { isPressed = it },
            )
            .semantics {
                contentDescription = label
                onClick { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isPressed) palette.pillActiveText else palette.keyText,
        )
    }
}

private fun Modifier.fastKeyboardTap(
    onPressDown: () -> Unit,
    onReleaseTap: () -> Unit,
    onPressedChange: (Boolean) -> Unit,
): Modifier = composed {
    val currentPressDown by rememberUpdatedState(onPressDown)
    val currentReleaseTap by rememberUpdatedState(onReleaseTap)
    val currentPressedChange by rememberUpdatedState(onPressedChange)
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            currentPressedChange(true)
            currentPressDown()
            val up = waitForUpOrCancellation()
            currentPressedChange(false)
            if (up != null) {
                up.consume()
                currentReleaseTap()
            }
        }
    }
}

private fun Modifier.fastKeyboardRepeat(
    onPressDown: () -> Unit,
    onTap: () -> Unit,
    onRepeat: () -> Unit,
    onPressedChange: (Boolean) -> Unit,
): Modifier = composed {
    val currentPressDown by rememberUpdatedState(onPressDown)
    val currentTap by rememberUpdatedState(onTap)
    val currentRepeat by rememberUpdatedState(onRepeat)
    val currentPressedChange by rememberUpdatedState(onPressedChange)
    pointerInput(Unit) {
        coroutineScope {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                currentPressedChange(true)
                currentPressDown()
                var repeated = false
                val repeatJob = launch {
                    delay(330L)
                    repeated = true
                    while (isActive) {
                        currentPressDown()
                        currentRepeat()
                        delay(55L)
                    }
                }
                val up = waitForUpOrCancellation()
                repeatJob.cancel()
                currentPressedChange(false)
                if (up != null && !repeated) {
                    up.consume()
                    currentTap()
                }
            }
        }
    }
}

private fun Modifier.fastKeyboardLongPressTap(
    onPressDown: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onPressedChange: (Boolean) -> Unit,
): Modifier = composed {
    val currentPressDown by rememberUpdatedState(onPressDown)
    val currentTap by rememberUpdatedState(onTap)
    val currentLongPress by rememberUpdatedState(onLongPress)
    val currentPressedChange by rememberUpdatedState(onPressedChange)
    pointerInput(Unit) {
        coroutineScope {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                currentPressedChange(true)
                currentPressDown()
                var longPressed = false
                val longJob = launch {
                    delay(500L)
                    longPressed = true
                    currentPressDown()
                    currentLongPress()
                }
                val up = waitForUpOrCancellation()
                longJob.cancel()
                currentPressedChange(false)
                if (up != null && !longPressed) {
                    up.consume()
                    currentTap()
                }
            }
        }
    }
}
