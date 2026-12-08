package com.example.engine

/**
 * Prefix-Trie + Frequency-Weighted + Damerau-Levenshtein English predictive text
 * and auto-correct engine returning the top 3 likely words for the current prefix.
 */
object EnglishSuggestionEngine {

    private data class WeightedWord(val word: String, val weight: Int)

    private class TrieNode {
        val children = HashMap<Char, TrieNode>()
        var wordWeight: Int = 0
        var fullWord: String? = null
    }

    private val typoCorrections = mapOf(
        "teh" to "the",
        "adn" to "and",
        "taht" to "that",
        "wiht" to "with",
        "hte" to "the",
        "im" to "I'm",
        "ive" to "I've",
        "id" to "I'd",
        "ill" to "I'll",
        "dont" to "don't",
        "cant" to "can't",
        "wont" to "won't",
        "didnt" to "didn't",
        "isnt" to "isn't",
        "wasnt" to "wasn't",
        "wouldnt" to "wouldn't",
        "shouldnt" to "shouldn't",
        "couldnt" to "couldn't",
        "hes" to "he's",
        "shes" to "she's",
        "thats" to "that's",
        "whats" to "what's",
        "its" to "it's",
        "thx" to "thanks",
        "tnx" to "thanks",
        "pls" to "please",
        "plz" to "please",
        "hlw" to "hello",
        "helo" to "hello",
        "hlo" to "hello",
        "u" to "you",
        "ur" to "your",
        "r" to "are",
        "y" to "why",
        "bcz" to "because",
        "becuase" to "because",
        "becoz" to "because",
        "recieve" to "receive",
        "definately" to "definitely",
        "seperate" to "separate",
        "occured" to "occurred",
        "untill" to "until",
        "tommorow" to "tomorrow",
        "tmrw" to "tomorrow",
        "tody" to "today",
        "msg" to "message",
        "gud" to "good",
        "mrng" to "morning",
        "nite" to "night",
        "gr8" to "great",
        "ty" to "thank you",
        "np" to "no problem",
        "nvm" to "never mind",
        "idk" to "I don't know",
    )

