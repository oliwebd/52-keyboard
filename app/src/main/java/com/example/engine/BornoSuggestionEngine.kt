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
        personalWords: Map<String, PersonalWordEntry> = emptyMap(),
        personalBigrams: Map<String, List<Pair<String, Int>>> = emptyMap(),
    ): EngineOutput {
        // 1. Match Custom User Dictionary phrases (by shortcut OR expansion prefix, single or multi-word)
        val customMatches = findCustomPhraseMatches(
            composingToken = composingToken,
            recentRawTokens = recentRawTokens,
            customPhrases = customPhrases,
        )

        if (language == KeyboardLanguage.ENGLISH) {
            val en = EnglishSuggestionEngine.suggest(
                token = composingToken,
                recentCommittedWords = recentCommittedWords,
                autoCorrectEnabled = englishAutoCorrect,
                personalWords = personalWords.filterKeys { !it.startsWith("bn:") },
                personalBigrams = personalBigrams,
            )
            val combined = buildList<SuggestionCandidate> {
                customMatches.filter { it.exactMatch }.forEach { match ->
                    if (none { it.text.equals(match.phrase.expansion, ignoreCase = true) }) {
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
                }
                en.candidates.forEachIndexed { idx, word ->
                    if (none { it.text.equals(word, ignoreCase = true) }) {
                        add(
                            SuggestionCandidate(
                                text = word,
                                isPrimaryAutoCorrect = idx == 0 && en.autoCorrect == word && customMatches.none { it.exactMatch },
                            )
                        )
                    }
                }
                customMatches.filter { !it.exactMatch }.forEach { match ->
                    if (none { it.text.equals(match.phrase.expansion, ignoreCase = true) }) {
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

        // 2. Bangla Phonetic Mode (powered by BanglaPhoneticEngine + BanglaContextModel)
        if (composingToken.isEmpty()) {
            val predictions = BanglaContextModel.predictNextWords(
                recentCommittedWords = recentCommittedWords,
                personalBigrams = personalBigrams,
                limit = 3,
            ).map { SuggestionCandidate(text = it) }

            return EngineOutput(
                composingBanglaPreview = "",
                candidates = predictions,
                autoCommitTextOnSpace = null,
            )
        }

        val bnResult = BanglaPhoneticEngine.suggest(
            token = composingToken,
            recentCommittedWords = recentCommittedWords,
            recentRawTokens = recentRawTokens,
            autoCorrectEnabled = banglaAutoCorrect,
            personalWords = personalWords,
            personalBigrams = personalBigrams,
            maxCandidates = 5,
        )

        val candidateList = buildList<SuggestionCandidate> {
            customMatches.filter { it.exactMatch }.forEach { match ->
                if (none { it.text == match.phrase.expansion }) {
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
            }

            // Contextual 2-word corrective phrase (e.g. "ke ovsta" -> "কি অবস্থা")
            val corrective = bnResult.correctivePhrase
            if (corrective != null && customMatches.none { it.exactMatch } && none { it.text == corrective }) {
                add(
                    SuggestionCandidate(
                        text = corrective,
                        isPrimaryAutoCorrect = true,
                        replaceRecentWordCount = 1,
                    )
                )
            }

            bnResult.candidates.forEachIndexed { idx, bn ->
                if (none { it.text == bn }) {
                    add(
                        SuggestionCandidate(
                            text = bn,
                            isPrimaryAutoCorrect = idx == 0 && corrective == null && customMatches.none { it.exactMatch },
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
        }.take(3).let { top ->
            // Keep the typed English one tap away when the lexicon doesn't know it
            if (BanglaLexicon.aliasIndex[composingToken.lowercase()] != null ||
                top.any { it.text == composingToken }
            ) {
                top
            } else {
                top.take(2) + SuggestionCandidate(text = composingToken)
            }
        }

        val singleCustom = customMatches.firstOrNull { it.exactMatch && it.replaceRecentCount == 0 }
        val autoSpace = if (banglaAutoCorrect) {
            when {
                singleCustom != null -> singleCustom.phrase.expansion
                else -> bnResult.autoCorrect
            }
        } else {
            null
        }

        val preview = autoSpace ?: bnResult.previewBangla.ifBlank {
            BanglaPhoneticTransliterator.transliterate(composingToken)
        }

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
}
