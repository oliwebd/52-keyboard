package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.db.CustomPhraseEntity
import com.example.data.db.PersonalWordEntity
import com.example.ui.theme.HindSiliguriFamily

private val phraseCategories = listOf("All", "Auto-learned", "Bangla", "Greeting", "English", "Work")

@Composable
fun DictionaryScreen(
    phrases: List<CustomPhraseEntity>,
    onAddPhrase: (shortcut: String, expansion: String, category: String) -> Unit,
    onUpdatePhrase: (CustomPhraseEntity) -> Unit,
    onDeletePhrase: (Int) -> Unit,
    modifier: Modifier = Modifier,
    learnedWords: List<PersonalWordEntity> = emptyList(),
    onDeleteLearnedWord: (String) -> Unit = {},
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var editingPhrase by remember { mutableStateOf<CustomPhraseEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val autoLearnedTotal = remember(phrases, learnedWords) {
        phrases.count { it.isAutoLearned } + learnedWords.size
    }

    val filtered = remember(phrases, searchQuery, selectedCategory) {
        phrases.filter { item ->
            val matchesCategory = when (selectedCategory) {
                "All" -> true
                "Auto-learned" -> item.isAutoLearned
                else -> item.category == selectedCategory
            }
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                item.shortcut.lowercase().contains(q) ||
                item.expansion.lowercase().contains(q)
            matchesCategory && matchesQuery
        }
    }

    val filteredLearnedWords = remember(learnedWords, searchQuery, selectedCategory) {
        if (selectedCategory != "Auto-learned") {
            emptyList()
        } else {
            val q = searchQuery.trim().lowercase()
            learnedWords.filter { word ->
                q.isEmpty() ||
                    word.displayWord.lowercase().contains(q) ||
                    word.normalizedWord.removePrefix("bn:").lowercase().contains(q)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_phrase_fab"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.dictionary_add),
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.dictionary_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.dictionary_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.dictionary_search_hint)) },
                    leadingIcon = {
                        Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dictionary_search_input"),
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(phraseCategories) { cat ->
                        val chipLabel = if (cat == "Auto-learned" && autoLearnedTotal > 0) {
                            "$cat ($autoLearnedTotal)"
                        } else {
                            cat
                        }
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(chipLabel) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val isAutoLearnedTab = selectedCategory == "Auto-learned"
                val isEmpty = filtered.isEmpty() && (!isAutoLearnedTab || filteredLearnedWords.isEmpty())

                if (isEmpty) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 24.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = stringResource(
                                    if (isAutoLearnedTab) {
                                        R.string.dictionary_auto_learned_empty
                                    } else {
                                        R.string.dictionary_empty
                                    }
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 84.dp),
                    ) {
                        items(filtered, key = { "phrase_${it.id}" }) { phrase ->
                            PhraseCard(
                                phrase = phrase,
                                onEdit = { editingPhrase = phrase },
                                onDelete = { onDeletePhrase(phrase.id) },
                            )
                        }
                        if (isAutoLearnedTab) {
                            items(
                                filteredLearnedWords,
                                key = { "word_${it.normalizedWord}" },
                            ) { word ->
                                LearnedWordCard(
                                    word = word,
                                    onDelete = { onDeleteLearnedWord(word.normalizedWord) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        PhraseEditorDialog(
            initialPhrase = null,
            onDismiss = { showAddDialog = false },
            onSave = { shortcut, expansion, category ->
                onAddPhrase(shortcut, expansion, category)
                showAddDialog = false
            },
        )
    }

    editingPhrase?.let { current ->
        PhraseEditorDialog(
            initialPhrase = current,
            onDismiss = { editingPhrase = null },
            onSave = { shortcut, expansion, category ->
                onUpdatePhrase(
                    current.copy(
                        shortcut = shortcut,
                        expansion = expansion,
                        category = category,
                    )
                )
                editingPhrase = null
            },
        )
    }
}

@Composable
private fun PhraseCard(
    phrase: CustomPhraseEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("phrase_card_${phrase.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = phrase.expansion,
                    fontFamily = HindSiliguriFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = phrase.shortcut,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = phrase.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    if (phrase.isAutoLearned) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "Auto",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (phrase.usageCount > 0) {
                        Text(
                            text = "${phrase.usageCount}×",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("edit_phrase_${phrase.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.cd_edit_phrase),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_phrase_${phrase.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_phrase),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun LearnedWordCard(
    word: PersonalWordEntity,
    onDelete: () -> Unit,
) {
    val isPhoneticChoice = word.normalizedWord.startsWith("bn:")
    val romanShortcut = if (isPhoneticChoice) {
        word.normalizedWord.removePrefix("bn:")
    } else {
        null
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("learned_word_card_${word.normalizedWord}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = word.displayWord,
                    fontFamily = HindSiliguriFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (romanShortcut != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = romanShortcut,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "Phonetic",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "Word",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "Auto",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (word.frequency > 0) {
                        Text(
                            text = "${word.frequency}×",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_learned_word_${word.normalizedWord}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_phrase),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun PhraseEditorDialog(
    initialPhrase: CustomPhraseEntity?,
    onDismiss: () -> Unit,
    onSave: (shortcut: String, expansion: String, category: String) -> Unit,
) {
    var shortcut by remember { mutableStateOf(initialPhrase?.shortcut ?: "") }
    var expansion by remember { mutableStateOf(initialPhrase?.expansion ?: "") }
    var category by remember { mutableStateOf(initialPhrase?.category ?: "Bangla") }
    val categories = listOf("Bangla", "Greeting", "English", "Work")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (initialPhrase == null) R.string.dictionary_add else R.string.dictionary_edit
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = shortcut,
                    onValueChange = { shortcut = it },
                    label = { Text(stringResource(R.string.dictionary_shortcut_label)) },
                    placeholder = { Text(stringResource(R.string.dictionary_shortcut_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_shortcut_input"),
                )
                OutlinedTextField(
                    value = expansion,
                    onValueChange = { expansion = it },
                    label = { Text(stringResource(R.string.dictionary_expansion_label)) },
                    placeholder = { Text(stringResource(R.string.dictionary_expansion_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_expansion_input"),
                )
                Text(
                    text = stringResource(R.string.dictionary_category_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(shortcut, expansion, category) },
                enabled = shortcut.isNotBlank() && expansion.isNotBlank(),
                modifier = Modifier.testTag("dialog_save_phrase_btn"),
            ) {
                Text(stringResource(R.string.dictionary_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dictionary_cancel))
            }
        },
    )
}
