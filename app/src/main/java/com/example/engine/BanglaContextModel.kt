package com.example.engine

/**
 * Multi-order Bangladeshi conversational Bangla N-gram & contextual disambiguation model.
 * Combines Trigram -> Bigram -> Sentence-Start backoff with personal Bangla bigrams
 * and contextual phrase rules (e.g., "ke ovsta" -> "কি অবস্থা", "amr kase aso" -> "আমার কাছে আসো",
 * "koi aso" -> "কই আছো").
 */
object BanglaContextModel {

    private data class NgramTables(
        val trigrams: Map<String, List<Pair<String, Double>>>,
        val bigrams: Map<String, List<Pair<String, Double>>>,
        val sentenceStarters: List<String>,
        val questionResponseStarters: List<String>,
    )

    private val sentenceEndingRegex = Regex("[।.!?]+$")

    private val tables: NgramTables by lazy { loadNgrams() }

    /**
     * Extracts active Bangla words in the current clause after the last sentence boundary.
     */
    fun extractClauseWords(recentCommittedWords: List<String>): List<String> {
        if (recentCommittedWords.isEmpty()) return emptyList()
        val result = ArrayList<String>(4)
        for (i in recentCommittedWords.indices.reversed()) {
            val raw = recentCommittedWords[i].trim()
            if (raw.isEmpty()) continue
            val hadBoundary = sentenceEndingRegex.containsMatchIn(raw)
            val cleaned = raw.replace(sentenceEndingRegex, "").trim()
            if (hadBoundary && result.isEmpty() && i == recentCommittedWords.lastIndex) {
                return if (raw.endsWith("?")) listOf("_Q_BOUNDARY_") else listOf("_S_BOUNDARY_")
            }
            if (hadBoundary) break
            if (cleaned.isNotEmpty()) result.add(0, cleaned)
            if (result.size >= 4) break
        }
        return result
    }

    /**
     * Returns contextual continuation scores (banglaWord -> boost) given prior committed Bangla words.
     */
    fun computeContextScores(
        clauseWords: List<String>,
        personalBigrams: Map<String, List<Pair<String, Int>>> = emptyMap(),
    ): Map<String, Double> {
        if (clauseWords.isEmpty()) return emptyMap()
        if (clauseWords.size == 1 && clauseWords[0] == "_Q_BOUNDARY_") {
            return tables.questionResponseStarters.mapIndexed { idx, w -> w to (24.0 - idx * 2.5) }.toMap()
        }
        if (clauseWords.size == 1 && clauseWords[0] == "_S_BOUNDARY_") {
            return tables.sentenceStarters.mapIndexed { idx, w -> w to (20.0 - idx * 2.5) }.toMap()
        }

        val scores = HashMap<String, Double>(24)

        // 1. Trigram context (prev2 + prev1)
        if (clauseWords.size >= 2) {
            val key2 = "${clauseWords[clauseWords.size - 2]} ${clauseWords.last()}"
            tables.trigrams[key2]?.forEach { (word, weight) ->
                val boost = 16.0 + (weight * 0.30)
                scores[word] = maxOf(scores[word] ?: 0.0, boost)
            }
        }

        // 2. Bigram context (prev1)
        val prev1 = clauseWords.last()
        tables.bigrams[prev1]?.forEach { (word, weight) ->
            val boost = 10.0 + (weight * 0.22)
            scores[word] = (scores[word] ?: 0.0) + boost
        }

        // 3. Personal Bangla bigrams & trigrams learned from user's history
        if (clauseWords.size >= 2) {
            val key2 = "${clauseWords[clauseWords.size - 2]} $prev1"
            personalBigrams[key2]?.forEach { (nextWord, freq) ->
                val boost = (freq * 12.0).coerceAtMost(52.0)
                scores[nextWord] = (scores[nextWord] ?: 0.0) + boost
            }
        }
        personalBigrams[prev1]?.forEach { (nextWord, freq) ->
            val boost = (freq * 9.0).coerceAtMost(45.0)
            scores[nextWord] = (scores[nextWord] ?: 0.0) + boost
        }

        return scores
    }

