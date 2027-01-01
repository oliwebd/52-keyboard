package com.example.engine

import kotlin.math.abs

data class ScoredBanglaCandidate(
    val bangla: String,
    val score: Double,
    val source: String,
)

data class BanglaResult(
    val candidates: List<String>,
    val scoredCandidates: List<ScoredBanglaCandidate>,
    val autoCorrect: String?,
    val previewBangla: String,
    val correctivePhrase: String? = null,
)

data class PhraseDecodeResult(
    val bestText: String,
    val candidates: List<String>,
)

/**
 * Multi-candidate Bangladeshi English-to-Bangla phonetic transliteration, typo-recovery,
 * contextual disambiguation, mixed Bangla-English, and beam-search phrase decoding engine.
 */
object BanglaPhoneticEngine {

    // High-frequency short Bangla particles & postpositions frequently attached in chat
    private val coreParticles: Map<String, List<Pair<String, Double>>> = mapOf(
        "e" to listOf("এ" to 96.0),
        "er" to listOf("এর" to 96.0),
        "o" to listOf("ও" to 95.0),
        "ta" to listOf("টা" to 93.0),
        "ti" to listOf("টি" to 90.0),
        "te" to listOf("তে" to 92.0),
        "ke" to listOf("কে" to 95.0, "কি" to 72.0, "কী" to 68.0),
        "ki" to listOf("কি" to 100.0, "কী" to 94.0),
        "na" to listOf("না" to 100.0, "নাহ" to 72.0),
        "ni" to listOf("নি" to 92.0),
        "ba" to listOf("বা" to 92.0),
        "je" to listOf("যে" to 94.0),
        "to" to listOf("তো" to 94.0, "ত" to 65.0),
        "re" to listOf("রে" to 93.0),
        "ar" to listOf("আর" to 98.0),
        "ha" to listOf("হ্যাঁ" to 96.0, "হা" to 78.0),
        "hm" to listOf("হুম" to 97.0),
        "hmm" to listOf("হুম" to 98.0),
    )

    // Common English words frequently kept intact or dual-offered inside Bangladeshi Banglish sentences
    private val banglishEnglishWhitelist = setOf(
        "ok", "okay", "sorry", "thanks", "please", "pls", "plz", "welcome", "hello", "hi", "bye",
        "office", "meeting", "project", "deadline", "report", "file", "email", "mail", "message",
        "phone", "mobile", "laptop", "computer", "keyboard", "internet", "wifi", "network",
        "update", "download", "upload", "install", "uninstall", "restart", "reset", "backup",
        "screenshot", "link", "group", "page", "post", "comment", "share", "like", "follow",
        "urgent", "important", "ready", "busy", "free", "late", "early", "tomorrow", "today",
        "morning", "night", "weekend", "birthday", "party", "hotel", "hospital", "doctor",
        "traffic", "ticket", "train", "bus", "flight", "school", "college", "university", "exam",
        "class", "assignment", "presentation", "salary", "boss", "client", "team", "manager",
        "problem", "solution", "support", "help", "check", "send", "receive", "confirm", "cancel",
        "wait", "start", "stop", "test", "bug", "fix", "code", "app", "video", "photo", "audio",
        "battery", "charge", "charger", "screen", "slow", "fast", "low", "high", "good", "nice", "great", "cool",
        "perfect", "done", "complete", "submit", "review", "schedule", "design", "search",
        "sir", "mam", "friend", "miss", "love", "care",
        "dinner", "lunch", "breakfast", "coffee", "tea", "bill", "order", "delivery", "payment",
        "online", "offline", "facebook", "whatsapp", "messenger", "youtube", "google", "github",
    )

