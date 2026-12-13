package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.HindSiliguriFamily

private data class PhoneticPair(val key: String, val bangla: String)

private val shorthandTips = listOf(
    PhoneticPair("ki obsta", "কী অবস্থা"),
    PhoneticPair("ki khbr", "কি খবর"),
    PhoneticPair("Ami vlo aci", "আমি ভালো আছি।"),
    PhoneticPair("kmn aco", "কেমন আছো"),
    PhoneticPair("dhnyobad", "ধন্যবাদ"),
    PhoneticPair("slm", "আসসালামু আলাইকুম"),
    PhoneticPair("ekn kthy", "এখন কোথায়"),
    PhoneticPair("ajk kbe", "আজকে কবে"),
)

private val grammarTips = listOf(
    PhoneticPair("ami kase -> আমার কাছে", "বিভক্তি সংশোধন"),
    PhoneticPair("tmi aci -> তুমি আছো", "পুরুষ-ক্রিয়া সঙ্গতি"),
    PhoneticPair("apni koro -> আপনি করেন", "সম্মানসূচক ক্রিয়া"),
    PhoneticPair("koresi na -> করিনি", "অতীত নেতিবাচক"),
    PhoneticPair("val aci -> ভালো আছি", "প্রমিত বানান"),
    PhoneticPair("kmn aco। -> কেমন আছো?", "প্রশ্নবোধক চিহ্ন"),
)

private val vowelPairs = listOf(
    PhoneticPair("o", "অ"),
    PhoneticPair("a / A", "আ / া"),
    PhoneticPair("i", "ই / ি"),
    PhoneticPair("I / ee", "ঈ / ী"),
    PhoneticPair("u", "উ / ু"),
    PhoneticPair("U / uu", "ঊ / ূ"),
    PhoneticPair("ri", "ঋ / ৃ"),
    PhoneticPair("e", "এ / ে"),
    PhoneticPair("oi", "ঐ / ৈ"),
    PhoneticPair("O", "ও / ো"),
    PhoneticPair("ou", "ঔ / ৌ"),
)

private val consonantPairs = listOf(
    PhoneticPair("k", "ক"),
    PhoneticPair("kh", "খ"),
    PhoneticPair("g", "গ"),
    PhoneticPair("gh", "ঘ"),
    PhoneticPair("Ng", "ঙ"),
    PhoneticPair("c / ch", "চ"),
    PhoneticPair("chh", "ছ"),
    PhoneticPair("j / z", "জ / য"),
    PhoneticPair("jh", "ঝ"),
    PhoneticPair("T", "ট"),
    PhoneticPair("Th", "ঠ"),
    PhoneticPair("D", "ড"),
    PhoneticPair("Dh", "ঢ"),
    PhoneticPair("N", "ণ"),
    PhoneticPair("t", "ত"),
    PhoneticPair("th", "থ"),
    PhoneticPair("d", "দ"),
    PhoneticPair("dh", "ধ"),
    PhoneticPair("n", "ন"),
    PhoneticPair("p", "প"),
    PhoneticPair("ph / f", "ফ"),
    PhoneticPair("b", "ব"),
    PhoneticPair("bh / v", "ভ"),
    PhoneticPair("m", "ম"),
    PhoneticPair("r", "র"),
    PhoneticPair("R", "ড়"),
    PhoneticPair("l", "ল"),
    PhoneticPair("sh / S", "শ"),
    PhoneticPair("Sh", "ষ"),
    PhoneticPair("s", "স"),
    PhoneticPair("h", "হ"),
    PhoneticPair("y", "য়"),
    PhoneticPair("ng", "ং"),
    PhoneticPair("^", "ঁ"),
    PhoneticPair(".", "।"),
)

private val conjunctPairs = listOf(
    PhoneticPair("st", "স্ত"),
    PhoneticPair("sth", "স্থ"),
    PhoneticPair("nd", "ন্দ"),
    PhoneticPair("nt", "ন্ত"),
    PhoneticPair("pr", "প্র"),
    PhoneticPair("kr", "ক্র"),
    PhoneticPair("kkh / X", "ক্ষ"),
    PhoneticPair("jNG", "জ্ঞ"),
    PhoneticPair("ngg", "ঙ্গ"),
    PhoneticPair("Z / y", "্য (য-ফলা)"),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhoneticGuideScreen(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.guide_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.guide_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                GuideSectionCard(
                    title = "Speedy Shorthand Auto-Correct",
                    subtitle = "Drop vowels or type casually — Space auto-corrects to clean Bangla",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        shorthandTips.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = pair.key,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                                Text(
                                    text = pair.bangla,
                                    fontFamily = HindSiliguriFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 17.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }

            item {
                GuideSectionCard(
                    title = "Smart Spelling & Grammar Check",
                    subtitle = "Detects Bangla spelling, verb agreement, bibhokti, and punctuation automatically",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        grammarTips.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = pair.key,
                                    fontFamily = HindSiliguriFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = pair.bangla,
                                        fontFamily = HindSiliguriFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                GuideSectionCard(
                    title = "Vowels & Kars (স্বরবর্ণ)",
                    subtitle = "Use Shift for long vowels (I, U, O) or double letters (ee, oo)",
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        vowelPairs.forEach { PhoneticChip(it) }
                    }
                }
            }

            item {
                GuideSectionCard(
                    title = "Consonants (ব্যঞ্জনবর্ণ)",
                    subtitle = "Case-sensitive for retroflexes (T/t, D/d, N/n, S/s)",
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        consonantPairs.forEach { PhoneticChip(it) }
                    }
                }
            }

            item {
                GuideSectionCard(
                    title = "Conjuncts (যুক্তবর্ণ)",
                    subtitle = "Type consonants together without vowels to join automatically",
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        conjunctPairs.forEach { PhoneticChip(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideSectionCard(
    title: String,
    subtitle: String,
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
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun PhoneticChip(pair: PhoneticPair) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(10.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = pair.key,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = pair.bangla,
                fontFamily = HindSiliguriFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
