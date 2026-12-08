package com.example.engine

import com.example.data.db.CustomPhraseEntity
import com.example.data.prefs.KeyboardLanguage

/**
 * Unified suggestion & auto-correct candidate returned by BornoSuggestionEngine.
 */
data class SuggestionCandidate(
    val text: String,
    val isPrimaryAutoCorrect: Boolean = false,
    val isCustomPhrase: Boolean = false,
    val customPhraseId: Int? = null,
    val replaceRecentWordCount: Int = 0,
)

data class EngineOutput(
    val composingBanglaPreview: String,
    val candidates: List<SuggestionCandidate>,
    val autoCommitTextOnSpace: String?,
)

/**
 * Bilingual Bangla-English predictive text & auto-correct engine.
 * Ranks and returns the top 3 likely words/phrases based on current input prefix,
 * phonetic transliteration, Damerau-Levenshtein fuzzy correction, context bigrams,
 * and Custom User Dictionary frequency.
 */
class BornoSuggestionEngine {

    fun computeSuggestions(
        composingToken: String,
        recentCommittedWords: List<String>,
        recentRawTokens: List<String>,
        language: KeyboardLanguage,
        customPhrases: List<CustomPhraseEntity>,
        banglaAutoCorrect: Boolean,
        englishAutoCorrect: Boolean,
    ): EngineOutput {
        // 1. Match Custom User Dictionary phrases (by shortcut OR expansion prefix, single or multi-word)
        val customMatches = findCustomPhraseMatches(
            composingToken = composingToken,
            recentRawTokens = recentRawTokens,
            customPhrases = customPhrases,
        )

        if (language == KeyboardLanguage.ENGLISH) {
            val prevWord = recentCommittedWords.lastOrNull()
            val en = EnglishSuggestionEngine.suggest(
                token = composingToken,
                previousWord = prevWord,
                autoCorrectEnabled = englishAutoCorrect,
            )
            val combined = buildList {
                customMatches.filter { it.exactMatch }.forEach { match ->
                    add(
                        SuggestionCandidate(
                            text = match.phrase.expansion,
                            isPrimaryAutoCorrect = match.phrase.shortcut.equals(composingToken, ignoreCase = true),
                            isCustomPhrase = true,
                            customPhraseId = match.phrase.id,
                            replaceRecentWordCount = match.replaceRecentCount,
                        )
                    )
                }
                en.candidates.forEachIndexed { idx, word ->
                    if (none { it.text == word }) {
                        add(
                            SuggestionCandidate(
                                text = word,
                                isPrimaryAutoCorrect = idx == 0 && en.autoCorrect == word && customMatches.none { it.exactMatch },
                            )
                        )
                    }
                }
                customMatches.filter { !it.exactMatch }.forEach { match ->
                    if (none { it.text == match.phrase.expansion }) {
                        add(
                            SuggestionCandidate(
                                text = match.phrase.expansion,
                                isCustomPhrase = true,
                                customPhraseId = match.phrase.id,
                                replaceRecentWordCount = match.replaceRecentCount,
                            )
                        )
                    }
                }
            }.take(3)

            val exactCustom = customMatches.firstOrNull { it.exactMatch && it.replaceRecentCount == 0 }
            val autoSpace = when {
                exactCustom != null && englishAutoCorrect -> exactCustom.phrase.expansion
                en.autoCorrect != null -> en.autoCorrect
                else -> null
            }

            return EngineOutput(
                composingBanglaPreview = composingToken,
                candidates = combined,
                autoCommitTextOnSpace = autoSpace,
            )
        }

        // 2. Bangla Phonetic Mode
        if (composingToken.isEmpty()) {
            val prev = recentCommittedWords.lastOrNull()
            val twoWords = if (recentCommittedWords.size >= 2) {
                recentCommittedWords.takeLast(2).joinToString(" ")
            } else null

            val predictions = (twoWords?.let { BanglaLexicon.nextWordPredictions[it] }
                ?: prev?.let { BanglaLexicon.nextWordPredictions[it] }
                ?: listOf("আমি", "কেমন", "ভালো"))
                .take(3)
                .map { SuggestionCandidate(text = it) }

            return EngineOutput(
                composingBanglaPreview = "",
                candidates = predictions,
                autoCommitTextOnSpace = null,
            )
        }

        val lower = composingToken.lowercase()
        val phoneticExact = BanglaPhoneticTransliterator.transliterate(composingToken)
        val prevCommitted = recentCommittedWords.lastOrNull()

        val contextualMatch = BanglaLexicon.contextualOverride(prevCommitted, lower)
        val aliasMatches = BanglaLexicon.aliasIndex[lower].orEmpty()

        // Prefix predictions from 1+ characters (ranks high-frequency Bangla words matching current prefix)
        val prefixMatches = BanglaLexicon.entries
            .asSequence()
            .filter { entry ->
                entry.aliases.any { it.startsWith(lower) && it != lower }
            }
            .sortedByDescending { entry ->
                val startsPrimary = entry.aliases.firstOrNull()?.startsWith(lower) == true
                val contextBoost = if (prevCommitted != null &&
                    BanglaLexicon.nextWordPredictions[prevCommitted]?.contains(entry.bangla) == true
                ) 30 else 0
                entry.weight + (if (startsPrimary) 15 else 0) + contextBoost
            }
            .map { it.bangla }
            .distinct()
            .take(4)
            .toList()

        // Consonant skeleton fuzzy match (e.g. "khbr", "obsta", "vlo", "sndr")
        val skeleton = BanglaLexicon.consonantSkeleton(lower)
        val skeletonMatches = if (skeleton.length >= 2) {
            BanglaLexicon.skeletonIndex[skeleton].orEmpty().map { it.bangla }
        } else {
            emptyList()
        }

        // Damerau-Levenshtein edit-distance auto-correct fallback
        val fuzzyMatch = if (aliasMatches.isEmpty() && lower.length >= 3) {
            findBestFuzzyBangla(lower)
        } else {
            null
        }

        val orderedBangla = LinkedHashSet<String>()
        if (contextualMatch != null) orderedBangla.add(contextualMatch)
        aliasMatches.forEach { orderedBangla.add(it.bangla) }
        if (phoneticExact.isNotBlank() && aliasMatches.none { it.bangla == phoneticExact }) {
            if (aliasMatches.isEmpty() && skeletonMatches.isEmpty() && lower.length >= 2) {
                orderedBangla.add(phoneticExact)
            }
        }
        skeletonMatches.forEach { orderedBangla.add(it) }
        if (fuzzyMatch != null) orderedBangla.add(fuzzyMatch)
        prefixMatches.forEach { orderedBangla.add(it) }
        if (phoneticExact.isNotBlank()) orderedBangla.add(phoneticExact)

        val candidateList = buildList {
            customMatches.filter { it.exactMatch }.forEach { match ->
                add(
                    SuggestionCandidate(
                        text = match.phrase.expansion,
                        isPrimaryAutoCorrect = true,
                        isCustomPhrase = true,
                        customPhraseId = match.phrase.id,
                        replaceRecentWordCount = match.replaceRecentCount,
                    )
                )
            }

            orderedBangla.forEachIndexed { idx, bn ->
                if (none { it.text == bn }) {
                    add(
                        SuggestionCandidate(
                            text = bn,
                            isPrimaryAutoCorrect = idx == 0 && customMatches.none { it.exactMatch } &&
                                (contextualMatch != null || aliasMatches.isNotEmpty() || skeletonMatches.isNotEmpty() || fuzzyMatch != null),
                        )
                    )
                }
            }

            customMatches.filter { !it.exactMatch }.forEach { match ->
                if (none { it.text == match.phrase.expansion }) {
                    add(
                        SuggestionCandidate(
                            text = match.phrase.expansion,
                            isCustomPhrase = true,
                            customPhraseId = match.phrase.id,
                            replaceRecentWordCount = match.replaceRecentCount,
                        )
                    )
                }
            }
        }.take(3)

        val topNonMultiCustom = candidateList.firstOrNull { !it.isCustomPhrase || it.replaceRecentWordCount == 0 }
        val autoSpace = if (banglaAutoCorrect) {
            val singleCustom = customMatches.firstOrNull { it.exactMatch && it.replaceRecentCount == 0 }
            when {
                singleCustom != null -> singleCustom.phrase.expansion
                contextualMatch != null -> contextualMatch
                aliasMatches.isNotEmpty() -> aliasMatches.first().bangla
                skeletonMatches.isNotEmpty() -> skeletonMatches.first()
                fuzzyMatch != null -> fuzzyMatch
                else -> phoneticExact.ifBlank { topNonMultiCustom?.text }
            }
        } else {
            phoneticExact
        }

        val preview = autoSpace ?: phoneticExact

        return EngineOutput(
            composingBanglaPreview = preview,
            candidates = candidateList,
            autoCommitTextOnSpace = autoSpace,
        )
    }

