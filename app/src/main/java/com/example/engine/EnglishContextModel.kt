package com.example.engine

/**
 * Lightweight on-device multi-order (trigram -> bigram -> structural backoff)
 * contextual language model for English next-word prediction and prefix rescoring.
 */
object EnglishContextModel {

    data class WeightedNextWord(val word: String, val score: Double)

    private val trigrams: Map<String, List<WeightedNextWord>>
    private val bigrams: Map<String, List<WeightedNextWord>>

    init {
        val tri = HashMap<String, List<WeightedNextWord>>(256)
        val bi = HashMap<String, List<WeightedNextWord>>(256)
        val stream = EnglishContextModel::class.java.classLoader?.getResourceAsStream("english_ngrams.txt")
        if (stream != null) {
            stream.bufferedReader().useLines { lines ->
                for (raw in lines) {
                    val line = raw.trim()
                    if (line.isEmpty() || line.startsWith("#")) continue
                    val parts = line.split('|')
                    if (parts.size != 3) continue
                    val order = parts[0].toIntOrNull() ?: continue
                    val ctx = parts[1].trim().lowercase()
                    val items = parts[2].split(',').mapNotNull { entry ->
                        val kv = entry.split(':')
                        if (kv.size != 2) return@mapNotNull null
                        val w = kv[0].trim()
                        val s = kv[1].trim().toDoubleOrNull() ?: return@mapNotNull null
                        if (w.isEmpty()) null else WeightedNextWord(w, s)
                    }.sortedByDescending { it.score }

                    if (items.isNotEmpty()) {
                        if (order == 3) tri[ctx] = items
                        else if (order == 2) bi[ctx] = items
                    }
                }
            }
        }
        trigrams = tri
        bigrams = bi
    }

    /**
     * Extracts clean lowercase words within the current sentence boundary.
     */
    fun extractSentenceWords(recentCommittedWords: List<String>): List<String> {
        if (recentCommittedWords.isEmpty()) return emptyList()
        val result = ArrayList<String>(4)
        for (i in recentCommittedWords.lastIndex downTo 0) {
            val raw = recentCommittedWords[i].trim()
            if (raw.isEmpty()) continue
            val lastChar = raw.last()
            if (lastChar == '.' || lastChar == '?' || lastChar == '!' || lastChar == '।') {
                // Sentence ended before this point
                break
            }
            val cleaned = raw.trimEnd(',', ';', ':').lowercase()
            if (cleaned.isNotEmpty()) {
                result.add(cleaned)
            }
            if (result.size >= 4) break
        }
        return result.reversed()
    }

    /**
     * Checks if the most recent committed token ended a sentence with a question or statement mark.
     */
    fun endsWithQuestion(recentCommittedWords: List<String>): Boolean {
        val last = recentCommittedWords.lastOrNull()?.trim().orEmpty()
        return last.endsWith("?")
    }

    fun predictNextWords(
        recentCommittedWords: List<String>,
        personalBigrams: Map<String, List<Pair<String, Int>>> = emptyMap(),
        limit: Int = 3,
    ): List<String> {
        val sentenceWords = extractSentenceWords(recentCommittedWords)
        if (sentenceWords.isEmpty()) {
            return if (endsWithQuestion(recentCommittedWords)) {
                listOf("Yes", "I", "Sure").take(limit)
            } else {
                listOf("I", "How", "The").take(limit)
            }
        }

        val scoreMap = computeContextScores(sentenceWords, personalBigrams)
        val merged = LinkedHashMap<String, Double>()
        for ((word, score) in scoreMap) {
            merged[word] = score
        }

        // Pad with natural structural fallbacks if fewer than 3
        val lastWord = sentenceWords.last()
        for (fallback in structuralFallbacks(lastWord)) {
            val key = fallback.lowercase()
            if (!merged.containsKey(key)) {
                merged[key] = 25.0
            }
        }

        val globalDefaults = listOf("the", "to", "a", "and", "in", "you", "it", "for")
        for (def in globalDefaults) {
            if (merged.size >= limit) break
            if (!merged.containsKey(def) && def != lastWord) {
                merged[def] = 10.0
            }
        }

        return merged.entries
            .sortedByDescending { it.value }
            .map { (w, _) -> formatNextWordCase(w) }
            .distinctBy { it.lowercase() }
            .take(limit)
    }