    /**
     * Single-token Bangla phonetic candidate generation & contextual ranking.
     * Generates up to [maxCandidates] (default 5) ranked Bangla candidates.
     */
    fun suggest(
        token: String,
        recentCommittedWords: List<String> = emptyList(),
        recentRawTokens: List<String> = emptyList(),
        autoCorrectEnabled: Boolean = true,
        personalWords: Map<String, PersonalWordEntry> = emptyMap(),
        personalBigrams: Map<String, List<Pair<String, Int>>> = emptyMap(),
        maxCandidates: Int = 5,
    ): BanglaResult {
        if (token.isEmpty()) {
            val next = BanglaContextModel.predictNextWords(
                recentCommittedWords = recentCommittedWords,
                personalBigrams = personalBigrams,
                limit = maxCandidates.coerceAtMost(5),
            )
            return BanglaResult(
                candidates = next,
                scoredCandidates = next.mapIndexed { i, w -> ScoredBanglaCandidate(w, 100.0 - i, "ngram") },
                autoCorrect = null,
                previewBangla = "",
            )
        }

        val lower = token.lowercase()
        val clause = BanglaContextModel.extractClauseWords(recentCommittedWords)
        val contextBoosts = BanglaContextModel.computeContextScores(clause, personalBigrams)

        val candidateScores = HashMap<String, Pair<Double, String>>(24)

        fun addCandidate(bangla: String, score: Double, source: String) {
            if (bangla.isBlank()) return
            val cur = candidateScores[bangla]
            if (cur == null || score > cur.first) {
                candidateScores[bangla] = score to source
            }
        }

        // 0. Core particles & ambiguous short forms (ensures "ke" proposes both "কে" and "কি"/"কী", "e"->"এ", "er"->"এর")
        coreParticles[lower]?.forEach { (bn, base) ->
            addCandidate(bn, 175.0 + base * 0.4, "particle")
        }

        // The user's own pick for this exact spelling beats every other source
        personalWords["bn:$token"]?.let { addCandidate(it.displayWord, 1000.0, "learned") }

        // 1. Exact Roman alias matches (highest signal)
        val aliasMatches = BanglaLexicon.aliasIndex[lower].orEmpty()
        for (entry in aliasMatches) {
            val isPrimaryAlias = entry.aliases.firstOrNull()?.equals(lower, ignoreCase = true) == true
            val primaryBonus = if (isPrimaryAlias) 18.0 else 0.0
            addCandidate(entry.bangla, 174.0 + entry.weight * 0.4 + primaryBonus, "alias")
        }

        // 2. Bangladeshi normalized phonetic-key matches (e.g. "bhalo" <-> "valo", "ovsta" <-> "obostha", "korteso")
        val inKey = BanglaPhoneticNormalizer.phoneticKey(lower)
        val keyHits = if (inKey.isNotEmpty()) BanglaLexicon.phoneticKeyIndex[inKey].orEmpty() else emptyList()
        val keyBase = if (aliasMatches.isEmpty()) 142.0 else 124.0
        for (entry in keyHits) {
            val sim = entry.aliases.maxOfOrNull {
                BanglaPhoneticNormalizer.phoneticSimilarity(lower, it)
            } ?: 0.85
            val bestAliasLen = entry.aliases.minOf { abs(it.length - lower.length) }
            val lenBonus = (6.0 - bestAliasLen * 2.0).coerceAtLeast(0.0)
            addCandidate(entry.bangla, keyBase + entry.weight * 0.35 + sim * 22.0 + lenBonus, "phonetic_key")
        }

        // 3. Consonant-skeleton matches (strongest for vowel-dropped shorthand like "kmn", "tmi", "khbr", "vlo")
        val vowelCount = lower.count { it in "aeiouy" }
        val vowelRatio = vowelCount.toDouble() / lower.length.coerceAtLeast(1)
        val isShorthand = vowelRatio <= 0.25 || (lower.length in 2..4 && vowelCount == 1 && !lower.endsWith("o") && !lower.endsWith("a") && !lower.endsWith("e") && !lower.endsWith("i"))
        val skel = BanglaPhoneticNormalizer.phoneticSkeleton(lower)
        if (skel.length >= 2) {
            for (entry in BanglaLexicon.skeletonIndex[skel].orEmpty()) {
                val sim = entry.aliases.maxOfOrNull { BanglaPhoneticNormalizer.phoneticSimilarity(lower, it) } ?: 0.5
                val skelScore = if (isShorthand) {
                    132.0 + entry.weight * 0.32 + sim * 14.0
                } else {
                    88.0 + entry.weight * 0.22 + sim * 10.0
                }
                addCandidate(entry.bangla, skelScore, "skeleton")
            }
        }
        val rawSkel = BanglaPhoneticNormalizer.rawConsonantSkeleton(lower)
        if (rawSkel.length >= 3 && rawSkel != skel) {
            for (entry in BanglaLexicon.skeletonIndex[rawSkel].orEmpty()) {
                val sim = entry.aliases.maxOfOrNull { BanglaPhoneticNormalizer.phoneticSimilarity(lower, it) } ?: 0.5
                val rawScore = if (isShorthand) {
                    120.0 + entry.weight * 0.28 + sim * 12.0
                } else {
                    82.0 + entry.weight * 0.20 + sim * 8.0
                }
                addCandidate(entry.bangla, rawScore, "raw_skeleton")
            }
        }

        // 4. SymSpell typo recovery over Bangla Roman aliases (only when no exact/phonetic-key hit exists)
        if (aliasMatches.isEmpty() && keyHits.isEmpty() && lower.length >= 3) {
            val spellHits = BanglaLexicon.aliasSymSpell.lookup(
                inputLower = lower,
                maxSuggestions = 8,
            )
            for (spell in spellHits) {
                val spellLower = spell.word.lowercase()
                val aliasEntries = BanglaLexicon.aliasIndex[spellLower].orEmpty()
                for (entry in aliasEntries) {
                    if (' ' in entry.bangla) continue
                    val sim = BanglaPhoneticNormalizer.phoneticSimilarity(lower, spellLower)
                    val distBonus = if (spell.editDistance == 1) 24.0 else 0.0
                    val editPenalty = spell.editDistance * 24.0
                    val isPrimary = entry.aliases.firstOrNull()?.equals(spellLower, ignoreCase = true) == true
                    val primaryBonus = if (isPrimary) 8.0 else 0.0
                    val score = 120.0 + entry.weight * 0.35 + sim * 22.0 + distBonus + primaryBonus - editPenalty
                    addCandidate(entry.bangla, score, "symspell")
                }
            }
        }

        // 5. Prefix trie completions (as user types prefix like "k", "val", "kort")
        if (lower.length >= 1) {
            val prefixHits = BanglaLexicon.lookupPrefix(lower, limit = 10)
            for ((alias, entry) in prefixHits) {
                if (alias == lower) continue
                val extraLen = (alias.length - lower.length).coerceAtLeast(1)
                val conciseness = 8.0 / (1.0 + extraLen * 0.35)
                val baseScore = when {
                    coreParticles[lower] != null -> 25.0
                    aliasMatches.isEmpty() && keyHits.isEmpty() -> 96.0
                    else -> 60.0
                }
                addCandidate(entry.bangla, baseScore + entry.weight * 0.26 + conciseness, "prefix")
            }
        }

        // 6. Algorithmic Avro/Ridmik transliteration + Bangla Academy canonicalization (for OOV / novel words)
        val algoVariants = BanglaPhoneticNormalizer.generateAlgorithmicVariants(token)
        val exactPhonetic = algoVariants.firstOrNull().orEmpty()
        val hasPrimaryVocabHit = aliasMatches.isNotEmpty() || keyHits.isNotEmpty()
        algoVariants.forEachIndexed { idx, variant ->
            val canonical = if (variant != "কিভাবে") {
                BanglaGrammarEngine.canonicalizeWordIfMisspelled(variant)
            } else {
                null
            }
            // Prefer curated lexicon variants over raw greedy transliteration when strong lexicon hits exist
            val base = when {
                aliasMatches.isEmpty() && candidateScores.isEmpty() -> 92.0 - idx * 8.0
                aliasMatches.isEmpty() -> 78.0 - idx * 8.0
                else -> 64.0 - idx * 6.0
            }
            if (canonical != null && canonical != variant) {
                addCandidate(canonical, base + 14.0, "avro_academy")
                addCandidate(
                    variant,
                    if (!hasPrimaryVocabHit) base - 12.0 else base,
                    if (idx == 0) "avro_exact" else "avro_variant",
                )
            } else {
                addCandidate(variant, base, if (idx == 0) "avro_exact" else "avro_variant")
            }
        }

        // 7. Personal Bangla Dictionary boost (user's own frequently committed Bangla words)
        if (personalWords.isNotEmpty()) {
            for ((pLower, pEntry) in personalWords) {
                if (pLower.startsWith("bn:")) continue
                val display = pEntry.displayWord
                if (!containsBanglaScript(display)) continue
                val pBonus = (pEntry.frequency * 4.0).coerceAtMost(36.0)
                if (candidateScores.containsKey(display)) {
                    val existing = candidateScores.getValue(display)
                    candidateScores[display] = (existing.first + pBonus) to existing.second
                } else if (exactPhonetic.isNotEmpty() && display.startsWith(exactPhonetic.take(2))) {
                    addCandidate(display, 76.0 + pBonus, "personal")
                }
            }
        }

        // 8. Mixed Bangla-English option for common English loanwords (offered cleanly without harming Bangla #1)
        if (lower in banglishEnglishWhitelist && lower.length >= 2) {
            val cleanEn = if (token.firstOrNull()?.isUpperCase() == true) {
                lower.replaceFirstChar { it.uppercaseChar() }
            } else {
                lower
            }
            // If there is no native Bangla word exact alias (or only an English loanword entry), add clean English too
            val engScore = if (aliasMatches.isEmpty() && candidateScores.values.none { it.first >= 120.0 }) {
                118.0
            } else {
                68.0
            }
            addCandidate(cleanEn, engScore, "english_loanword")
        }

        // 9. Apply N-gram context boosts + homophone disambiguation
        val finalScored = candidateScores.entries.map { (bangla, pair) ->
            val (baseScore, source) = pair
            val ngramBoost = contextBoosts[bangla] ?: 0.0
            val disambigBoost = BanglaContextModel.disambiguationBoost(clause, lower, bangla)
            val total = baseScore + ngramBoost + disambigBoost
            ScoredBanglaCandidate(bangla = bangla, score = total, source = source)
        }.sortedByDescending { it.score }

        val topCandidates = finalScored.map { it.bangla }.distinct().take(maxCandidates)
        val topOne = topCandidates.firstOrNull() ?: exactPhonetic
        val topSource = finalScored.firstOrNull()?.source

        // Direct phonetic matches (aliases, normalized phonetic keys, consonant shorthands, canonical academy forms)
        // ARE phonetic transliteration — use them for preview/space commit even when auto-complete is off.
        val isDirectPhoneticMatch = topSource in setOf(
            "learned", "particle", "alias", "phonetic_key", "skeleton", "raw_skeleton", "avro_exact", "avro_academy"
        )
        val phoneticPreview = if (isDirectPhoneticMatch) {
            topOne.ifBlank { exactPhonetic }
        } else {
            exactPhonetic.ifBlank { topOne }
        }

        val autoCommit = if (autoCorrectEnabled) {
            topOne.ifBlank { exactPhonetic }
        } else {
            null
        }

        val correctivePhrase = BanglaContextModel.detectPhraseCorrection(
            clauseWords = clause,
            prevRawToken = recentRawTokens.lastOrNull(),
            currentCandidates = topCandidates,
        )

        return BanglaResult(
            candidates = topCandidates,
            scoredCandidates = finalScored.take(maxCandidates),
            autoCorrect = autoCommit,
            previewBangla = autoCommit ?: phoneticPreview,
            correctivePhrase = correctivePhrase,
        )
    }

