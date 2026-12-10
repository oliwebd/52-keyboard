package com.example.engine

/**
 * Bangladeshi Roman-to-Bangla phonetic normalization and multi-variant generator.
 * Collapses informal spelling variations (missing vowels, missing/extra 'h',
 * v/bh, s/sh/c/ch, z/j, double letters, informal verb endings) into canonical
 * phonetic keys and consonant skeletons for high-recall candidate generation.
 */
object BanglaPhoneticNormalizer {

    /**
     * Produces a canonical phonetic signature preserving syllable structure
     * while collapsing common Bangladeshi Roman spelling variations:
     * e.g. "bhalo" & "valo" -> "valo"
     *      "obostha" & "ovsta" & "obsta" -> "obsta" / "ovsta" -> unified key
     */
    fun phoneticKey(roman: String): String {
        val clean = roman.lowercase().trim().filter { it in 'a'..'z' }
        if (clean.isEmpty()) return ""

        // Step 1: Normalize common multi-char Bangladeshi Roman digraphs before collapsing
        var s = clean
            .replace("chhh", "C")
            .replace("chh", "C")
            .replace("ch", "c")
            .replace("shh", "S")
            .replace("sh", "S")
            .replace("bh", "v")
            .replace("ph", "f")
            .replace("th", "t")
            .replace("dh", "d")
            .replace("kh", "k")
            .replace("gh", "g")
            .replace("jh", "j")
            .replace("ng", "N")
            .replace("ee", "i")
            .replace("ii", "i")
            .replace("oo", "u")
            .replace("uu", "u")
            .replace("aa", "a")
            .replace("ae", "e")
            .replace("ey", "e")
            .replace("ai", "i")
            .replace("oi", "o")
            .replace("ou", "o")

        // Step 2: Collapse consonant/vowel equivalents & doubled letters
        val out = StringBuilder(s.length)
        var prev = '\u0000'
        for (idx in s.indices) {
            val mapped = when (val c = s[idx]) {
                'w' -> 'b'
                'z' -> 'j'
                'q' -> 'k'
                'S', 'c', 'C' -> 's'
                'y' -> if (idx == 0) 'j' else 'i'
                else -> c
            }
            if (mapped != prev) {
                out.append(mapped)
                prev = mapped
            }
        }
        return out.toString()
    }

    /**
     * Consonant skeleton normalizing Bangladeshi phonetic equivalents and stripping
     * medial vowels so vowel-dropped spellings like "tmi", "amr", "kmn", "vlo",
     * "ovsta", "bujci", "korteso" match their canonical dictionary forms.
     */
    fun phoneticSkeleton(roman: String): String {
        val pk = phoneticKey(roman)
        if (pk.isEmpty()) return ""
        val sb = StringBuilder(pk.length)
        for (idx in pk.indices) {
            val ch = pk[idx]
            val isVowel = ch == 'a' || ch == 'e' || ch == 'i' || ch == 'o' || ch == 'u'
            if (!isVowel) {
                sb.append(ch)
            } else if (idx == 0) {
                // Keep a single vowel marker if word starts with a vowel (e.g. ami, obsta, asi)
                sb.append('V')
            }
        }
        return sb.toString()
    }

    /**
     * Raw consonant-only skeleton without initial vowel marker (fallback when initial vowel dropped).
     */
    fun rawConsonantSkeleton(roman: String): String {
        val pk = phoneticKey(roman)
        val sb = StringBuilder(pk.length)
        for (ch in pk) {
            if (ch != 'a' && ch != 'e' && ch != 'i' && ch != 'o' && ch != 'u') {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Similarity score in [0.0, 1.0] between user input and a candidate alias,
     * combining exact match, phonetic-key match, phonetic-skeleton match, and edit proximity.
     */
    fun phoneticSimilarity(inputLower: String, aliasLower: String): Double {
        if (inputLower == aliasLower) return 1.0
        val inKey = phoneticKey(inputLower)
        val alKey = phoneticKey(aliasLower)
        if (inKey == alKey && inKey.isNotEmpty()) return 0.93

        val inSkel = phoneticSkeleton(inputLower)
        val alSkel = phoneticSkeleton(aliasLower)
        if (inSkel == alSkel && inSkel.length >= 2) return 0.84

        val inRaw = rawConsonantSkeleton(inputLower)
        val alRaw = rawConsonantSkeleton(aliasLower)
        if (inRaw == alRaw && inRaw.length >= 3) return 0.76

        return 0.0
    }

    /**
     * Generates up to 4 plausible algorithmic Bangla script variants for novel/OOV words
     * (e.g. "vyalo" -> ["ভ্যালো", "ভালো"], "taka" -> ["টাকা", "তাকা"], "sokal" -> ["সকাল", "শকাল"]).
     */
    fun generateAlgorithmicVariants(roman: String): List<String> {
        if (roman.isBlank()) return emptyList()
        val variants = LinkedHashSet<String>(6)

        val primary = BanglaPhoneticTransliterator.transliterate(roman)
        if (primary.isNotBlank()) variants.add(primary)

        // Variant 1: toggle retroflex T/D on conversational words starting with t/d or medial t/d
        val lower = roman.lowercase()
        if ('t' in lower && 'T' !in roman) {
            variants.add(BanglaPhoneticTransliterator.transliterate(lower.replace('t', 'T')))
        }
        if ('d' in lower && 'D' !in roman) {
            variants.add(BanglaPhoneticTransliterator.transliterate(lower.replace('d', 'D')))
        }
        // Variant 2: s -> sh (শ)
        if (lower.startsWith("s") && !lower.startsWith("sh")) {
            variants.add(BanglaPhoneticTransliterator.transliterate("sh" + lower.substring(1)))
        }
        // Variant 3: trailing 'o' -> 'ো' kar instead of inherent vowel when ending with consonant+o
        if (lower.length >= 3 && lower.endsWith("o") && !lower.endsWith("oo")) {
            variants.add(BanglaPhoneticTransliterator.transliterate(lower.dropLast(1) + "O"))
        }
        // Variant 4: trailing 'e' -> 'ে' vs 'য়'
        if (lower.endsWith("oy") || lower.endsWith("ay")) {
            variants.add(BanglaPhoneticTransliterator.transliterate(lower.dropLast(1) + "i"))
        }
        // Variant 5: 'v' -> 'ব' / 'bh'
        if ('v' in lower) {
            variants.add(BanglaPhoneticTransliterator.transliterate(lower.replace('v', 'b')))
        }

        return variants.filter { it.isNotBlank() }.take(5)
    }
}