    /**
     * Predicts top N next Bangla words when the composing token is empty.
     */
    fun predictNextWords(
        recentCommittedWords: List<String>,
        personalBigrams: Map<String, List<Pair<String, Int>>> = emptyMap(),
        limit: Int = 3,
    ): List<String> {
        val clause = extractClauseWords(recentCommittedWords)
        if (clause.isEmpty()) {
            return tables.sentenceStarters.take(limit)
        }
        if (clause.size == 1 && clause[0] == "_Q_BOUNDARY_") {
            return tables.questionResponseStarters.take(limit)
        }
        if (clause.size == 1 && clause[0] == "_S_BOUNDARY_") {
            return tables.sentenceStarters.take(limit)
        }

        val scores = computeContextScores(clause, personalBigrams)
        val ranked = scores.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .distinct()
            .toMutableList()

        // Fallback to BanglaLexicon nextWordPredictions or defaults
        val prev1 = clause.lastOrNull()
        val prev2 = if (clause.size >= 2) "${clause[clause.size - 2]} $prev1" else null
        if (prev2 != null) {
            BanglaLexicon.nextWordPredictions[prev2]?.forEach {
                if (it !in ranked) ranked.add(it)
            }
        }
        if (prev1 != null) {
            BanglaLexicon.nextWordPredictions[prev1]?.forEach {
                if (it !in ranked) ranked.add(it)
            }
        }
        for (fallback in tables.sentenceStarters) {
            if (ranked.size >= limit) break
            if (fallback !in ranked) ranked.add(fallback)
        }
        return ranked.take(limit)
    }

