package com.example.engine

import kotlin.math.abs

data class SpellCandidate(
    val word: String,
    val editDistance: Int,
    val frequency: Int,
    val score: Double,
)

/**
 * Pure-Kotlin SymSpell (Symmetric Delete Spelling Correction) index with
 * bounded Damerau-Levenshtein verification and QWERTY key-proximity scoring.
 */
class SymSpellIndex(
    entries: List<Pair<String, Int>>,
    private val maxEditDistance: Int = 2,
    private val maxKeyPrefixLength: Int = 14,
) {
    private data class DictEntry(val canonical: String, val lower: String, val freq: Int)

    private val dictionary: MutableMap<String, DictEntry> = HashMap(entries.size * 2)
    private val deletes: MutableMap<String, MutableList<String>> = HashMap(entries.size * 16)

    init {
        for ((word, weight) in entries) {
            val lower = word.lowercase()
            if (lower.isEmpty()) continue
            val existing = dictionary[lower]
            if (existing == null || weight > existing.freq) {
                dictionary[lower] = DictEntry(canonical = word, lower = lower, freq = weight)
            }
        }
        for (entry in dictionary.values) {
            if (entry.lower.length < 2) continue
            val keyBase = if (entry.lower.length > maxKeyPrefixLength) {
                entry.lower.substring(0, maxKeyPrefixLength)
            } else {
                entry.lower
            }
            val editSet = HashSet<String>(32)
            val maxDictDel = if (entry.lower.length <= 3) 1 else maxEditDistance
            generateDeletes(keyBase, 0, maxDictDel, editSet)
            for (del in editSet) {
                deletes.getOrPut(del) { ArrayList(2) }.add(entry.lower)
            }
        }
    }

    fun containsExact(wordLower: String): Boolean = dictionary.containsKey(wordLower)

    fun canonicalFor(wordLower: String): String? = dictionary[wordLower]?.canonical

    fun frequencyFor(wordLower: String): Int = dictionary[wordLower]?.freq ?: 0

    fun lookup(
        inputLower: String,
        maxSuggestions: Int = 5,
        personalWords: Map<String, Int> = emptyMap(),
        contextBoosts: Map<String, Double> = emptyMap(),
    ): List<SpellCandidate> {
        if (inputLower.length < 2) return emptyList()

        val maxDist = if (inputLower.length <= 4) 1 else maxEditDistance
        val seen = HashSet<String>(64)
        val candidates = ArrayList<SpellCandidate>(16)

        val inputKey = if (inputLower.length > maxKeyPrefixLength) {
            inputLower.substring(0, maxKeyPrefixLength)
        } else {
            inputLower
        }

        // 1. Direct lookup if input itself is a delete-key of a dictionary word (handles missing letters)
        evaluateBucket(deletes[inputKey], inputLower, maxDist, seen, candidates, personalWords, contextBoosts)

        // 2. Symmetric deletes of the input (handles extra letters, substitutions, transpositions)
        val inputDeletes = HashSet<String>(48)
        generateDeletes(inputKey, 0, maxDist, inputDeletes)
        for (del in inputDeletes) {
            // Exact match when input had extra letter(s)
            if (dictionary.containsKey(del) && seen.add(del)) {
                scoreCandidate(dictionary.getValue(del), inputLower, maxDist, personalWords, contextBoosts)?.let {
                    candidates.add(it)
                }
            }
            evaluateBucket(deletes[del], inputLower, maxDist, seen, candidates, personalWords, contextBoosts)
        }

        // 3. Also check personal words directly (typically small, < 500 entries)
        if (personalWords.isNotEmpty()) {
            for ((pLower, pFreq) in personalWords) {
                if (abs(pLower.length - inputLower.length) > maxDist) continue
                if (!seen.add(pLower)) continue
                val dist = damerauLevenshtein(inputLower, pLower, maxDist)
                if (dist in 1..maxDist) {
                    val s = computeScore(
                        inputLower = inputLower,
                        candidateLower = pLower,
                        dist = dist,
                        baseFreq = 72 + (pFreq.coerceAtMost(20)),
                        personalFreq = pFreq,
                        contextBoost = contextBoosts[pLower] ?: 0.0,
                    )
                    candidates.add(SpellCandidate(pLower, dist, 72 + pFreq, s))
                }
            }
        }

        return candidates
            .sortedByDescending { it.score }
            .take(maxSuggestions)
    }

    private fun evaluateBucket(
        bucket: List<String>?,
        inputLower: String,
        maxDist: Int,
        seen: HashSet<String>,
        out: ArrayList<SpellCandidate>,
        personalWords: Map<String, Int>,
        contextBoosts: Map<String, Double>,
    ) {
        if (bucket == null) return
        for (dictLower in bucket) {
            if (!seen.add(dictLower)) continue
            if (dictLower == inputLower) continue
            if (abs(dictLower.length - inputLower.length) > maxDist) continue
            val entry = dictionary[dictLower] ?: continue
            scoreCandidate(entry, inputLower, maxDist, personalWords, contextBoosts)?.let {
                out.add(it)
            }
        }
    }

    private fun scoreCandidate(
        entry: DictEntry,
        inputLower: String,
        maxDist: Int,
        personalWords: Map<String, Int>,
        contextBoosts: Map<String, Double>,
    ): SpellCandidate? {
        val dist = damerauLevenshtein(inputLower, entry.lower, maxDist)
        if (dist !in 1..maxDist) return null
        val personalFreq = personalWords[entry.lower] ?: 0
        val ctxBoost = contextBoosts[entry.lower] ?: 0.0
        val score = computeScore(
            inputLower = inputLower,
            candidateLower = entry.lower,
            dist = dist,
            baseFreq = entry.freq,
            personalFreq = personalFreq,
            contextBoost = ctxBoost,
        )
        return SpellCandidate(
            word = entry.canonical,
            editDistance = dist,
            frequency = entry.freq,
            score = score,
        )
    }

    private fun computeScore(
        inputLower: String,
        candidateLower: String,
        dist: Int,
        baseFreq: Int,
        personalFreq: Int,
        contextBoost: Double,
    ): Double {
        // Weighted edit penalty incorporating QWERTY adjacency & common English spelling errors
        val weightedEdit = weightedEditPenalty(inputLower, candidateLower, dist)
        val firstCharBonus = if (inputLower.firstOrNull() == candidateLower.firstOrNull()) 14.0 else 0.0
        val lastCharBonus = if (inputLower.lastOrNull() == candidateLower.lastOrNull()) 5.0 else 0.0
        val lengthSimilarityBonus = (8.0 - abs(inputLower.length - candidateLower.length) * 4.0).coerceAtLeast(0.0)
        val personalBonus = (personalFreq * 3.5).coerceAtMost(28.0)

        return baseFreq.toDouble() +
            firstCharBonus +
            lastCharBonus +
            lengthSimilarityBonus +
            personalBonus +
            contextBoost -
            weightedEdit * 34.0
    }

    private fun weightedEditPenalty(input: String, target: String, rawDist: Int): Double {
        if (rawDist != 1) {
            // Double-letter / unstressed vowel patterns in length 6+ words (e.g. tommorow, accomodate)
            var discount = 0.0
            if (hasCollapsedDoubleDifference(input, target)) discount += 0.55
            if (hasVowelSwapDifference(input, target)) discount += 0.25
            return (rawDist.toDouble() - discount).coerceAtLeast(0.75)
        }
        // Single-edit collapsed double letter (e.g. realy -> really, carefull -> careful, untill -> until)
        if (hasCollapsedDoubleDifference(input, target)) return 0.42
        // Check single substitution / transposition
        if (input.length == target.length) {
            var diffIdx = -1
            var diffCount = 0
            for (i in input.indices) {
                if (input[i] != target[i]) {
                    diffCount++
                    if (diffIdx == -1) diffIdx = i
                }
            }
            if (diffCount == 1 && diffIdx >= 0) {
                val a = input[diffIdx]
                val b = target[diffIdx]
                if (areAdjacentKeys(a, b)) return 0.62
                if (isVowel(a) && isVowel(b)) return 0.68
            } else if (diffCount == 2 && diffIdx >= 0 && diffIdx + 1 < input.length &&
                input[diffIdx] == target[diffIdx + 1] && input[diffIdx + 1] == target[diffIdx]
            ) {
                // Transposition (e.g. recieve -> receive, teh -> the)
                return 0.52
            }
        }
        // Trailing extra 'e' or missing 's' on base verb (e.g. develope -> develop)
        if (input.length == target.length + 1 && input.endsWith("e") && input.dropLast(1) == target) {
            return 0.65
        }
        return 0.90
    }

    private fun hasCollapsedDoubleDifference(a: String, b: String): Boolean =
        collapseDoubles(a) == collapseDoubles(b)

    private fun collapseDoubles(s: String): String {
        if (s.length < 2) return s
        val sb = StringBuilder(s.length)
        var prev = '\u0000'
        for (ch in s) {
            if (ch != prev) {
                sb.append(ch)
                prev = ch
            }
        }
        return sb.toString()
    }

    private fun hasVowelSwapDifference(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var nonVowelDiff = 0
        for (i in a.indices) {
            if (a[i] != b[i] && (!isVowel(a[i]) || !isVowel(b[i]))) {
                nonVowelDiff++
            }
        }
        return nonVowelDiff == 0
    }

    private fun isVowel(ch: Char): Boolean = ch == 'a' || ch == 'e' || ch == 'i' || ch == 'o' || ch == 'u'

    private fun generateDeletes(
        word: String,
        editDistance: Int,
        maxDistance: Int,
        out: HashSet<String>,
    ) {
        val nextDist = editDistance + 1
        if (nextDist > maxDistance || word.length <= 1) return
        for (i in word.indices) {
            val del = word.removeRange(i, i + 1)
            if (out.add(del) && nextDist < maxDistance && del.length > 1) {
                generateDeletes(del, nextDist, maxDistance, out)
            }
        }
    }

    /**
     * Optimal String Alignment / Restricted Damerau-Levenshtein distance with early exit threshold.
     */
    fun damerauLevenshtein(a: String, b: String, maxAllowed: Int): Int {
        val m = a.length
        val n = b.length
        if (abs(m - n) > maxAllowed) return maxAllowed + 1
        if (a == b) return 0

        var prevPrev = IntArray(n + 1)
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)

        for (i in 1..m) {
            curr[0] = i
            var rowMin = curr[0]
            val ai = a[i - 1]
            for (j in 1..n) {
                val bj = b[j - 1]
                val cost = if (ai == bj) 0 else 1
                var best = minOf(
                    prev[j] + 1,
                    curr[j - 1] + 1,
                    prev[j - 1] + cost,
                )
                if (i > 1 && j > 1 && ai == b[j - 2] && a[i - 2] == bj) {
                    val trans = prevPrev[j - 2] + 1
                    if (trans < best) best = trans
                }
                curr[j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > maxAllowed) return maxAllowed + 1
            val tmp = prevPrev
            prevPrev = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }

    private companion object {
        val qwertyNeighbors: Map<Char, String> = mapOf(
            'q' to "wa",
            'w' to "qesa",
            'e' to "wrsd",
            'r' to "etdf",
            't' to "ryfg",
            'y' to "tugh",
            'u' to "yihj",
            'i' to "uojk",
            'o' to "ipkl",
            'p' to "ol",
            'a' to "qwsz",
            's' to "awedxz",
            'd' to "serfcx",
            'f' to "drtgvc",
            'g' to "ftyhbv",
            'h' to "gyujnb",
            'j' to "huikmn",
            'k' to "jiolm",
            'l' to "kop",
            'z' to "asx",
            'x' to "zsdc",
            'c' to "xdfv",
            'v' to "cfgb",
            'b' to "vghn",
            'n' to "bhjm",
            'm' to "njk",
        )

        fun areAdjacentKeys(a: Char, b: Char): Boolean {
            return qwertyNeighbors[a]?.indexOf(b)?.let { it >= 0 } == true
        }
    }
}