    /**
     * Returns a map of lowercase candidate word -> contextual relevance boost (0..160).
     */
    fun computeContextScores(
        sentenceWords: List<String>,
        personalBigrams: Map<String, List<Pair<String, Int>>> = emptyMap(),
    ): Map<String, Double> {
        if (sentenceWords.isEmpty()) return emptyMap()
        val scores = LinkedHashMap<String, Double>(24)
        val wLast = sentenceWords.last()
        val wPrev = if (sentenceWords.size >= 2) sentenceWords[sentenceWords.size - 2] else null
        val triKey = if (wPrev != null) "$wPrev $wLast" else null

        // 1. Personal trigram & bigram boosts (adapted to user's own typing style)
        if (triKey != null) {
            personalBigrams[triKey]?.forEach { (nextWord, count) ->
                val boost = 75.0 + (count * 8.0).coerceAtMost(45.0)
                val key = nextWord.lowercase()
                scores[key] = maxOf(scores[key] ?: 0.0, boost)
            }
        }
        personalBigrams[wLast]?.forEach { (nextWord, count) ->
            val boost = 50.0 + (count * 6.0).coerceAtMost(40.0)
            val key = nextWord.lowercase()
            scores[key] = maxOf(scores[key] ?: 0.0, boost)
        }

        // 2. Static Trigram (highest static weight)
        if (triKey != null) {
            trigrams[triKey]?.forEach { item ->
                val key = item.word.lowercase()
                val boost = item.score * 1.15
                scores[key] = maxOf(scores[key] ?: 0.0, boost)
            }
        }

        // 3. Static Bigram (weighted backoff; still informative if trigram missing or partial)
        bigrams[wLast]?.forEach { item ->
            val key = item.word.lowercase()
            val boost = item.score * 0.78
            if (scores.containsKey(key)) {
                scores[key] = scores.getValue(key) + item.score * 0.12
            } else {
                scores[key] = boost
            }
        }

        // 4. Structural / Grammatical collocation boosts
        for ((idx, fallback) in structuralFallbacks(wLast).withIndex()) {
            val key = fallback.lowercase()
            val boost = (48.0 - idx * 6.0).coerceAtLeast(18.0)
            if (!scores.containsKey(key)) {
                scores[key] = boost
            }
        }

        return scores
    }

    private fun structuralFallbacks(prev: String): List<String> = when (prev) {
        "an" -> listOf("apple", "orange", "email", "hour", "example", "idea")
        "a" -> listOf("good", "great", "new", "few", "lot", "little")
        "the" -> listOf("best", "same", "first", "next", "time", "world")
        "my", "your", "his", "her", "our", "their" -> listOf("friend", "work", "time", "help", "name", "home")
        "to" -> listOf("be", "do", "go", "get", "see", "make")
        "will", "would", "can", "could", "should", "must", "may", "might" -> listOf("be", "you", "have", "not", "do")
        "am", "is", "are", "was", "were" -> listOf("going", "good", "not", "here", "ready")
        "very", "so", "really", "too", "quite" -> listOf("good", "much", "happy", "nice", "important")
        "in", "on", "at", "for", "from", "with", "about", "by" -> listOf("the", "my", "your", "this", "a")
        "and", "but", "or" -> listOf("the", "I", "you", "it")
        else -> emptyList()
    }

    private fun formatNextWordCase(wordLower: String): String {
        return when (wordLower) {
            "i" -> "I"
            "i'm" -> "I'm"
            "i've" -> "I've"
            "i'd" -> "I'd"
            "i'll" -> "I'll"
            "bangla" -> "Bangla"
            "bangladesh" -> "Bangladesh"
            "dhaka" -> "Dhaka"
            "english" -> "English"
            "bornokey" -> "BornoKey"
            else -> wordLower
        }
    }
}
