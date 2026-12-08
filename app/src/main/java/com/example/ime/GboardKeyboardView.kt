package com.example.ime

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.North
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.data.db.CustomPhraseEntity
import com.example.data.prefs.KeyboardLanguage
import com.example.data.prefs.ThemeMode
import com.example.engine.SuggestionCandidate
import com.example.ui.theme.HindSiliguriFamily
import com.example.ui.theme.PlusJakartaSansFamily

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

    fun performHaptic() {
        if (state.settings.hapticFeedback) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.boardBackground)
            .padding(bottom = 6.dp)
            .testTag("gboard_keyboard_root"),
    ) {
        // Top Gboard-style Suggestion + Quick Toolbar Strip
        KeyboardTopStrip(
            state = state,
            palette = palette,
            isDarkResolved = isDarkResolved,
            showSettingsButton = showSettingsButton,
            onSuggestionClick = { candidate ->
                performHaptic()
                controller.onSuggestionSelected(candidate, target)
            },
            onToggleLanguage = {
                performHaptic()
                controller.onLanguageToggle(target)
            },
            onOpenPhrases = {
                performHaptic()
                val next = if (state.activeLayer == KeyboardLayer.PHRASES) KeyboardLayer.LETTERS else KeyboardLayer.PHRASES
                controller.setLayer(next)
            },
            onOpenEmoji = {
                performHaptic()
                val next = if (state.activeLayer == KeyboardLayer.EMOJI) KeyboardLayer.LETTERS else KeyboardLayer.EMOJI
                controller.setLayer(next)
            },
            onToggleTheme = {
                performHaptic()
                onToggleThemeQuick()
            },
            onOpenSettings = {
                performHaptic()
                onOpenSettings()
            },
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.divider),
        )

        Spacer(modifier = Modifier.height(6.dp))

        when (state.activeLayer) {
            KeyboardLayer.EMOJI -> {
                EmojiAndReactionsPanel(
                    palette = palette,
                    onEmojiClick = { emoji ->
                        performHaptic()
                        controller.onQuickInsertText(emoji, target)
                    },
                    onReactionClick = { reaction ->
                        performHaptic()
                        controller.onQuickInsertText(reaction, target)
                    },
                    onBackToLetters = { controller.setLayer(KeyboardLayer.LETTERS) },
                    onBackspace = {
                        performHaptic()
                        controller.onBackspace(target)
                    },
                )
            }

            KeyboardLayer.PHRASES -> {
                QuickPhrasesPanel(
                    phrases = state.customPhrases,
                    palette = palette,
                    onPhraseClick = { phrase ->
                        performHaptic()
                        controller.onQuickInsertText(phrase.expansion, target, phrase.id)
                    },
                    onBackToLetters = { controller.setLayer(KeyboardLayer.LETTERS) },
                    onOpenSettings = onOpenSettings,
                )
            }

            KeyboardLayer.SYMBOLS_1, KeyboardLayer.SYMBOLS_2 -> {
                SymbolsKeyboardGrid(
                    isPage2 = state.activeLayer == KeyboardLayer.SYMBOLS_2,
                    palette = palette,
                    isBangla = state.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC,
                    showPopup = state.settings.showKeyPopup,
                    onKey = { key ->
                        performHaptic()
                        controller.onKeyPress(key, target)
                    },
                    onTogglePage = {
                        performHaptic()
                        controller.setLayer(
                            if (state.activeLayer == KeyboardLayer.SYMBOLS_1) KeyboardLayer.SYMBOLS_2 else KeyboardLayer.SYMBOLS_1
                        )
                    },
                    onBackToLetters = {
                        performHaptic()
                        controller.setLayer(KeyboardLayer.LETTERS)
                    },
                    onBackspace = {
                        performHaptic()
                        controller.onBackspace(target)
                    },
                    onBackspaceLong = {
                        performHaptic()
                        controller.onBackspaceWord(target)
                    },
                    onSpace = {
                        performHaptic()
                        controller.onSpace(target)
                    },
                    onEnter = {
                        performHaptic()
                        controller.onEnter(target)
                    },
                )
            }

            KeyboardLayer.LETTERS -> {
                LettersKeyboardGrid(
                    state = state,
                    palette = palette,
                    onKey = { key ->
                        performHaptic()
                        controller.onKeyPress(key, target)
                    },
                    onShift = {
                        performHaptic()
                        controller.onShiftToggle()
                    },
                    onBackspace = {
                        performHaptic()
                        controller.onBackspace(target)
                    },
                    onBackspaceLong = {
                        performHaptic()
                        controller.onBackspaceWord(target)
                    },
                    onSwitchSymbols = {
                        performHaptic()
                        controller.setLayer(KeyboardLayer.SYMBOLS_1)
                    },
                    onSwitchLanguage = {
                        performHaptic()
                        controller.onLanguageToggle(target)
                    },
                    onSpace = {
                        performHaptic()
                        controller.onSpace(target)
                    },
                    onSpaceLong = {
                        target.switchSystemKeyboard()
                    },
                    onEnter = {
                        performHaptic()
                        controller.onEnter(target)
                    },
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
    onToggleLanguage: () -> Unit,
    onOpenPhrases: () -> Unit,
    onOpenEmoji: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val isBangla = state.settings.activeLanguage == KeyboardLanguage.BANGLA_PHONETIC

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .background(palette.stripBackground)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Language Pill (BN / EN) - always 1 tap away like Gboard
        Surface(
            color = palette.pillActiveBackground,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onToggleLanguage)
                .testTag("keyboard_lang_toggle"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = if (isBangla) "অ" else "A",
                    fontFamily = HindSiliguriFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = palette.pillActiveText,
                )
                Text(
                    text = if (isBangla) "BN" else "EN",
                    fontFamily = PlusJakartaSansFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = palette.pillActiveText,
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        if (state.composingToken.isNotEmpty() || state.suggestions.isNotEmpty() && state.recentCommittedWords.isNotEmpty() && state.activeLayer == KeyboardLayer.LETTERS) {
            // Suggestions Row (up to 3 candidates)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val showQuickIconsOnRight = state.composingToken.isEmpty()
                val visibleCandidates = if (showQuickIconsOnRight) {
                    state.suggestions.take(2)
                } else {
                    state.suggestions.take(3)
                }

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
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        // Quick Action Tools when not actively composing a word
        AnimatedVisibility(
            visible = state.composingToken.isEmpty(),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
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
            }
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
    val bg = when {
        candidate.isCustomPhrase -> palette.pillActiveBackground
        candidate.isPrimaryAutoCorrect -> palette.pillBackground
        else -> Color.Transparent
    }
    val textColor = when {
        candidate.isCustomPhrase || candidate.isPrimaryAutoCorrect -> palette.pillActiveText
        else -> palette.keyText
    }

    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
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
                text = candidate.text,
                fontFamily = HindSiliguriFamily,
                fontWeight = if (candidate.isPrimaryAutoCorrect || candidate.isCustomPhrase) FontWeight.Bold else FontWeight.Medium,
                fontSize = 15.sp,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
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
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun LettersKeyboardGrid(
    state: KeyboardUiState,
    palette: KeyboardPalette,
    onKey: (String) -> Unit,
    onShift: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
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
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Optional Number Row
        if (state.settings.showNumberRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                KeyboardLayouts.numberRowKeys.forEach { digit ->
                    val hint = if (isBangla) KeyboardLayouts.banglaDigitHints[digit] else null
                    LetterKey(
                        label = if (isBangla) (hint ?: digit) else digit,
                        subHint = if (isBangla) digit else null,
                        popupText = if (isBangla) (hint ?: digit) else digit,
                        palette = palette,
                        showPopup = showPopup,
                        height = 38.dp,
                        modifier = Modifier.weight(1f),
                        onClick = { onKey(digit) },
                    )
                }
            }
        }

        // Row 1: Q W E R T Y U I O P
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            KeyboardLayouts.qwertyRow1.forEach { raw ->
                val label = if (isShifted) raw.uppercase() else raw
                val hint = if (showHints) {
                    (if (isShifted) KeyboardLayouts.banglaShiftedKeyHints[raw] else null)
                        ?: KeyboardLayouts.banglaKeyHints[raw]
                } else null
                LetterKey(
                    label = label,
                    subHint = hint,
                    popupText = if (hint != null) "$label · $hint" else label,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("key_$raw"),
                    onClick = { onKey(raw) },
                )
            }
        }

        // Row 2: A S D F G H J K L (Gboard centered half-key indent)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                    popupText = if (hint != null) "$label · $hint" else label,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("key_$raw"),
                    onClick = { onKey(raw) },
                )
            }
        }

        // Row 3: Shift | Z X C V B N M | Backspace
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ActionKey(
                icon = if (state.shiftState == ShiftState.CAPS_LOCK) Icons.Filled.KeyboardCapslock else Icons.Filled.North,
                contentDesc = "Shift",
                palette = palette,
                isHighlighted = state.shiftState != ShiftState.OFF,
                modifier = Modifier
                    .weight(1.45f)
                    .testTag("key_shift"),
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
                    popupText = if (hint != null) "$label · $hint" else label,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("key_$raw"),
                    onClick = { onKey(raw) },
                )
            }

            ActionKey(
                icon = Icons.AutoMirrored.Filled.Backspace,
                contentDesc = "Backspace",
                palette = palette,
                modifier = Modifier
                    .weight(1.45f)
                    .testTag("key_backspace"),
                onClick = onBackspace,
                onLongClick = onBackspaceLong,
            )
        }

        // Bottom Row: ?123 | , | Globe | Space | । / . | Enter
        BottomSpaceRow(
            leftModeLabel = "?123",
            isBangla = isBangla,
            palette = palette,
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
    onKey: (String) -> Unit,
    onTogglePage: () -> Unit,
    onBackToLetters: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceLong: () -> Unit,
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
                    popupText = sym,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier.weight(1f),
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
                    popupText = sym,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier.weight(1f),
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
                onClick = onTogglePage,
            )

            row3.forEach { sym ->
                LetterKey(
                    label = sym,
                    subHint = null,
                    popupText = sym,
                    palette = palette,
                    showPopup = showPopup,
                    modifier = Modifier.weight(1f),
                    onClick = { onKey(sym) },
                )
            }

            ActionKey(
                icon = Icons.AutoMirrored.Filled.Backspace,
                contentDesc = "Backspace",
                palette = palette,
                modifier = Modifier.weight(1.45f),
                onClick = onBackspace,
                onLongClick = onBackspaceLong,
            )
        }

        BottomSpaceRow(
            leftModeLabel = "ABC",
            isBangla = isBangla,
            palette = palette,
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BottomSpaceRow(
    leftModeLabel: String,
    isBangla: Boolean,
    palette: KeyboardPalette,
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
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionTextKey(
            label = leftModeLabel,
            palette = palette,
            modifier = Modifier
                .weight(1.35f)
                .testTag("key_symbols"),
            onClick = onLeftModeClick,
        )

        LetterKey(
            label = ",",
            subHint = null,
            popupText = ",",
            palette = palette,
            showPopup = false,
            isActionTone = true,
            modifier = Modifier.weight(0.85f),
            onClick = onComma,
        )

        ActionKey(
            icon = Icons.Filled.Language,
            contentDesc = "Switch language",
            palette = palette,
            modifier = Modifier
                .weight(0.95f)
                .testTag("key_globe"),
            onClick = onGlobe,
        )

        // Spacebar
        Box(
            modifier = Modifier
                .weight(4.3f)
                .height(46.dp)
                .shadow(0.5.dp, RoundedCornerShape(7.dp))
                .clip(RoundedCornerShape(7.dp))
                .background(palette.keyShadowLip)
                .padding(bottom = 1.5.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(palette.keySurface)
                .combinedClickable(
                    onClick = onSpace,
                    onLongClick = onSpaceLong,
                )
                .testTag("key_space"),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SpaceBar,
                    contentDescription = null,
                    tint = palette.hintText.copy(alpha = 0.6f),
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (isBangla) "বাংলা · Phonetic" else "English",
                    fontFamily = HindSiliguriFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.hintText,
                    maxLines = 1,
                )
            }
        }

        LetterKey(
            label = if (isBangla) "।" else ".",
            subHint = if (isBangla) "." else null,
            popupText = if (isBangla) "।" else ".",
            palette = palette,
            showPopup = false,
            isActionTone = true,
            modifier = Modifier
                .weight(0.85f)
                .testTag("key_period"),
            onClick = onPeriod,
        )

        // Gboard Primary Blue Enter / Search / Send Key
        Box(
            modifier = Modifier
                .weight(1.55f)
                .height(46.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(palette.accentKeySurface)
                .clickable(onClick = onEnter)
                .semantics { contentDescription = "Enter" }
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
                onClick = onBackToLetters,
            )
            ActionKey(
                icon = Icons.AutoMirrored.Filled.Backspace,
                contentDesc = "Backspace",
                palette = palette,
                modifier = Modifier.width(64.dp),
                onClick = onBackspace,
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
private fun LetterKey(
    label: String,
    subHint: String?,
    popupText: String,
    palette: KeyboardPalette,
    showPopup: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 46.dp,
    isActionTone: Boolean = false,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val surfaceColor = if (isActionTone) palette.actionKeySurface else palette.keySurface

    Box(
        modifier = modifier.height(height),
        contentAlignment = Alignment.Center,
    ) {
        if (isPressed && showPopup) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, -135),
                properties = PopupProperties(focusable = false),
            ) {
                Box(
                    modifier = Modifier
                        .shadow(6.dp, RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.popupBackground)
                        .border(0.5.dp, palette.divider, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = popupText,
                        fontFamily = HindSiliguriFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = palette.popupText,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(6.dp))
                .background(palette.keyShadowLip)
                .padding(bottom = if (isPressed) 0.dp else 1.5.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (isPressed) palette.pillActiveBackground else surfaceColor)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true),
                    onClick = onClick,
                ),
        ) {
            Text(
                text = label,
                fontFamily = HindSiliguriFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.Normal,
                color = palette.keyText,
                modifier = Modifier.align(Alignment.Center),
            )
            if (subHint != null) {
                Text(
                    text = subHint,
                    fontFamily = HindSiliguriFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.hintText,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 3.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionKey(
    icon: ImageVector,
    contentDesc: String,
    palette: KeyboardPalette,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val bg = if (isHighlighted) palette.pillActiveBackground else palette.actionKeySurface
    val tint = if (isHighlighted) palette.pillActiveText else palette.keyText

    Box(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.keyShadowLip)
            .padding(bottom = 1.5.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ActionTextKey(
    label: String,
    palette: KeyboardPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.keyShadowLip)
            .padding(bottom = 1.5.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.actionKeySurface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.keyText,
        )
    }
}