    /**
     * Context-specific disambiguation adjustments between homophones / ambiguous Roman spellings
     * (e.g., "aso" -> আসো vs আছো, "kal" -> কাল vs কালো, "din" -> দিন vs দীন, "basha" -> ভাষা vs বাসা,
     * "pore" -> পড়ে vs পরে, "mon" -> মন vs মণ, "tara" -> তারা vs তাড়া).
     */
    fun disambiguationBoost(
        clauseWords: List<String>,
        romanLower: String,
        candidateBangla: String,
    ): Double {
        if (clauseWords.isEmpty()) return 0.0
        val prev1 = clauseWords.lastOrNull() ?: return 0.0
        val prev2 = if (clauseWords.size >= 2) clauseWords[clauseWords.size - 2] else ""
        val window = if (prev2.isNotEmpty()) "$prev2 $prev1" else prev1
        val grammarBoost = BanglaGrammarEngine.grammarVerbScoreAdjustment(clauseWords, candidateBangla)

        val lexicalDisambig = when (romanLower) {
            "aso", "asho", "aco", "acho" -> when {
                prev1 in setOf("কেমন", "কই", "কোথায়", "ভালো", "কত") ->
                    if (candidateBangla == "আছো") 55.0 else if (candidateBangla == "আসো") -20.0 else 0.0
                prev1 in setOf("কাছে", "এখানে", "বাসায়", "অফিসে", "ভিতরে", "বাড়ি", "সাথে", "চলে", "ফিরে", "তাড়াতাড়ি") ->
                    if (candidateBangla == "আসো") 55.0 else if (candidateBangla == "আছো") -20.0 else 0.0
                else -> 0.0
            }
            "asi", "ashi", "aci", "achi" -> when {
                prev1 in setOf("ভালো", "ভাল", "আমি", "খুব", "বাসায়", "অফিসে", "আলহামদুলিল্লাহ", "পাশে", "সাথে", "ব্যস্ত") ->
                    if (candidateBangla == "আছি") 48.0 else if (candidateBangla == "আসি") -12.0 else 0.0
                prev1 == "এখন" && romanLower != "ashi" ->
                    if (candidateBangla == "আছি") 48.0 else if (candidateBangla == "আসি") -12.0 else 0.0
                prev1 in setOf("এখনই", "পরে", "তাহলে", "তাড়াতাড়ি", "চলে", "ফিরে", "আজকে") ||
                    (prev1 == "এখন" && romanLower == "ashi") ->
                    if (candidateBangla == "আসি") 42.0 else 0.0
                else -> 0.0
            }
            "ase", "ashe", "ace", "ache" -> when {
                prev1 in setOf(
                    "ঠিক", "সব", "ভালো", "খারাপ", "সমস্যা", "কথা", "কাজ", "কিছু", "টাকা", "সময়",
                    "বাসায়", "অফিসে", "হাতে", "কাছে", "সাথে", "রেডি", "মিটিং", "ক্লাস", "ফ্রি",
                    "meeting", "class", "ready", "presentation", "problem", "exam", "deadline", "office",
                ) ->
                    if (candidateBangla == "আছে") 56.0 else if (candidateBangla == "আসে") -20.0 else 0.0
                prev1 in setOf("সে", "বাস", "ট্রেন", "বৃষ্টি", "ঘুম", "রোজ", "আবার", "চলে", "ফিরে", "প্রায়ই") ->
                    if (candidateBangla == "আসে") 52.0 else if (candidateBangla == "আছে") -18.0 else 0.0
                else -> 0.0
            }
            "ke", "ki", "k" -> when {
                prev1 in setOf("তুমি", "আপনি", "এখন", "আজকে", "কালকে", "এটা", "ওটা", "তাহলে", "আর") ->
                    if (candidateBangla == "কি") 35.0 else if (candidateBangla == "কে") -10.0 else 0.0
                else -> 0.0
            }
            "basha", "bhasa", "vasa", "vasha" -> when {
                prev1 in setOf("বাংলা", "ইংরেজি", "মায়ের", "মাতৃ", "সহজ", "কঠিন", "নিজের") ->
                    if (candidateBangla == "ভাষা") 55.0 else if (candidateBangla == "বাসা") -20.0 else 0.0
                prev1 in setOf("আমার", "তোমার", "আপনার", "নতুন", "আমাদের", "ওদের", "তার", "বন্ধুর") ->
                    if (candidateBangla == "বাসা") 55.0 else if (candidateBangla == "ভাষা") -20.0 else 0.0
                else -> 0.0
            }
            "pore", "pori", "pora" -> when {
                prev1 in setOf("বই", "পত্রিকা", "গল্প", "কবিতা", "কুরআন", "নামাজ", "পড়াশোনা", "অনেক", "খুব") &&
                    romanLower == "pore" ->
                    if (prev1 in setOf("বই", "পত্রিকা", "গল্প", "কবিতা", "নামাজ")) {
                        if (candidateBangla == "পড়ে") 55.0 else -15.0
                    } else if (candidateBangla == "পরে") 35.0 else 0.0
                prev1 in setOf("একটু", "অনেক", "তার", "কিছুক্ষণ", "কয়েকদিন", "আগে", "সবার", "দুপুর", "বিকেল") ->
                    if (candidateBangla == "পরে") 50.0 else if (candidateBangla == "পড়ে") -15.0 else 0.0
                else -> 0.0
            }
            "kal", "kalo" -> when {
                prev1 in setOf("আগামী", "গত", "আজ", "আসছে") ->
                    if (candidateBangla == "কাল") 55.0 else 0.0
                prev1 in setOf("রং", "রঙ", "চোখ", "চুল", "জামা", "শার্ট", "আকাশ", "মেঘ") ->
                    if (candidateBangla == "কালো") 55.0 else -15.0
                else -> 0.0
            }
            "din" -> when {
                prev1 in setOf("দয়া করে", "আমাকে", "একটু", "প্লিজ", "টাকা", "সময়", "হিসাব") ||
                    window == "দয়া করে" ->
                    if (candidateBangla == "দিন") 45.0 else 0.0
                prev1 in setOf("সারা", "কয়েক", "প্রতি", "শুভ", "নতুন", "আজকের", "ভালো", "কত", "অনেক") ->
                    if (candidateBangla == "দিন") 45.0 else 0.0
                else -> 0.0
            }
            "tara" -> when {
                prev1 in setOf("আকাশে", "রাতের", "চাঁদ", "অনেক") ->
                    if (candidateBangla == "তারা") 45.0 else 0.0
                prev1 in setOf("খুব", "অনেক", "কিসের", "এত") ->
                    if (candidateBangla == "তাড়া") 42.0 else 0.0
                else -> 0.0
            }
            "bari" -> when {
                prev1 in setOf("দেশের", "আমার", "তোমার", "গ্রামের", "আমাদের", "নতুন") ->
                    if (candidateBangla == "বাড়ি") 50.0 else 0.0
                else -> 0.0
            }
            "hat" -> when {
                prev1 in setOf("আমার", "তোমার", "ডান", "বাম", "হাতের") ->
                    if (candidateBangla == "হাত") 50.0 else 0.0
                prev1 in setOf("গ্রামের", "বড়", "বাজার", "বৈশাখী") ->
                    if (candidateBangla == "হাট") 45.0 else 0.0
                else -> 0.0
            }
            "ful", "fol" -> when {
                prev1 in setOf("সুন্দর", "লাল", "সাদা", "গোলাপ", "বাগানের") ->
                    if (candidateBangla == "ফুল") 45.0 else 0.0
                prev1 in setOf("তাজা", "মিষ্টি", "গাছের", "আম", "কলা") ->
                    if (candidateBangla == "ফল") 45.0 else 0.0
                else -> 0.0
            }
            "mon" -> when {
                prev1 in setOf("আমার", "তোমার", "ভালো", "খারাপ", "খুশি", "নরম", "সুন্দর") ->
                    if (candidateBangla == "মন") 50.0 else 0.0
                else -> 0.0
            }
            "pata" -> when {
                prev1 in setOf("গাছের", "সবুজ", "নতুন", "খাতার", "বইয়ের") ->
                    if (candidateBangla == "পাতা") 50.0 else 0.0
                else -> 0.0
            }
            "chobi" -> when {
                prev1 in setOf("সুন্দর", "নতুন", "একটা", "তোমার", "আমার") ->
                    if (candidateBangla == "ছবি") 45.0 else 0.0
                else -> 0.0
            }
            "tin" -> when {
                prev1 in setOf("এক", "দুই", "চার", "পাঁচ", "কয়েক") ->
                    if (candidateBangla == "তিন") 50.0 else 0.0
                prev1 in setOf("ঘরের", "চালের", "লোহা") ->
                    if (candidateBangla == "টিন") 45.0 else 0.0
                else -> 0.0
            }
            "bas", "bosh", "bos" -> when {
                prev1 in setOf("অফিসের", "কোম্পানির", "আমার", "নতুন") && romanLower == "bos" ->
                    if (candidateBangla == "বস") 42.0 else 0.0
                prev1 in setOf("ঢাকা", "দূরপাল্লার", "সিটি", "লোকাল") ->
                    if (candidateBangla == "বাস") 50.0 else 0.0
                else -> 0.0
            }
            else -> 0.0
        }
        return lexicalDisambig + grammarBoost
    }

