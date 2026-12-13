package com.example.ime

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.HindSiliguriFamily
import com.example.ui.theme.PlusJakartaSansFamily

@Composable
fun VoiceTypingPanel(
    voiceState: VoiceTypingState,
    palette: KeyboardPalette,
    onPressHaptic: () -> Unit,
    onStartOrRetry: () -> Unit,
    onStopListening: () -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleSoftVoiceBoost: () -> Unit = {},
    onGrantPermission: () -> Unit,
    onSwitchSystemKeyboard: () -> Unit,
    onInsertPunctuation: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onBackToLetters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isBangla = voiceState.languageTag.startsWith("bn")
    val isListening = voiceState.status == VoiceTypingStatus.LISTENING

    val animatedRms by animateFloatAsState(
        targetValue = if (isListening) voiceState.rmsLevel else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "voice_rms",
    )

    val infiniteTransition = rememberInfiniteTransition(label = "voice_pulse")
    val idlePulse by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "voice_pulse_scale",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(216.dp)
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .testTag("voice_typing_panel"),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Header row: Back to ABC | Voice Language Switcher | Done/Keyboard hint
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                color = palette.actionKeySurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        onPressHaptic()
                        onBackToLetters()
                    }
                    .testTag("voice_back_to_letters"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to keyboard",
                        tint = palette.keyText,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "ABC",
                        fontFamily = PlusJakartaSansFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = palette.keyText,
                    )
                }
            }

            // 1-tap Voice Language Pill: বাংলা (BD) <-> English (US)
            Surface(
                color = palette.pillBackground,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        onPressHaptic()
                        onToggleLanguage()
                    }
                    .testTag("voice_language_toggle"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Language,
                        contentDescription = "Switch voice language",
                        tint = palette.pillActiveText,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (isBangla) "বাংলা (BD)" else "English (US)",
                        fontFamily = HindSiliguriFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = palette.pillActiveText,
                    )
                }
            }

            // 1-tap Soft Voice Boost toggle pill
            Surface(
                color = if (voiceState.softVoiceBoost) palette.pillActiveBackground else palette.keySurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        onPressHaptic()
                        onToggleSoftVoiceBoost()
                    }
                    .testTag("voice_soft_boost_toggle"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = "Toggle low voice boost",
                        tint = if (voiceState.softVoiceBoost) {
                            palette.accentKeySurface
                        } else {
                            palette.hintText
                        },
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(
                            if (voiceState.softVoiceBoost) R.string.voice_soft_boost_on
                            else R.string.voice_soft_boost_off
                        ),
                        fontFamily = PlusJakartaSansFamily,
                        fontWeight = if (voiceState.softVoiceBoost) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = if (voiceState.softVoiceBoost) palette.pillActiveText else palette.hintText,
                    )
                }
            }
        }

        // Center Hero: Permission / Unavailable / Live Animated Mic + Transcript
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            when (voiceState.status) {
                VoiceTypingStatus.NEEDS_PERMISSION -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.voice_permission_desc),
                            fontFamily = HindSiliguriFamily,
                            fontSize = 13.sp,
                            color = palette.keyText,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = {
                                onPressHaptic()
                                onGrantPermission()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accentKeySurface,
                                contentColor = palette.onAccentKey,
                            ),
                            modifier = Modifier.testTag("voice_grant_mic_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.voice_grant_mic),
                                fontFamily = PlusJakartaSansFamily,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                VoiceTypingStatus.UNAVAILABLE -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MicOff,
                            contentDescription = null,
                            tint = palette.hintText,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = voiceState.errorMessage ?: "Speech service not available on device",
                            fontFamily = HindSiliguriFamily,
                            fontSize = 12.sp,
                            color = palette.hintText,
                            textAlign = TextAlign.Center,
                        )
                        OutlinedButton(
                            onClick = {
                                onPressHaptic()
                                onSwitchSystemKeyboard()
                            },
                        ) {
                            Text(text = "Switch Keyboard", fontSize = 12.sp)
                        }
                    }
                }

                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val micBg by animateColorAsState(
                            targetValue = if (isListening) palette.accentKeySurface else palette.pillActiveBackground,
                            animationSpec = tween(180),
                            label = "voice_mic_bg",
                        )
                        val micTint = if (isListening) palette.onAccentKey else palette.pillActiveText
                        val ringScale = if (isListening) {
                            (idlePulse + animatedRms * 0.48f).coerceAtMost(1.60f)
                        } else {
                            1.0f
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(84.dp),
                        ) {
                            if (isListening) {
                                Box(
                                    modifier = Modifier
                                        .size(66.dp)
                                        .graphicsLayer {
                                            scaleX = ringScale
                                            scaleY = ringScale
                                        }
                                        .clip(CircleShape)
                                        .background(palette.accentKeySurface.copy(alpha = 0.22f)),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(micBg)
                                    .border(
                                        width = if (isListening) 0.dp else 1.dp,
                                        color = palette.divider,
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        onPressHaptic()
                                        if (isListening) onStopListening() else onStartOrRetry()
                                    }
                                    .testTag("voice_mic_action_btn"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                                    contentDescription = if (isListening) "Stop listening" else "Start voice typing",
                                    tint = micTint,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }

                        val statusText = when {
                            voiceState.partialText.isNotBlank() -> voiceState.partialText
                            isListening && voiceState.softVoiceBoost && isBangla ->
                                stringResource(R.string.voice_listening_soft_bn)
                            isListening && voiceState.softVoiceBoost ->
                                stringResource(R.string.voice_listening_soft_en)
                            isListening && isBangla -> stringResource(R.string.voice_listening_bn)
                            isListening -> stringResource(R.string.voice_listening_en)
                            voiceState.status == VoiceTypingStatus.PROCESSING ->
                                if (isBangla) "প্রসেসিং হচ্ছে…" else "Processing…"
                            !voiceState.errorMessage.isNullOrBlank() -> voiceState.errorMessage
                            voiceState.lastCommittedText.isNotBlank() ->
                                if (isBangla) "যোগ হয়েছে: ${voiceState.lastCommittedText}" else "Added: ${voiceState.lastCommittedText}"
                            else ->
                                if (isBangla) "বলতে মাইকে ট্যাপ করুন" else stringResource(R.string.voice_tap_to_speak)
                        }

                        Text(
                            text = statusText,
                            fontFamily = HindSiliguriFamily,
                            fontWeight = if (voiceState.partialText.isNotBlank()) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = if (voiceState.partialText.isNotBlank()) 15.sp else 13.sp,
                            color = if (!voiceState.errorMessage.isNullOrBlank() && !isListening) {
                                palette.pillActiveText
                            } else {
                                palette.keyText
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        }

        // Bottom Punctuation & Action Row so users can punctuate & send directly inside Voice mode
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VoiceQuickActionPill(
                label = if (isBangla) "।" else ".",
                palette = palette,
                modifier = Modifier.weight(0.9f),
                onClick = {
                    onPressHaptic()
                    onInsertPunctuation(if (isBangla) "।" else ".")
                },
            )
            VoiceQuickActionPill(
                label = ",",
                palette = palette,
                modifier = Modifier.weight(0.8f),
                onClick = {
                    onPressHaptic()
                    onInsertPunctuation(",")
                },
            )
            VoiceQuickActionPill(
                label = "?",
                palette = palette,
                modifier = Modifier.weight(0.8f),
                onClick = {
                    onPressHaptic()
                    onInsertPunctuation("?")
                },
            )
            VoiceQuickActionPill(
                label = "Space",
                palette = palette,
                modifier = Modifier.weight(1.9f),
                onClick = {
                    onPressHaptic()
                    onSpace()
                },
            )
            Box(
                modifier = Modifier
                    .weight(1.1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.actionKeySurface)
                    .clickable {
                        onPressHaptic()
                        onBackspace()
                    }
                    .testTag("voice_backspace_btn"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = palette.keyText,
                    modifier = Modifier.size(19.dp),
                )
            }
            Box(
                modifier = Modifier
                    .weight(1.3f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.accentKeySurface)
                    .clickable {
                        onPressHaptic()
                        onEnter()
                    }
                    .testTag("voice_enter_btn"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                    contentDescription = "Send / Enter",
                    tint = palette.onAccentKey,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun VoiceQuickActionPill(
    label: String,
    palette: KeyboardPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(palette.keySurface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = HindSiliguriFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = palette.keyText,
        )
    }
}
