package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.prefs.KeyboardLanguage
import com.example.data.prefs.KeyboardSettings
import com.example.data.prefs.ThemeMode

@Composable
fun SettingsScreen(
    settings: KeyboardSettings,
    learnedItemCount: Int = 0,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetLanguage: (KeyboardLanguage) -> Unit,
    onSetBanglaAutoCorrect: (Boolean) -> Unit,
    onSetEnglishAutoCorrect: (Boolean) -> Unit,
    onSetBanglaSpellingGrammarCheck: (Boolean) -> Unit = {},
    onSetDoubleSpaceDari: (Boolean) -> Unit,
    onSetShowNumberRow: (Boolean) -> Unit,
    onSetShowBanglaHints: (Boolean) -> Unit,
    onSetShowKeyPopup: (Boolean) -> Unit,
    onSetHapticFeedback: (Boolean) -> Unit,
    onSetClipboardEnabled: (Boolean) -> Unit,
    onSetVoiceSoftBoost: (Boolean) -> Unit = {},
    onClearLearnedDictionary: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showClearConfirm by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // Theme Section
            item {
                SectionCard(title = stringResource(R.string.settings_theme_section)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemeSwatchOption(
                            label = "System",
                            bgPreview = Color(0xFF8AB4F8),
                            selected = settings.themeMode == ThemeMode.SYSTEM,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_system"),
                            onClick = { onSetThemeMode(ThemeMode.SYSTEM) },
                        )
                        ThemeSwatchOption(
                            label = "Light",
                            bgPreview = Color(0xFFECEFF4),
                            selected = settings.themeMode == ThemeMode.LIGHT,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_light"),
                            onClick = { onSetThemeMode(ThemeMode.LIGHT) },
                        )
                        ThemeSwatchOption(
                            label = "Dark",
                            bgPreview = Color(0xFF1B1C1F),
                            selected = settings.themeMode == ThemeMode.DARK,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_dark"),
                            onClick = { onSetThemeMode(ThemeMode.DARK) },
                        )
                        ThemeSwatchOption(
                            label = "AMOLED",
                            bgPreview = Color(0xFF000000),
                            selected = settings.themeMode == ThemeMode.AMOLED,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_amoled"),
                            onClick = { onSetThemeMode(ThemeMode.AMOLED) },
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Active Keyboard Language",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        KeyboardLanguage.entries.forEachIndexed { idx, lang ->
                            SegmentedButton(
                                selected = settings.activeLanguage == lang,
                                onClick = { onSetLanguage(lang) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = KeyboardLanguage.entries.size,
                                ),
                            ) {
                                val label = lang.fullLabel
                                val parenIdx = label.indexOf(" (")
                                if (parenIdx > 0) {
                                    Text(
                                        text = buildAnnotatedString {
                                            append(label.substring(0, parenIdx))
                                            withStyle(SpanStyle(fontSize = 11.sp)) {
                                                append(label.substring(parenIdx))
                                            }
                                        },
                                        maxLines = 1,
                                    )
                                } else {
                                    Text(label)
                                }
                            }
                        }
                    }
                }
            }

            // Typing & Auto-Correct Section
            item {
                SectionCard(title = stringResource(R.string.settings_typing_section)) {
                    SettingsToggleRow(
                        title = "Bangla Phonetic Auto-Correct",
                        subtitle = "Convert shorthand like obsta → অবস্থা and khbr → খবর on Space",
                        checked = settings.banglaAutoCorrect,
                        testTag = "toggle_bangla_autocorrect",
                        onCheckedChange = onSetBanglaAutoCorrect,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsToggleRow(
                        title = "English Auto-Correct",
                        subtitle = "Fix common English typos and contractions automatically",
                        checked = settings.englishAutoCorrect,
                        testTag = "toggle_english_autocorrect",
                        onCheckedChange = onSetEnglishAutoCorrect,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsToggleRow(
                        title = "Bangla Spelling & Grammar Check",
                        subtitle = "Detect Bangla spelling, verb agreement, case, and question punctuation fixes",
                        checked = settings.banglaSpellingGrammarCheck,
                        testTag = "toggle_bangla_spelling_grammar",
                        onCheckedChange = onSetBanglaSpellingGrammarCheck,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsToggleRow(
                        title = "Double-Space for Dari (।) / Period",
                        subtitle = "Tap Space twice quickly to end a Bangla sentence with ।",
                        checked = settings.doubleSpaceDari,
                        testTag = "toggle_double_space_dari",
                        onCheckedChange = onSetDoubleSpaceDari,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Personal Typing Dictionary",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (learnedItemCount > 0) {
                                    "$learnedItemCount learned words & habit patterns stored locally"
                                } else {
                                    "Learns frequent words, names, and phrasing automatically"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = { showClearConfirm = true },
                            enabled = learnedItemCount > 0,
                            modifier = Modifier.testTag("clear_learned_dictionary_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Clear learned data",
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Clear")
                        }
                    }
                }
            }

            // Layout & Feedback Section
            item {
                SectionCard(title = stringResource(R.string.settings_layout_section)) {
                    SettingsToggleRow(
                        title = "Show Number Row",
                        subtitle = "Keep digits (১-০ / 1-0) pinned above the QWERTY keys",
                        checked = settings.showNumberRow,
                        testTag = "toggle_number_row",
                        onCheckedChange = onSetShowNumberRow,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsToggleRow(
                        title = "Show Bangla Key Hints",
                        subtitle = "Display subtle Bangla letters in the corner of English keys",
                        checked = settings.showBanglaHints,
                        testTag = "toggle_bangla_hints",
                        onCheckedChange = onSetShowBanglaHints,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsToggleRow(
                        title = "Key Pop-up Preview",
                        subtitle = "Show magnified character bubble when pressing a key",
                        checked = settings.showKeyPopup,
                        testTag = "toggle_key_popup",
                        onCheckedChange = onSetShowKeyPopup,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsToggleRow(
                        title = "Haptic Key Vibration",
                        subtitle = "Instant tactile vibration on keypress",
                        checked = settings.hapticFeedback,
                        testTag = "toggle_haptic",
                        onCheckedChange = onSetHapticFeedback,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsToggleRow(
                        title = "Clipboard History & Pins",
                        subtitle = "Save copied text and pin favorite clips in the keyboard toolbar",
                        checked = settings.clipboardEnabled,
                        testTag = "toggle_clipboard_enabled",
                        onCheckedChange = onSetClipboardEnabled,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SettingsToggleRow(
                        title = "Low / Soft Voice Mic Boost",
                        subtitle = "Amplify quiet or whispered speech and extend pause timeout in voice typing",
                        checked = settings.voiceSoftBoost,
                        testTag = "toggle_voice_soft_boost",
                        onCheckedChange = onSetVoiceSoftBoost,
                    )
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Learned Data?") },
            text = {
                Text(
                    "This removes all auto-learned words, names, and next-word typing habits while keeping your manually saved shortcuts."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearLearnedDictionary()
                        showClearConfirm = false
                    },
                    modifier = Modifier.testTag("confirm_clear_learned_btn"),
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ThemeSwatchOption(
    label: String,
    bgPreview: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(bgPreview)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = if (bgPreview == Color(0xFFECEFF4)) Color(0xFF1A56DB) else Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