    /**
     * Beam-search multi-word sentence/phrase transliterator (beam width = 5).
     * Evaluates joint word emission + Bangla trigram/bigram transition probabilities across the full sentence,
     * naturally resolving context-dependent words like:
     * - "ke ovsta" -> "কি অবস্থা" (and #2 "কী অবস্থা")
     * - "amr kase aso" -> "আমার কাছে আসো"
     * - "tmi koi aso" -> "তুমি কই আছো"
     * - "ami valo asi" -> "আমি ভালো আছি" (and #2 "আমি ভাল আছি")
     * - mixed Bangla-English sentences ("ami office e jassi" / "please ektu wait koro")
     */
    fun decodePhrase(
        romanSentence: String,
        personalWords: Map<String, PersonalWordEntry> = emptyMap(),
        personalBigrams: Map<String, List<Pair<String, Int>>> = emptyMap(),
        preserveMixedEnglish: Boolean = true,
    ): PhraseDecodeResult {
        val trimmed = romanSentence.trim()
        if (trimmed.isEmpty()) return PhraseDecodeResult("", emptyList())

        val rawTokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (rawTokens.isEmpty()) return PhraseDecodeResult("", emptyList())

        data class BeamState(
            val words: List<String>,
            val score: Double,
        )

        var beams = listOf(BeamState(emptyList(), 0.0))
        val beamWidth = 5

        for (rawTok in rawTokens) {
            // Separate trailing punctuation cleanly
            var core = rawTok
            var trailingPunct = ""
            while (core.isNotEmpty() && core.last() in listOf('.', ',', '?', '!', ';', ':')) {
                val p = core.last()
                trailingPunct = (if (p == '.') '।' else p) + trailingPunct
                core = core.dropLast(1)
            }

            if (core.isEmpty()) {
                beams = beams.map { state ->
                    if (state.words.isEmpty()) BeamState(listOf(trailingPunct), state.score)
                    else BeamState(state.words.dropLast(1) + (state.words.last() + trailingPunct), state.score)
                }
                continue
            }

            // Digits pass through as Bangla digits
            if (core.all { it in '0'..'9' }) {
                val bnNum = BanglaPhoneticTransliterator.transliterate(core) + trailingPunct
                beams = beams.map { BeamState(it.words + bnNum, it.score + 50.0) }
                continue
            }

            val coreLower = core.lowercase()
            val isExplicitMixedEnglish = preserveMixedEnglish && isMixedEnglishToken(coreLower)

            val nextBeams = ArrayList<BeamState>(beamWidth * 5)
            for (beam in beams) {
                val prevWords = beam.words
                val prev2 = if (prevWords.size >= 2) prevWords[prevWords.size - 2].trimEnd('।', '?', '!', ',') else null
                val prev1 = prevWords.lastOrNull()?.trimEnd('।', '?', '!', ',')

                val tokenCandidates: List<ScoredBanglaCandidate> = if (isExplicitMixedEnglish) {
                    val enWord = if (core.first().isUpperCase()) core else coreLower
                    listOf(ScoredBanglaCandidate(enWord, 230.0, "mixed_en"))
                } else {
                    suggest(
                        token = core,
                        recentCommittedWords = prevWords,
                        recentRawTokens = emptyList(),
                        autoCorrectEnabled = true,
                        personalWords = personalWords,
                        personalBigrams = personalBigrams,
                        maxCandidates = 5,
                    ).scoredCandidates
                }

                val topChoices = tokenCandidates.take(4).ifEmpty {
                    listOf(ScoredBanglaCandidate(BanglaPhoneticTransliterator.transliterate(core), 50.0, "fallback"))
                }

                for (cand in topChoices) {
                    val wordText = cand.bangla + trailingPunct
                    val trans = BanglaContextModel.transitionScore(prev2, prev1, cand.bangla)
                    val totalScore = beam.score + cand.score + trans
                    nextBeams.add(BeamState(prevWords + wordText, totalScore))
                }
            }

            beams = nextBeams
                .sortedByDescending { it.score }
                .distinctBy { it.words.joinToString(" ") }
                .take(beamWidth)
        }

        val rankedSentences = beams.map { it.words.joinToString(" ") }.distinct()
        return PhraseDecodeResult(
            bestText = rankedSentences.firstOrNull().orEmpty(),
            candidates = rankedSentences,
        )
    }