    // Ranked by everyday conversational frequency
    private val weightedVocabulary: List<WeightedWord> = listOf(
        // Top pronouns, connectors & auxiliaries (90-100)
        WeightedWord("the", 100), WeightedWord("I", 99), WeightedWord("you", 99),
        WeightedWord("and", 98), WeightedWord("to", 98), WeightedWord("a", 97),
        WeightedWord("is", 97), WeightedWord("are", 96), WeightedWord("in", 96),
        WeightedWord("it", 95), WeightedWord("that", 95), WeightedWord("for", 95),
        WeightedWord("this", 94), WeightedWord("with", 94), WeightedWord("have", 94),
        WeightedWord("on", 93), WeightedWord("what", 93), WeightedWord("how", 93),
        WeightedWord("we", 92), WeightedWord("my", 92), WeightedWord("your", 92),
        WeightedWord("be", 91), WeightedWord("not", 91), WeightedWord("but", 91),
        WeightedWord("do", 90), WeightedWord("can", 90), WeightedWord("will", 90),
        // High-frequency conversational words (75-89)
        WeightedWord("hello", 89), WeightedWord("hi", 88), WeightedWord("hey", 87),
        WeightedWord("good", 89), WeightedWord("morning", 87), WeightedWord("night", 86),
        WeightedWord("thanks", 88), WeightedWord("thank", 87), WeightedWord("please", 87),
        WeightedWord("sorry", 86), WeightedWord("okay", 86), WeightedWord("sure", 85),
        WeightedWord("great", 85), WeightedWord("nice", 84), WeightedWord("fine", 84),
        WeightedWord("today", 85), WeightedWord("tomorrow", 83), WeightedWord("now", 86),
        WeightedWord("here", 85), WeightedWord("there", 85), WeightedWord("where", 84),
        WeightedWord("when", 85), WeightedWord("why", 84), WeightedWord("who", 83),
        WeightedWord("about", 85), WeightedWord("just", 86), WeightedWord("like", 86),
        WeightedWord("know", 85), WeightedWord("think", 84), WeightedWord("want", 84),
        WeightedWord("need", 84), WeightedWord("going", 84), WeightedWord("coming", 83),
        WeightedWord("doing", 83), WeightedWord("working", 82), WeightedWord("waiting", 81),
        WeightedWord("home", 84), WeightedWord("work", 83), WeightedWord("office", 80),
        WeightedWord("time", 85), WeightedWord("day", 83), WeightedWord("week", 81),
        WeightedWord("friend", 82), WeightedWord("family", 80), WeightedWord("love", 84),
        WeightedWord("happy", 82), WeightedWord("birthday", 79), WeightedWord("awesome", 80),
        WeightedWord("really", 83), WeightedWord("very", 83), WeightedWord("much", 82),
        WeightedWord("more", 83), WeightedWord("some", 82), WeightedWord("all", 84),
        WeightedWord("from", 84), WeightedWord("they", 83), WeightedWord("them", 81),
        WeightedWord("their", 80), WeightedWord("was", 85), WeightedWord("were", 81),
        WeightedWord("been", 80), WeightedWord("has", 82), WeightedWord("had", 81),
        WeightedWord("would", 83), WeightedWord("could", 82), WeightedWord("should", 82),
        // Everyday verbs, nouns, & tech/Bangladesh terms (55-78)
        WeightedWord("message", 78), WeightedWord("call", 78), WeightedWord("phone", 77),
        WeightedWord("meeting", 76), WeightedWord("reply", 75), WeightedWord("send", 76),
        WeightedWord("sending", 74), WeightedWord("check", 76), WeightedWord("update", 75),
        WeightedWord("ready", 76), WeightedWord("soon", 77), WeightedWord("later", 76),
        WeightedWord("before", 76), WeightedWord("after", 77), WeightedWord("always", 76),
        WeightedWord("never", 76), WeightedWord("maybe", 76), WeightedWord("probably", 73),
        WeightedWord("actually", 74), WeightedWord("definitely", 72), WeightedWord("because", 77),
        WeightedWord("everything", 73), WeightedWord("something", 74), WeightedWord("anything", 73),
        WeightedWord("nothing", 73), WeightedWord("everyone", 72), WeightedWord("someone", 72),
        WeightedWord("better", 75), WeightedWord("best", 76), WeightedWord("well", 78),
        WeightedWord("right", 78), WeightedWord("wrong", 72), WeightedWord("problem", 74),
        WeightedWord("question", 73), WeightedWord("answer", 72), WeightedWord("help", 77),
        WeightedWord("make", 77), WeightedWord("take", 77), WeightedWord("give", 76),
        WeightedWord("get", 82), WeightedWord("got", 79), WeightedWord("see", 81),
        WeightedWord("look", 77), WeightedWord("come", 79), WeightedWord("go", 81),
        WeightedWord("say", 77), WeightedWord("said", 76), WeightedWord("tell", 77),
        WeightedWord("ask", 74), WeightedWord("feel", 75), WeightedWord("try", 74),
        WeightedWord("leave", 71), WeightedWord("wait", 75), WeightedWord("start", 73),
        WeightedWord("finish", 71), WeightedWord("done", 76), WeightedWord("busy", 74),
        WeightedWord("free", 73), WeightedWord("food", 72), WeightedWord("lunch", 71),
        WeightedWord("dinner", 71), WeightedWord("breakfast", 68), WeightedWord("coffee", 70),
        WeightedWord("tea", 70), WeightedWord("water", 73), WeightedWord("weather", 68),
        WeightedWord("weekend", 72), WeightedWord("yesterday", 71), WeightedWord("tonight", 73),
        WeightedWord("evening", 72), WeightedWord("afternoon", 70), WeightedWord("welcome", 74),
        WeightedWord("congratulations", 68), WeightedWord("understand", 71), WeightedWord("important", 71),
        WeightedWord("project", 71), WeightedWord("receive", 69), WeightedWord("separate", 66),
        WeightedWord("world", 76), WeightedWord("people", 76), WeightedWord("place", 72),
        WeightedWord("bangla", 75), WeightedWord("bangladesh", 74), WeightedWord("dhaka", 73),
        WeightedWord("keyboard", 72), WeightedWord("typing", 71), WeightedWord("english", 73),
        WeightedWord("language", 70), WeightedWord("dictionary", 68), WeightedWord("phrase", 67),
    )

    private val trieRoot: TrieNode by lazy {
        TrieNode().also { root ->
            for (entry in weightedVocabulary) {
                var node = root
                for (ch in entry.word.lowercase()) {
                    node = node.children.getOrPut(ch) { TrieNode() }
                }
                if (entry.weight > node.wordWeight) {
                    node.wordWeight = entry.weight
                    node.fullWord = entry.word
                }
            }
        }
    }