    /**
     * Detects clause-aware corrective phrases while typing (spelling, bibhokti, double-plural,
     * Sadhu-Cholito consistency, and subject-verb agreement).
     */
    fun detectPhraseCorrection(
        clauseWords: List<String>,
        prevRawToken: String?,
        currentCandidates: List<String>,
    ): String? {
        return BanglaGrammarEngine.detectInteractivePhraseCorrection(
            clauseWords = clauseWords,
            prevRawToken = prevRawToken,
            currentCandidates = currentCandidates,
        )
    }

    fun detectPhraseCorrection(
        prevCommittedWord: String?,
        prevRawToken: String?,
        currentCandidates: List<String>,
    ): String? {
        return BanglaGrammarEngine.detectInteractivePhraseCorrection(
            prevCommittedWord = prevCommittedWord,
            prevRawToken = prevRawToken,
            currentCandidates = currentCandidates,
        )
    }

    /**
     * Sequence transition score used by the phrase beam-search decoder between two Bangla words.
     */
    fun transitionScore(prev2: String?, prev1: String?, nextWord: String): Double {
        var score = 0.0
        if (prev1 != null) {
            val biList = tables.bigrams[prev1]
            if (biList != null) {
                val hit = biList.firstOrNull { it.first == nextWord }
                if (hit != null) score += 25.0 + hit.second * 0.45
            }
        }
        if (prev2 != null && prev1 != null) {
            val triList = tables.trigrams["$prev2 $prev1"]
            if (triList != null) {
                val hit = triList.firstOrNull { it.first == nextWord }
                if (hit != null) score += 38.0 + hit.second * 0.55
            }
        }
        return score
    }

    private fun loadNgrams(): NgramTables {
        val trigrams = HashMap<String, MutableList<Pair<String, Double>>>(256)
        val bigrams = HashMap<String, MutableList<Pair<String, Double>>>(640)
        var sentenceStarters = listOf("আমি", "কি", "কেমন", "তুমি", "ভালো", "আসসালামু")
        var questionStarters = listOf("হ্যাঁ", "আমি", "ভালো", "না", "আলহামদুলিল্লাহ", "একটু")

        val stream = BanglaContextModel::class.java.classLoader?.getResourceAsStream("bangla_ngrams.txt")
            ?: return NgramTables(trigrams, bigrams, sentenceStarters, questionStarters)

        fun mergeInto(map: HashMap<String, MutableList<Pair<String, Double>>>, key: String, items: List<Pair<String, Double>>) {
            val existing = map[key]
            if (existing == null) {
                map[key] = items.toMutableList()
            } else {
                for ((word, w) in items) {
                    val idx = existing.indexOfFirst { it.first == word }
                    if (idx < 0) existing.add(word to w)
                    else if (w > existing[idx].second) existing[idx] = word to w
                }
                existing.sortByDescending { it.second }
            }
        }

        stream.bufferedReader().useLines { lines ->
            for (raw in lines) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val arrow = line.indexOf("->")
                if (arrow <= 0) continue
                val ctx = line.substring(0, arrow).trim()
                val rhs = line.substring(arrow + 2).trim()
                val targets = rhs.split(',').mapNotNull { item ->
                    val colon = item.lastIndexOf(':')
                    if (colon <= 0) return@mapNotNull null
                    val word = item.substring(0, colon).trim()
                    val weight = item.substring(colon + 1).trim().toDoubleOrNull() ?: return@mapNotNull null
                    word to weight
                }
                if (targets.isEmpty()) continue
                when {
                    ctx == "_START_" -> sentenceStarters = targets.map { it.first }
                    ctx == "_Q_START_" -> questionStarters = targets.map { it.first }
                    ' ' in ctx -> mergeInto(trigrams, ctx, targets)
                    else -> mergeInto(bigrams, ctx, targets)
                }
            }
        }
        return NgramTables(trigrams, bigrams, sentenceStarters, questionStarters)
    }
}
