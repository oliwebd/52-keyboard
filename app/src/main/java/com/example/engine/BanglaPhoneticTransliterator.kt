package com.example.engine

/**
 * High-speed Avro-compatible Bangla Phonetic transliterator.
 * Converts Roman/English keystrokes into Unicode Bengali script in real time,
 * supporting vowels, vowel signs (kars), consonants, conjuncts (juktakkhor),
 * hasanta, chandrabindu, digits, and dari (।).
 */
object BanglaPhoneticTransliterator {

    private data class Pattern(
        val key: String,
        val output: String,
        val isVowel: Boolean = false,
        val kar: String = "",
        val isModifier: Boolean = false,
    )

    // Ordered from longest match to shortest match for deterministic greedy matching.
    private val patterns: List<Pattern> = listOf(
        // 4-char patterns
        Pattern("chhh", "ছ"),
        // 3-char patterns
        Pattern("rri", "ঋ", isVowel = true, kar = "ৃ"),
        Pattern("chh", "ছ"),
        Pattern("ksh", "ক্ষ"),
        Pattern("kkh", "ক্ষ"),
        Pattern("ngg", "ঙ্গ"),
        Pattern("ngk", "ঙ্ক"),
        Pattern("jNG", "জ্ঞ"),
        Pattern("Ngg", "ঙ্গ"),
        Pattern("Shh", "ষ"),
        Pattern("shh", "শ"),
        // 2-char vowels & diphthongs
        Pattern("aa", "আ", isVowel = true, kar = "া"),
        Pattern("ee", "ঈ", isVowel = true, kar = "ী"),
        Pattern("ii", "ঈ", isVowel = true, kar = "ী"),
        Pattern("oo", "উ", isVowel = true, kar = "ু"),
        Pattern("uu", "ঊ", isVowel = true, kar = "ূ"),
        Pattern("oi", "ঐ", isVowel = true, kar = "ৈ"),
        Pattern("ou", "ঔ", isVowel = true, kar = "ৌ"),
        Pattern("ri", "ঋ", isVowel = true, kar = "ৃ"),
        // 2-char consonants & special
        Pattern("kh", "খ"),
        Pattern("gh", "ঘ"),
        Pattern("Ng", "ঙ"),
        Pattern("ng", "ং", isModifier = true),
        Pattern("ch", "চ"),
        Pattern("jh", "ঝ"),
        Pattern("NG", "ঞ"),
        Pattern("Th", "ঠ"),
        Pattern("Dh", "ঢ"),
        Pattern("th", "থ"),
        Pattern("dh", "ধ"),
        Pattern("ph", "ফ"),
        Pattern("bh", "ভ"),
        Pattern("sh", "শ"),
        Pattern("Sh", "ষ"),
        Pattern("Rh", "ঢ়"),
        Pattern("t`", "ৎ", isModifier = true),
        Pattern(",,", "্", isModifier = true),
        // 1-char vowels
        Pattern("A", "আ", isVowel = true, kar = "া"),
        Pattern("a", "আ", isVowel = true, kar = "া"),
        Pattern("I", "ঈ", isVowel = true, kar = "ী"),
        Pattern("i", "ই", isVowel = true, kar = "ি"),
        Pattern("U", "ঊ", isVowel = true, kar = "ূ"),
        Pattern("u", "উ", isVowel = true, kar = "ু"),
        Pattern("E", "এ", isVowel = true, kar = "ে"),
        Pattern("e", "এ", isVowel = true, kar = "ে"),
        Pattern("O", "ও", isVowel = true, kar = "ো"),
        Pattern("o", "অ", isVowel = true, kar = ""),
        // 1-char consonants
        Pattern("k", "ক"),
        Pattern("K", "ক"),
        Pattern("g", "গ"),
        Pattern("G", "গ"),
        Pattern("c", "চ"),
        Pattern("C", "চ"),
        Pattern("j", "জ"),
        Pattern("J", "জ"),
        Pattern("T", "ট"),
        Pattern("D", "ড"),
        Pattern("N", "ণ"),
        Pattern("t", "ত"),
        Pattern("d", "দ"),
        Pattern("n", "ন"),
        Pattern("p", "প"),
        Pattern("P", "প"),
        Pattern("f", "ফ"),
        Pattern("F", "ফ"),
        Pattern("b", "ব"),
        Pattern("B", "ব"),
        Pattern("v", "ভ"),
        Pattern("V", "ভ"),
        Pattern("m", "ম"),
        Pattern("M", "ম"),
        Pattern("z", "য"),
        Pattern("Z", "্য", isModifier = true),
        Pattern("r", "র"),
        Pattern("R", "ড়"),
        Pattern("l", "ল"),
        Pattern("L", "ল"),
        Pattern("S", "শ"),
        Pattern("s", "স"),
        Pattern("h", "হ"),
        Pattern("H", "হ"),
        Pattern("y", "য়"),
        Pattern("Y", "য়"),
        Pattern("w", "ব"),
        Pattern("W", "ও", isVowel = true, kar = "ো"),
        Pattern("q", "ক"),
        Pattern("Q", "ক"),
        Pattern("x", "ক্স"),
        Pattern("X", "ক্ষ"),
        // Modifiers & symbols
        Pattern("^", "ঁ", isModifier = true),
        Pattern(":", "ঃ", isModifier = true),
        Pattern(".", "।", isModifier = true),
    ).sortedByDescending { it.key.length }

