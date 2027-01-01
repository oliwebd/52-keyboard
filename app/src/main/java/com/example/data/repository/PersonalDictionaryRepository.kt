package com.example.data.repository

import com.example.data.db.CustomPhraseDao
import com.example.data.db.PersonalBigramEntity
import com.example.data.db.PersonalDictionaryDao
import com.example.data.db.PersonalWordEntity
import com.example.engine.PersonalWordEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PersonalDictionaryRepository(
    private val personalDao: PersonalDictionaryDao,
    private val customPhraseDao: CustomPhraseDao,
) {
    val personalWordsMap: Flow<Map<String, PersonalWordEntry>> =
        personalDao.observeWords().map { rows ->
            val map = LinkedHashMap<String, PersonalWordEntry>(rows.size)
            for (row in rows) {
                map[row.normalizedWord] = PersonalWordEntry(
                    displayWord = row.displayWord,
                    frequency = row.frequency,
                )
            }
            map
        }

    val learnedWords: Flow<List<PersonalWordEntity>> =
        personalDao.observeWords()

    val personalWordCount: Flow<Int> =
        personalDao.observeWords().map { it.size }

    val personalBigramsMap: Flow<Map<String, List<Pair<String, Int>>>> =
        personalDao.observeBigrams().map { rows ->
            val grouped = HashMap<String, MutableList<Pair<String, Int>>>()
            for (row in rows) {
                grouped.getOrPut(row.contextKey) { ArrayList(4) }
                    .add(row.nextWord to row.count)
            }
            grouped
        }

    suspend fun observeCommittedWord(
        word: String,
        recentSentenceWords: List<String>,
    ) {
        val cleaned = word.trim().trimEnd(',', '.', '?', '!', ';', ':', '।')
        if (cleaned.length < 2 || cleaned.length > 32) return
        if (!cleaned.any { it.isLetter() }) return

        val normalized = cleaned.lowercase()
        val now = System.currentTimeMillis()
        val existingWord = personalDao.getWord(normalized)

        // Preserve capitalized proper nouns (e.g. "Oliur", "Dhaka") when learned
        val preferredDisplay = when {
            existingWord != null && existingWord.displayWord.firstOrNull()?.isUpperCase() == true ->
                existingWord.displayWord
            cleaned.firstOrNull()?.isUpperCase() == true && cleaned.drop(1).any { it.isLowerCase() } ->
                cleaned
            else -> existingWord?.displayWord ?: normalized
        }

        personalDao.upsertWord(
            PersonalWordEntity(
                normalizedWord = normalized,
                displayWord = preferredDisplay,
                frequency = (existingWord?.frequency ?: 0) + 1,
                isCustomWord = existingWord?.isCustomWord ?: true,
                lastUsedAt = now,
            )
        )

        // Learn personal bigram & trigram context transitions
        val cleanContext = recentSentenceWords
            .mapNotNull {
                val c = it.trim().trimEnd(',', '.', '?', '!', ';', ':', '।').lowercase()
                c.takeIf { token -> token.isNotEmpty() && token.any { ch -> ch.isLetter() } }
            }
        val prev1 = cleanContext.lastOrNull()
        if (prev1 != null && prev1 != normalized) {
            upsertBigramCount(prev1, normalized, now)
            val prev2 = if (cleanContext.size >= 2) cleanContext[cleanContext.size - 2] else null
            if (prev2 != null) {
                upsertBigramCount("$prev2 $prev1", normalized, now)
            }
        }
    }

    private suspend fun upsertBigramCount(contextKey: String, nextWord: String, now: Long) {
        val existing = personalDao.getBigram(contextKey, nextWord)
        personalDao.upsertBigram(
            PersonalBigramEntity(
                contextKey = contextKey,
                nextWord = nextWord,
                count = (existing?.count ?: 0) + 1,
                lastUsedAt = now,
            )
        )
    }

    suspend fun learnChoice(roman: String, choice: String) {
        val key = "bn:$roman"
        personalDao.upsertWord(
            PersonalWordEntity(
                normalizedWord = key,
                displayWord = choice,
                frequency = (personalDao.getWord(key)?.frequency ?: 0) + 1,
            )
        )
    }

    suspend fun deleteWord(normalizedWord: String) {
        personalDao.deleteWord(normalizedWord)
    }

    suspend fun clearAllLearnedData() {
        personalDao.clearAllWords()
        personalDao.clearAllBigrams()
        customPhraseDao.clearAutoLearnedPhrases()
        customPhraseDao.clearAllObservations()
    }
}
