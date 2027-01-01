package com.example.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.BanglaProofreadResult
import com.example.ui.theme.HindSiliguriFamily
import com.example.ui.theme.PlusJakartaSansFamily

@Composable
fun GrammarAssistantPanel(
    proofread: BanglaProofreadResult?,
    palette: KeyboardPalette,
    onPressHaptic: () -> Unit,
    onApplyFixes: () -> Unit,
    onRefresh: () -> Unit,
    onBackToLetters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(216.dp)
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .testTag("grammar_assistant_panel"),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                color = palette.actionKeySurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        onPressHaptic()
                        onBackToLetters()
                    }
                    .testTag("grammar_back_to_letters"),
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Spellcheck,
                    contentDescription = null,
                    tint = palette.pillActiveText,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.grammar_title),
                    fontFamily = PlusJakartaSansFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = palette.keyText,
                )
            }

            IconButton(
                onClick = {
                    onPressHaptic()
                    onRefresh()
                },
                modifier = Modifier
                    .size(32.dp)
                    .testTag("grammar_refresh_btn"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Recheck text",
                    tint = palette.hintText,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Body Content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                proofread == null || proofread.originalText.isBlank() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Spellcheck,
                            contentDescription = null,
                            tint = palette.hintText,
                            modifier = Modifier.size(26.dp),
                        )
                        Text(
                            text = stringResource(R.string.grammar_empty_hint),
                            fontFamily = HindSiliguriFamily,
                            fontSize = 13.sp,
                            color = palette.hintText,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                !proofread.hasChanges -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = palette.accentKeySurface,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = stringResource(R.string.grammar_no_issues),
                            fontFamily = HindSiliguriFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = palette.keyText,
                        )
                        Text(
                            text = proofread.originalText.trim(),
                            fontFamily = HindSiliguriFamily,
                            fontSize = 12.sp,
                            color = palette.hintText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        item {
                            Surface(
                                color = palette.keySurface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, palette.divider, RoundedCornerShape(12.dp)),
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    Text(
                                        text = "বাংলা একাডেমি সংশোধন (${proofread.corrections.size}):",
                                        fontFamily = HindSiliguriFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = palette.pillActiveText,
                                    )
                                    Text(
                                        text = proofread.correctedText.trim(),
                                        fontFamily = HindSiliguriFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp,
                                        color = palette.keyText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        items(proofread.corrections) { corr ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.pillBackground)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = corr.original,
                                            fontFamily = HindSiliguriFamily,
                                            fontSize = 12.sp,
                                            color = palette.hintText,
                                            textDecoration = TextDecoration.LineThrough,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "→",
                                            fontSize = 12.sp,
                                            color = palette.hintText,
                                        )
                                        Text(
                                            text = corr.replacement,
                                            fontFamily = HindSiliguriFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = palette.pillActiveText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = palette.pillActiveBackground,
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            text = corr.kind.badgeBn,
                                            fontFamily = HindSiliguriFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.sp,
                                            color = palette.pillActiveText,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                if (corr.reason.isNotBlank()) {
                                    Text(
                                        text = corr.reason,
                                        fontFamily = HindSiliguriFamily,
                                        fontSize = 10.sp,
                                        color = palette.hintText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Action Button
        if (proofread != null && proofread.hasChanges) {
            Button(
                onClick = {
                    onPressHaptic()
                    onApplyFixes()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accentKeySurface,
                    contentColor = palette.onAccentKey,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .testTag("grammar_apply_fix_btn"),
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoFixHigh,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "সব ঠিক করুন (${proofread.corrections.size}) · ${stringResource(R.string.grammar_apply_fix)}",
                    fontFamily = HindSiliguriFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                )
            }
        } else {
            Surface(
                color = palette.actionKeySurface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onPressHaptic()
                        onBackToLetters()
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "কীবোর্ডে ফিরে যান",
                        fontFamily = HindSiliguriFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = palette.keyText,
                    )
                }
            }
        }
    }
}