    private val banglaDigits = mapOf(
        '0' to '০', '1' to '১', '2' to '২', '3' to '৩', '4' to '৪',
        '5' to '৫', '6' to '৬', '7' to '৭', '8' to '৮', '9' to '৯',
    )

    private val patternMap = patterns.associateBy { it.key }
    private val maxPatternLen = patterns.maxOf { it.key.length }

    /**
     * Transliterates an input Roman string into Unicode Bangla.
     */
    fun transliterate(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length * 2)
        var i = 0
        var prevWasConsonant = false
        var prevRawKey = ""

        while (i < input.length) {
            val ch = input[i]

            // Handle digits directly
            banglaDigits[ch]?.let { digit ->
                sb.append(digit)
                prevWasConsonant = false
                prevRawKey = ""
                i++
                continue
            }

            // Whitespace or non-mapped punctuation resets syllable state
            if (ch.isWhitespace()) {
                sb.append(ch)
                prevWasConsonant = false
                prevRawKey = ""
                i++
                continue
            }

            var matched: Pattern? = null
            val remaining = input.length - i
            val tryMax = minOf(maxPatternLen, remaining)
            for (len in tryMax downTo 1) {
                val sub = input.substring(i, i + len)
                val p = patternMap[sub]
                if (p != null) {
                    matched = p
                    break
                }
            }

            if (matched == null) {
                sb.append(ch)
                prevWasConsonant = false
                prevRawKey = ""
                i++
                continue
            }

            when {
                matched.isVowel -> {
                    if (prevWasConsonant) {
                        // Attach kar; 'o' has empty kar (inherent vowel), unless preceded by 'o' already
                        sb.append(matched.kar)
                    } else {
                        sb.append(matched.output)
                    }
                    prevWasConsonant = false
                }
                matched.isModifier -> {
                    if (matched.key == "Z" && prevWasConsonant) {
                        sb.append("্য")
                    } else if (matched.key == "ng" && prevWasConsonant) {
                        sb.append("ং")
                    } else {
                        sb.append(matched.output)
                    }
                    prevWasConsonant = false
                }
                else -> {
                    // Consonant
                    if (prevWasConsonant) {
                        when {
                            // 'y' after consonant becomes য-ফলা (্য) in words like 'nyay', 'dhyan', 'khyati'
                            matched.key == "y" || matched.key == "Y" -> {
                                sb.append("্য")
                                prevWasConsonant = true
                            }
                            // 'w' after consonant becomes ব-ফলা (্ব) in words like 'swadhin', 'biswas'
                            matched.key == "w" -> {
                                sb.append("্ব")
                                prevWasConsonant = true
                            }
                            // 'r' before another consonant is রেফ (র্) automatically via hasanta
                            // 'r' after consonant becomes র-ফলা (্র) automatically via hasanta + র
                            // Avoid double hasanta if previous char already ended with hasanta or modifier
                            prevRawKey == "ng" || prevRawKey == "t`" -> {
                                sb.append(matched.output)
                                prevWasConsonant = true
                            }
                            else -> {
                                sb.append('্')
                                sb.append(matched.output)
                                prevWasConsonant = true
                            }
                        }
                    } else {
                        sb.append(matched.output)
                        prevWasConsonant = true
                    }
                }
            }

            prevRawKey = matched.key
            i += matched.key.length
        }

        return sb.toString()
    }
}