    private val nextWords = mapOf(
        "how" to listOf("are", "is", "was"),
        "are" to listOf("you", "we", "they"),
        "i" to listOf("am", "have", "will"),
        "i'm" to listOf("good", "doing", "on"),
        "good" to listOf("morning", "night", "luck"),
        "thank" to listOf("you", "you!", "goodness"),
        "thanks" to listOf("so", "a", "for"),
        "see" to listOf("you", "soon", "later"),
        "on" to listOf("my", "the", "time"),
        "my" to listOf("way", "friend", "home"),
        "what" to listOf("is", "are", "about"),
        "where" to listOf("are", "is", "were"),
    )

    data class EnglishResult(
        val candidates: List<String>,
        val autoCorrect: String?,
    )

    fun suggest(
        token: String,
        previousWord: String?,
        autoCorrectEnabled: Boolean,
    ): EnglishResult {
        val prevLower = previousWord?.lowercase()?.trim()
        val contextBoostSet = prevLower?.let { nextWords[it] }?.toSet().orEmpty()

        if (token.isEmpty()) {
            val preds = prevLower?.let { nextWords[it] } ?: listOf("I", "How", "Good")
            return EnglishResult(candidates = preds.take(3), autoCorrect = null)
        }

        val lower = token.lowercase()
        val isCapitalized = token.firstOrNull()?.isUpperCase() == true
        val exactTypo = typoCorrections[lower]

        // 1. Trie prefix completions sorted by frequency + contextual bigram boost
        val prefixHits = queryTriePrefix(lower)
            .sortedByDescending { item ->
                val exactBonus = if (item.word.equals(lower, ignoreCase = true)) 200 else 0
                val contextBonus = if (item.word.lowercase() in contextBoostSet) 45 else 0
                item.weight + exactBonus + contextBonus
            }
            .map { it.word }

        // 2. Fuzzy Damerau-Levenshtein auto-correct when word isn't an exact vocabulary word
        val isExactKnownWord = prefixHits.any { it.equals(lower, ignoreCase = true) }
        val fuzzyBest = if (exactTypo == null && !isExactKnownWord && lower.length >= 3) {
            findBestDamerauMatch(lower)
        } else {
            null
        }

        val autoTarget = exactTypo ?: fuzzyBest

        val topThree = buildList {
            if (autoTarget != null) {
                add(applyCase(autoTarget, isCapitalized, lower))
            }
            if (isExactKnownWord) {
                add(token)
            }
            prefixHits.forEach { w ->
                val formatted = applyCase(w, isCapitalized, lower)
                if (none { it.equals(formatted, ignoreCase = false) }) {
                    add(formatted)
                }
            }
            // Keep raw user token as fallback option if not already in top 3
            if (none { it == token }) {
                add(token)
            }
        }.distinct().take(3)

        val autoCommit = if (autoCorrectEnabled && autoTarget != null) {
            applyCase(autoTarget, isCapitalized, lower)
        } else {
            null
        }

        return EnglishResult(candidates = topThree, autoCorrect = autoCommit)
    }

    private fun queryTriePrefix(prefix: String): List<WeightedWord> {
        var node: TrieNode = trieRoot
        for (ch in prefix) {
            node = node.children[ch] ?: return emptyList()
        }
        val results = mutableListOf<WeightedWord>()
        fun dfs(cur: TrieNode) {
            val w = cur.fullWord
            if (w != null) {
                results.add(WeightedWord(w, cur.wordWeight))
            }
            for (child in cur.children.values) {
                dfs(child)
            }
        }
        dfs(node)
        return results
    }

    private fun findBestDamerauMatch(inputLower: String): String? {
        val maxDist = if (inputLower.length <= 4) 1 else 2
        var bestWord: String? = null
        var bestScore = Int.MIN_VALUE

        for (entry in weightedVocabulary) {
            val w = entry.word.lowercase()
            if (kotlin.math.abs(w.length - inputLower.length) > maxDist) continue
            if (w.firstOrNull() != inputLower.firstOrNull() && inputLower.length <= 4) continue
            val dist = damerauLevenshtein(inputLower, w)
            if (dist in 1..maxDist) {
                val score = entry.weight - dist * 50
                if (score > bestScore) {
                    bestScore = score
                    bestWord = entry.word
                }
            }
        }
        return bestWord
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

    private fun applyCase(word: String, capitalizeFirst: Boolean, rawLower: String): String {
        if (word == "I" || word.startsWith("I'") || word == "I don't know") return word
        return if (capitalizeFirst && rawLower != word) {
            word.replaceFirstChar { it.uppercaseChar() }
        } else {
            word
        }
    }
}