    private data class CustomPhraseMatch(
        val phrase: CustomPhraseEntity,
        val exactMatch: Boolean,
        val replaceRecentCount: Int,
    )

    private fun findCustomPhraseMatches(
        composingToken: String,
        recentRawTokens: List<String>,
        customPhrases: List<CustomPhraseEntity>,
    ): List<CustomPhraseMatch> {
        if (composingToken.isBlank() || customPhrases.isEmpty()) return emptyList()
        val lowerToken = composingToken.lowercase()
        val phoneticPreview = BanglaPhoneticTransliterator.transliterate(composingToken)
        val lastOne = recentRawTokens.takeLast(1)
        val lastTwo = recentRawTokens.takeLast(2)

        val twoWordInput = if (lastOne.size == 1) "${lastOne[0]} $lowerToken".lowercase() else null
        val threeWordInput = if (lastTwo.size == 2) "${lastTwo[0]} ${lastTwo[1]} $lowerToken".lowercase() else null

        val matches = mutableListOf<CustomPhraseMatch>()
        for (phrase in customPhrases) {
            val sc = phrase.shortcut.trim().lowercase()
            val expLower = phrase.expansion.trim().lowercase()
            when {
                threeWordInput != null && sc == threeWordInput ->
                    matches.add(CustomPhraseMatch(phrase, exactMatch = true, replaceRecentCount = 2))
                twoWordInput != null && sc == twoWordInput ->
                    matches.add(CustomPhraseMatch(phrase, exactMatch = true, replaceRecentCount = 1))
                sc == lowerToken ->
                    matches.add(CustomPhraseMatch(phrase, exactMatch = true, replaceRecentCount = 0))
                sc.startsWith(lowerToken) && lowerToken.length >= 2 ->
                    matches.add(CustomPhraseMatch(phrase, exactMatch = false, replaceRecentCount = 0))
                twoWordInput != null && sc.startsWith(twoWordInput) ->
                    matches.add(CustomPhraseMatch(phrase, exactMatch = false, replaceRecentCount = 1))
                phoneticPreview.length >= 2 && expLower.startsWith(phoneticPreview) ->
                    matches.add(CustomPhraseMatch(phrase, exactMatch = false, replaceRecentCount = 0))
                lowerToken.length >= 2 && expLower.startsWith(lowerToken) ->
                    matches.add(CustomPhraseMatch(phrase, exactMatch = false, replaceRecentCount = 0))
            }
        }
        return matches.sortedWith(
            compareByDescending<CustomPhraseMatch> { it.exactMatch }
                .thenByDescending { it.replaceRecentCount }
                .thenByDescending { it.phrase.usageCount }
        )
    }

    private fun findBestFuzzyBangla(inputLower: String): String? {
        var bestScore = Int.MIN_VALUE
        var bestBangla: String? = null
        val maxAllowed = if (inputLower.length <= 4) 1 else 2

        for (entry in BanglaLexicon.entries) {
            for (alias in entry.aliases) {
                if (kotlin.math.abs(alias.length - inputLower.length) > maxAllowed) continue
                if (alias.firstOrNull() != inputLower.firstOrNull()) continue
                val dist = damerauLevenshtein(inputLower, alias)
                if (dist in 1..maxAllowed) {
                    val score = entry.weight - dist * 40
                    if (score > bestScore) {
                        bestScore = score
                        bestBangla = entry.bangla
                    }
                }
            }
        }
        return bestBangla
    }

    private fun damerauLevenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost,
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    dp[i][j] = minOf(dp[i][j], dp[i - 2][j - 2] + 1)
                }
            }
        }
        return dp[m][n]
    }
}