    private fun isMixedEnglishToken(lower: String): Boolean {
        if (lower in banglishEnglishWhitelist) {
            val isBanglaCore = lower in setOf(
                "ami", "ki", "na", "ar", "mon", "din", "hat", "bas", "tin", "rat", "vat", "cha",
                "am", "ma", "kal", "bon", "nam", "ram", "dam", "jam", "ok", "hi", "bye",
            )
            return !isBanglaCore
        }
        // Any pure English dictionary word (>= 4 chars) that has zero Bangla phonetic lexicon match
        if (lower.length >= 4 &&
            BanglaLexicon.aliasIndex[lower].isNullOrEmpty() &&
            BanglaLexicon.phoneticKeyIndex[BanglaPhoneticNormalizer.phoneticKey(lower)].isNullOrEmpty() &&
            BanglaLexicon.skeletonIndex[BanglaPhoneticNormalizer.phoneticSkeleton(lower)].isNullOrEmpty()
        ) {
            val enCheck = EnglishSuggestionEngine.suggest(lower, emptyList(), false)
            if (enCheck.wordState == EnglishWordState.CORRECT_WORD ||
                enCheck.wordState == EnglishWordState.COMPLETED_WITH_ALTERNATIVES
            ) {
                return true
            }
        }
        return false
    }

    private fun containsBanglaScript(text: String): Boolean =
        text.any { it in '\u0980'..'\u09FF' }
}
