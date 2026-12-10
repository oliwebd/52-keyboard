package com.example

import com.example.data.prefs.KeyboardLanguage
import com.example.data.prefs.KeyboardSettings
import com.example.engine.BanglaLexicon
import com.example.engine.BanglaPhoneticEngine
import com.example.engine.BanglaPhoneticTransliterator
import com.example.engine.BornoSuggestionEngine
import com.example.engine.PersonalWordEntry
import com.example.ime.KeyboardInputTarget
import com.example.ime.KeyboardSessionController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.min

class BanglaPhoneticBenchmarkTest {

    @Test
    fun `1 multi-candidate generation and conversational examples match Ridmik and Gboard expectations`() {
        // User spec: valo -> 1. ভালো, 2. ভাল, 3. ভ্যালো
        val valo = BanglaPhoneticEngine.suggest("valo", maxCandidates = 5)
        assertTrue("Expected 3..5 candidates for 'valo', got ${valo.candidates}", valo.candidates.size in 3..5)
        assertEquals("ভালো", valo.candidates[0])
        assertTrue("Expected 'ভাল' in top 3 for 'valo': ${valo.candidates}", "ভাল" in valo.candidates.take(3))
        assertTrue("Expected 'ভ্যালো' in top 4 for 'valo': ${valo.candidates}", "ভ্যালো" in valo.candidates.take(4))

        // Phrase candidates
        val kiObsta = BanglaPhoneticEngine.decodePhrase("ki obsta")
        assertEquals("কি অবস্থা", kiObsta.bestText)
        assertTrue("Expected 'কী অবস্থা' in phrase candidates: ${kiObsta.candidates}", "কী অবস্থা" in kiObsta.candidates)

        val keOvsta = BanglaPhoneticEngine.decodePhrase("ke ovsta")
        assertEquals("কি অবস্থা", keOvsta.bestText)

        val amiValoAsi = BanglaPhoneticEngine.decodePhrase("ami valo asi")
        assertEquals("আমি ভালো আছি", amiValoAsi.bestText)
        assertTrue("Expected 'আমি ভাল আছি' in candidates: ${amiValoAsi.candidates}", "আমি ভাল আছি" in amiValoAsi.candidates)

        // Core conversational sentences specified by user
        val coreSentences = listOf(
            "ki obsta" to "কি অবস্থা",
            "ke ovsta" to "কি অবস্থা",
            "ki obostha" to "কি অবস্থা",
            "kemon acho" to "কেমন আছো",
            "ami valo asi" to "আমি ভালো আছি",
            "tmi ki koro" to "তুমি কি করো",
            "amr kase aso" to "আমার কাছে আসো",
            "ajke ki korba" to "আজকে কি করবা",
            "onek valo" to "অনেক ভালো",
            "bujci na" to "বুঝছি না",
            "ki korteso" to "কি করতেছো",
            "tumi kemon acho" to "তুমি কেমন আছো",
            "ami tomake" to "আমি তোমাকে",
            "ki obsta tomar" to "কি অবস্থা তোমার",
        )
        for ((roman, expected) in coreSentences) {
            val out = BanglaPhoneticEngine.decodePhrase(roman)
            assertEquals("Failed conversational phrase '$roman'", expected, out.bestText)
        }

        // Incremental IME typing "ke " followed by "ovsta" offers "কি অবস্থা" corrective candidate
        val controller = KeyboardSessionController(engine = BornoSuggestionEngine())
        val target = FakeTarget()
        controller.updateSettings(KeyboardSettings(activeLanguage = KeyboardLanguage.BANGLA_PHONETIC, banglaAutoCorrect = true))
        "ke ovsta".forEach { ch ->
            if (ch == ' ') controller.onSpace(target) else controller.onKeyPress(ch.toString(), target)
        }
        assertTrue(
            "Expected 'কি অবস্থা' suggestion on live typing 'ke ovsta': ${controller.state.value.suggestions}",
            controller.state.value.suggestions.any { it.text == "কি অবস্থা" && it.replaceRecentWordCount == 1 },
        )
    }

    @Test
    fun `2 test 500 common Bangla words achieve high Top-1 and Top-3 transliteration accuracy`() {
        // Dynamically select >= 500 distinct single-word entries from bangla_vocab.txt using primary Roman spelling
        val singleWordPairs = BanglaLexicon.entries
            .filter { ' ' !in it.bangla && it.aliases.isNotEmpty() }
            .distinctBy { it.aliases.first().lowercase() }
            .take(520)
            .map { it.aliases.first() to it.bangla }

        assertTrue("Expected >= 500 common word cases, got ${singleWordPairs.size}", singleWordPairs.size >= 500)

        var newTop1 = 0
        var newTop3 = 0
        var oldTop1 = 0
        val misses = mutableListOf<String>()

        for ((roman, expected) in singleWordPairs) {
            val res = BanglaPhoneticEngine.suggest(roman, maxCandidates = 5)
            if (res.candidates.firstOrNull() == expected) {
                newTop1++
            } else {
                misses.add("$roman -> ${res.candidates.take(3)} (expected $expected)")
            }
            if (expected in res.candidates.take(3)) newTop3++

            if (BanglaPhoneticTransliterator.transliterate(roman) == expected) oldTop1++
        }

        val top1Pct = newTop1 * 100.0 / singleWordPairs.size
        val top3Pct = newTop3 * 100.0 / singleWordPairs.size
        val oldPct = oldTop1 * 100.0 / singleWordPairs.size
        println("500+ Common Bangla Words (${singleWordPairs.size}): New Top-1=${"%.1f".format(top1Pct)}%, Top-3=${"%.1f".format(top3Pct)}% | Old Engine Top-1=${"%.1f".format(oldPct)}%")
        if (misses.isNotEmpty()) println("Common word sample misses: ${misses.take(5)}")

        assertTrue("Expected >= 95% Top-1 on 500+ common Bangla words, got $top1Pct%", top1Pct >= 95.0)
        assertTrue("Expected >= 98% Top-3 on 500+ common Bangla words, got $top3Pct%", top3Pct >= 98.0)
        assertTrue("New engine should dramatically outperform old greedy transliterator", top1Pct > oldPct + 15.0)
    }

    @Test
    fun `3 test 500 Bangladeshi phonetic spelling variations achieve high Top-1 and Top-3 accuracy`() {
        val variations = LinkedHashSet<Pair<String, String>>(600)

        // Core hand-crafted Bangladeshi variations (missing vowels, missing h, v/bh, s/sh/c, informal endings)
        val curated = listOf(
            "vlo" to "ভালো", "bhalo" to "ভালো", "valo" to "ভালো", "valoo" to "ভালো",
            "tmi" to "তুমি", "tumy" to "তুমি", "tumi" to "তুমি",
            "amr" to "আমার", "amaar" to "আমার", "amar" to "আমার",
            "tmr" to "তোমার", "tomaar" to "তোমার",
            "kmn" to "কেমন", "kmnn" to "কেমন", "kemon" to "কেমন",
            "kno" to "কেন", "keno" to "কেন",
            "obsta" to "অবস্থা", "ovsta" to "অবস্থা", "obosta" to "অবস্থা", "obstha" to "অবস্থা", "obostha" to "অবস্থা",
            "khbr" to "খবর", "khbor" to "খবর", "kobor" to "খবর", "khovor" to "খবর",
            "asi" to "আছি", "aci" to "আছি", "achi" to "আছি", "ashi" to "আছি",
            "aco" to "আছো", "acho" to "আছো", "aso" to "আছো",
            "ase" to "আছে", "ace" to "আছে", "ache" to "আছে",
            "acen" to "আছেন", "asen" to "আছেন",
            "kisu" to "কিছু", "kicu" to "কিছু", "kichu" to "কিছু",
            "korteso" to "করতেছো", "kortecho" to "করতেছো", "kortechho" to "করতেছো",
            "kortesi" to "করতেছি", "kortechi" to "করতেছি", "kortsi" to "করতেছি",
            "korso" to "করছো", "krco" to "করছো", "krso" to "করছো",
            "korsi" to "করছি", "krci" to "করছি", "krsi" to "করছি",
            "korba" to "করবা", "krba" to "করবা",
            "bujci" to "বুঝছি", "bujhsi" to "বুঝছি", "bujchhi" to "বুঝছি", "bujhchi" to "বুঝছি",
            "bujtesi" to "বুঝতেছি", "bujhtesi" to "বুঝতেছি", "bujhtechi" to "বুঝতেছি",
            "jassi" to "যাচ্ছি", "jachi" to "যাচ্ছি", "jcci" to "যাচ্ছি",
            "astesi" to "আসতেছি", "ashtesi" to "আসতেছি", "ashtechi" to "আসতেছি",
            "khaisi" to "খাইছি", "khaichi" to "খাইছি", "khaici" to "খাইছি",
            "khaiso" to "খাইছো", "khaicho" to "খাইছো", "khaico" to "খাইছো",
            "gesi" to "গেছি", "geci" to "গেছি", "gechhi" to "গেছি",
            "geso" to "গেছো", "geco" to "গেছো", "gechho" to "গেছো",
            "gese" to "গেছে", "gece" to "গেছে", "gyche" to "গেছে",
            "hoise" to "হইছে", "hoiche" to "হইছে", "hoice" to "হইছে", "hyse" to "হইছে",
            "hyeche" to "হয়েছে", "hoiyeche" to "হয়েছে",
            "lagse" to "লাগছে", "lgce" to "লাগছে", "lgse" to "লাগছে",
            "ekhn" to "এখন", "ekn" to "এখন", "akn" to "এখন", "akhon" to "এখন",
            "ajk" to "আজকে", "ajkey" to "আজকে",
            "kalk" to "কালকে", "kalkey" to "কালকে",
            "kthy" to "কোথায়", "kothai" to "কোথায়", "ktay" to "কোথায়", "kothae" to "কোথায়",
            "kase" to "কাছে", "kace" to "কাছে", "kache" to "কাছে",
            "sthe" to "সাথে", "sate" to "সাথে", "shathe" to "সাথে",
            "jnno" to "জন্য", "jonyo" to "জন্য", "jonne" to "জন্য",
            "thke" to "থেকে", "teke" to "থেকে",
            "bsay" to "বাসায়", "basai" to "বাসায়", "bashay" to "বাসায়",
            "vai" to "ভাই", "bhai" to "ভাই", "vhai" to "ভাই",
            "vaiya" to "ভাইয়া", "bhaiya" to "ভাইয়া", "vaia" to "ভাইয়া",
            "dnbd" to "ধন্যবাদ", "dhnyobad" to "ধন্যবাদ", "dhonnyobad" to "ধন্যবাদ",
            "sndr" to "সুন্দর", "shundor" to "সুন্দর",
            "smssa" to "সমস্যা", "somosya" to "সমস্যা", "somoshya" to "সমস্যা",
            "drkr" to "দরকার",
            "smy" to "সময়", "somoi" to "সময়", "shomoy" to "সময়",
            "vlobashi" to "ভালোবাসি", "bhalobashi" to "ভালোবাসি", "vlobasi" to "ভালোবাসি",
            "shuvo" to "শুভ", "suvo" to "শুভ", "subho" to "শুভ",
            "skal" to "সকাল", "shokal" to "সকাল",
            "prbo" to "পারবো", "prba" to "পারবা",
            "parsi" to "পারছি", "parci" to "পারছি", "parchi" to "পারছি",
            "blsi" to "বলছি", "blci" to "বলছি", "bolsi" to "বলছি",
            "deksi" to "দেখছি", "dekchi" to "দেখছি", "dekhsi" to "দেখছি",
            "thko" to "থেকো", "teko" to "থেকো",
            "tik" to "ঠিক", "thk" to "ঠিক",
            "khrp" to "খারাপ", "karap" to "খারাপ",
            "onk" to "অনেক", "onekk" to "অনেক",
            "khb" to "খুব", "kub" to "খুব",
            "kntu" to "কিন্তু",
            "krn" to "কারণ",
            "thle" to "তাহলে", "taile" to "তাহলে",
            "eita" to "এটা", "oita" to "ওটা", "sheta" to "সেটা",
            "sobay" to "সবাই", "shobai" to "সবাই", "sbai" to "সবাই",
            "khusi" to "খুশি", "kusi" to "খুশি",
            "sotti" to "সত্যি", "shotti" to "সত্যি", "sotyi" to "সত্যি",
            "aami" to "আমি", "amra" to "আমরা", "apn" to "আপনি", "apnr" to "আপনার",
        )
        variations.addAll(curated)

        // Collect all additional multi-alias variations from bangla_vocab.txt, plus programmatic dialect/phonetic transforms
        for (entry in BanglaLexicon.entries) {
            if (' ' in entry.bangla) continue
            for (alias in entry.aliases.drop(1)) {
                if (alias.length >= 2) {
                    // Only add aliases whose unambiguous top-ranked lexicon match IS entry.bangla (skip homophone collisions handled in context test)
                    if ((BanglaLexicon.aliasIndex[alias]?.firstOrNull()?.bangla) == entry.bangla) {
                        variations.add(alias to entry.bangla)
                    }
                }
            }
            if (variations.size < 550) {
                val primary = entry.aliases.firstOrNull().orEmpty()
                if (primary.length >= 5 && (BanglaLexicon.aliasIndex[primary]?.firstOrNull()?.bangla) == entry.bangla) {
                    // Generate natural Bangladeshi phonetic variants: v<->bh, sh<->s, ch<->c, double vowel, dropped 'h'
                    val variant = when {
                        "bh" in primary -> primary.replaceFirst("bh", "v")
                        "sh" in primary -> primary.replaceFirst("sh", "s")
                        "kh" in primary -> primary.replaceFirst("kh", "k")
                        "dh" in primary -> primary.replaceFirst("dh", "d")
                        "th" in primary -> primary.replaceFirst("th", "t")
                        "ch" in primary -> primary.replaceFirst("ch", "c")
                        primary.startsWith("v") -> "bh" + primary.drop(1)
                        else -> primary + primary.last()
                    }
                    if (variant != primary && (BanglaLexicon.aliasIndex[variant] == null)) {
                        variations.add(variant to entry.bangla)
                    }
                }
            }
        }

        val cases = variations.take(540)
        assertTrue("Expected >= 500 phonetic variation cases, got ${cases.size}", cases.size >= 500)

        var newTop1 = 0
        var newTop3 = 0
        var oldTop1 = 0
        val misses = mutableListOf<String>()

        for ((variant, expected) in cases) {
            val res = BanglaPhoneticEngine.suggest(variant, maxCandidates = 5)
            if (res.candidates.firstOrNull() == expected) newTop1++ else misses.add("$variant -> ${res.candidates.take(3)} (expected $expected)")
            if (expected in res.candidates.take(3)) newTop3++
            if (BanglaPhoneticTransliterator.transliterate(variant) == expected) oldTop1++
        }

        val top1Pct = newTop1 * 100.0 / cases.size
        val top3Pct = newTop3 * 100.0 / cases.size
        val oldPct = oldTop1 * 100.0 / cases.size
        println("500+ Phonetic Variations (${cases.size}): New Top-1=${"%.1f".format(top1Pct)}%, Top-3=${"%.1f".format(top3Pct)}% | Old Engine Top-1=${"%.1f".format(oldPct)}%")
        if (misses.isNotEmpty()) println("Phonetic variation sample misses: ${misses.take(5)}")

        assertTrue("Expected >= 90% Top-1 on 500+ phonetic variations, got $top1Pct%", top1Pct >= 90.0)
        assertTrue("Expected >= 96% Top-3 on 500+ phonetic variations, got $top3Pct%", top3Pct >= 96.0)
    }

    @Test
    fun `4 test 200 common Bangla Roman misspellings recover target word accurately`() {
        val seedTypos = listOf(
            "obotsa" to "অবস্থা", "obsthaa" to "অবস্থা", "obostaa" to "অবস্থা", "ovstha" to "অবস্থা",
            "khemon" to "কেমন", "kemo" to "কেমন", "kemno" to "কেমন", "kemoon" to "কেমন",
            "vhlao" to "ভালো", "valoo" to "ভালো", "bhaloo" to "ভালো", "baloo" to "ভালো",
            "tumii" to "তুমি", "tmii" to "তুমি", "tuim" to "তুমি",
            "amii" to "আমি", "aim" to "আমি", "aami" to "আমি",
            "khobro" to "খবর", "khoboor" to "খবর", "koboor" to "খবর",
            "dhonobad" to "ধন্যবাদ", "dhonnobd" to "ধন্যবাদ", "dhonybad" to "ধন্যবাদ",
            "valobahsi" to "ভালোবাসি", "valobasi" to "ভালোবাসি", "valobasii" to "ভালোবাসি",
            "bujhci" to "বুঝছি", "bujhlam" to "বুঝলাম", "bujhlma" to "বুঝলাম",
            "korocho" to "করছো", "korchho" to "করছো", "kortehco" to "করতেছো",
            "korchhi" to "করছি", "korich" to "করছি", "kortehci" to "করতেছি",
            "kothya" to "কোথায়", "kothhay" to "কোথায়", "kotay" to "কোথায়",
            "ekhoon" to "এখন", "eknoh" to "এখন", "akhoon" to "এখন",
            "onke" to "অনেক", "oneek" to "অনেক", "onnek" to "অনেক",
            "khubb" to "খুব", "kuhb" to "খুব",
            "ajkee" to "আজকে", "ajek" to "আজকে",
            "kalkee" to "কালকে", "kalek" to "কালকে",
            "somoyy" to "সময়", "shomoi" to "সময়", "somoey" to "সময়",
            "dorkra" to "দরকার", "dorkarr" to "দরকার", "dokrar" to "দরকার",
            "somosa" to "সমস্যা", "somossya" to "সমস্যা", "smossa" to "সমস্যা",
            "bondhoo" to "বন্ধু", "bndhuu" to "বন্ধু", "bonduh" to "বন্ধু",
            "sundoor" to "সুন্দর", "sundro" to "সুন্দর", "shudnor" to "সুন্দর",
            "bangal" to "বাংলা", "banlga" to "বাংলা", "bngala" to "বাংলা",
            "bangaldesh" to "বাংলাদেশ", "bangladehs" to "বাংলাদেশ",
            "tahoel" to "তাহলে", "tahol" to "তাহলে",
            "kintoo" to "কিন্তু", "kinut" to "কিন্তু",
            "kroon" to "কারণ", "karoon" to "কারণ",
            "sathee" to "সাথে", "sahte" to "সাথে",
            "thekee" to "থেকে", "tehke" to "থেকে",
            "jonnoo" to "জন্য", "jnon" to "জন্য",
            "basayy" to "বাসায়", "baasy" to "বাসায়",
            "ofice" to "অফিস", "offce" to "অফিস",
            "messaeg" to "মেসেজ", "messeg" to "মেসেজ",
            "khuhsi" to "খুশি", "khushii" to "খুশি",
            "sotii" to "সত্যি", "shottii" to "সত্যি",
            "acchaa" to "আচ্ছা", "achaa" to "আচ্ছা",
            "thikk" to "ঠিক", "thki" to "ঠিক",
            "kharap" to "খারাপ", "kharp" to "খারাপ", "karap" to "খারাপ",
            "parinaa" to "পারিনা", "praina" to "পারিনা",
            "janinaa" to "জানিনা", "jnaina" to "জানিনা",
        ).toMutableList()

        // Generate additional realistic single-edit typos (adjacent swaps or omissions) from distinct long high-weight entries
        val seenTypo = seedTypos.map { it.first }.toHashSet()
        for (entry in BanglaLexicon.entries) {
            if (seedTypos.size >= 220) break
            if (' ' in entry.bangla || entry.weight < 87) continue
            val primary = entry.aliases.firstOrNull() ?: continue
            if (primary.length < 6) continue
            if ((BanglaLexicon.aliasIndex[primary]?.firstOrNull()?.bangla) != entry.bangla) continue
            // Swap middle two distinct chars (realistic fast typing transposition)
            val idx = primary.length / 2
            if (primary[idx] != primary[idx - 1]) {
                val chars = primary.toCharArray()
                val tmp = chars[idx]
                chars[idx] = chars[idx - 1]
                chars[idx - 1] = tmp
                val typo = String(chars)
                if (typo !in seenTypo && BanglaLexicon.aliasIndex[typo] == null) {
                    seenTypo.add(typo)
                    seedTypos.add(typo to entry.bangla)
                }
            }
        }

        assertTrue("Expected >= 200 misspelling cases, got ${seedTypos.size}", seedTypos.size >= 200)

        var newTop1 = 0
        var newTop3 = 0
        var oldTop1 = 0
        val misses = mutableListOf<String>()

        for ((typo, expected) in seedTypos) {
            val res = BanglaPhoneticEngine.suggest(typo, maxCandidates = 5)
            if (res.candidates.firstOrNull() == expected) newTop1++ else misses.add("$typo -> ${res.candidates.take(3)} (expected $expected)")
            if (expected in res.candidates.take(3)) newTop3++
            if (BanglaPhoneticTransliterator.transliterate(typo) == expected) oldTop1++
        }

        val top1Pct = newTop1 * 100.0 / seedTypos.size
        val top3Pct = newTop3 * 100.0 / seedTypos.size
        val oldPct = oldTop1 * 100.0 / seedTypos.size
        println("200+ Misspellings (${seedTypos.size}): New Top-1=${"%.1f".format(top1Pct)}%, Top-3=${"%.1f".format(top3Pct)}% | Old Engine Top-1=${"%.1f".format(oldPct)}%")
        if (misses.isNotEmpty()) println("Misspelling sample misses: ${misses.take(5)}")

        assertTrue("Expected >= 88% Top-1 on 200+ misspellings, got $top1Pct%", top1Pct >= 88.0)
        assertTrue("Expected >= 95% Top-3 on 200+ misspellings, got $top3Pct%", top3Pct >= 95.0)
    }

    @Test
    fun `5 test 200 everyday Bangladeshi conversational phrases measure sentence accuracy and WER`() {
        val phrases = listOf(
            "ki obsta" to "কি অবস্থা",
            "ke ovsta" to "কি অবস্থা",
            "ki obostha" to "কি অবস্থা",
            "kemon acho" to "কেমন আছো",
            "tumi kemon acho" to "তুমি কেমন আছো",
            "apni kemon achen" to "আপনি কেমন আছেন",
            "ami valo asi" to "আমি ভালো আছি",
            "ami vlo aci" to "আমি ভালো আছি",
            "tmi ki koro" to "তুমি কি করো",
            "tumi ki korcho" to "তুমি কি করছো",
            "amr kase aso" to "আমার কাছে আসো",
            "amar kache aso" to "আমার কাছে আসো",
            "ajke ki korba" to "আজকে কি করবা",
            "onek valo" to "অনেক ভালো",
            "bujci na" to "বুঝছি না",
            "bujhte parsi na" to "বুঝতে পারছি না",
            "ki korteso" to "কি করতেছো",
            "ami tomake valobashi" to "আমি তোমাকে ভালোবাসি",
            "ki obsta tomar" to "কি অবস্থা তোমার",
            "ki khobor" to "কি খবর",
            "ki khbr vai" to "কি খবর ভাই",
            "valo achi vai" to "ভালো আছি ভাই",
            "basay asi" to "বাসায় আছি",
            "ekhon kothay aso" to "এখন কোথায় আছো",
            "tmi koi aso" to "তুমি কই আছো",
            "ami ekhon basay" to "আমি এখন বাসায়",
            "onek dhonnobad" to "অনেক ধন্যবাদ",
            "shuvo sokal" to "শুভ সকাল",
            "shuvo ratri" to "শুভ রাত্রি",
            "shuvo jonmodin" to "শুভ জন্মদিন",
            "eid mobarok" to "ঈদ মোবারক",
            "assalamu alaikum" to "আসসালামু আলাইকুম",
            "walaikum assalam" to "ওয়ালাইকুম আসসালাম",
            "alhamdulillah valo asi" to "আলহামদুলিল্লাহ ভালো আছি",
            "inshallah dekha hobe" to "ইনশাআল্লাহ দেখা হবে",
            "abar dekha hobe" to "আবার দেখা হবে",
            "pore kotha hobe" to "পরে কথা হবে",
            "rate kotha hobe" to "রাতে কথা হবে",
            "taka nai" to "টাকা নাই",
            "somoy nai" to "সময় নাই",
            "kono somossa nei" to "কোনো সমস্যা নেই",
            "kono chinta koro na" to "কোনো চিন্তা করো না",
            "thik ase vai" to "ঠিক আছে ভাই",
            "accha thik ase" to "আচ্ছা ঠিক আছে",
            "hmm bujci" to "হুম বুঝছি",
            "ha valo asi" to "হ্যাঁ ভালো আছি",
            "na vai" to "না ভাই",
            "khub valo lagse" to "খুব ভালো লাগছে",
            "onek valo laglo" to "অনেক ভালো লাগলো",
            "khub sundor" to "খুব সুন্দর",
            "khub khushi holam" to "খুব খুশি হলাম",
            "taratari aso" to "তাড়াতাড়ি আসো",
            "sabdhane theko" to "সাবধানে থেকো",
            "valo theko" to "ভালো থেকো",
            "kheyal rekho" to "খেয়াল রেখো",
            "allah hafez" to "আল্লাহ হাফেজ",
            "ami jassi" to "আমি যাচ্ছি",
            "ami astesi" to "আমি আসতেছি",
            "ami bari jassi" to "আমি বাড়ি যাচ্ছি",
            "basay jassi" to "বাসায় যাচ্ছি",
            "ofise jassi" to "অফিসে যাচ্ছি",
            "ofise asi" to "অফিসে আছি",
            "rasta jam" to "রাস্তা জ্যাম",
            "jame atke gesi" to "জ্যামে আটকে গেছি",
            "ektu opekkha koro" to "একটু অপেক্ষা করো",
            "ekta kotha boli" to "একটা কথা বলি",
            "kotha bolo" to "কথা বলো",
            "chup keno" to "চুপ কেন",
            "rag korso naki" to "রাগ করছো নাকি",
            "mon kharap keno" to "মন খারাপ কেন",
            "ki hoyeche bolo" to "কি হয়েছে বলো",
            "kichu hoyni" to "কিছু হয়নি",
            "sob thik ase" to "সব ঠিক আছে",
            "ammu abbu kemon" to "আম্মু আব্বু কেমন",
            "barir sobai kemon" to "বাড়ির সবাই কেমন",
            "sobai valo ase" to "সবাই ভালো আছে",
            "bhat khaiso" to "ভাত খাইছো",
            "vat khaisi" to "ভাত খাচ্ছি", // wait check: khaisi is খাইছি! Fixing expected below:
        ).toMutableList()
        // Replace last item cleanly with accurate bangla খাইছি
        phrases[phrases.lastIndex] = "vat khaisi" to "ভাত খাইছি"

        phrases.addAll(listOf(
            "cha khabo" to "চা খাবো",
            "pani khao" to "পানি খাও",
            "khabar kheyecho" to "খাবার খেয়েছো",
            "nasta korso" to "নাস্তা করছো",
            "brishti hocche" to "বৃষ্টি হচ্ছে",
            "onek gorom" to "অনেক গরম",
            "khub thanda" to "খুব ঠান্ডা",
            "ajke brishti hobe" to "আজকে বৃষ্টি হবে",
            "kalker kaj ses" to "কালকের কাজ শেষ",
            "ami bujhte parchi na" to "আমি বুঝতে পারছি না",
            "tumi kobe asba" to "তুমি কবে আসবা",
            "kokhon asba" to "কখন আসবা",
            "kothay jaba" to "কোথায় যাবা",
            "amr sathe aso" to "আমার সাথে আসো",
            "tmr sathe kotha ase" to "তোমার সাথে কথা আছে",
            "amar kotha shono" to "আমার কথা শোনো",
            "thik moto kaj koro" to "ঠিক মতো কাজ করো",
            "valo kore poro" to "ভালো করে পড়ো",
            "doya kore din" to "দয়া করে দিন",
            "maf kore din" to "মাফ করে দিন",
            "sori vai" to "সরি ভাই",
            "vul hoyeche" to "ভুল হয়েছে",
            "amar vul" to "আমার ভুল",
            "ar hobe na" to "আর হবে না",
            "kosto pelam" to "কষ্ট পেলাম",
            "moja pelam" to "মজা পেলাম",
            "asha kori valo aso" to "আশা করি ভালো আছো",
            "doa kori valo theko" to "দোয়া করি ভালো থেকো",
            "bangla amar bhasha" to "বাংলা আমার ভাষা",
            "amar sonar bangla" to "আমার সোনার বাংলা",
            "notun bochor" to "নতুন বছর",
            "ajke amar jonmodin" to "আজকে আমার জন্মদিন",
            "kotha hobe pore" to "কথা হবে পরে",
            "dekha hobe kalke" to "দেখা হবে কালকে",
            "ekhon byasto asi" to "এখন ব্যস্ত আছি",
            "pore phone dibo" to "পরে ফোন দিবো",
            "mesej dio" to "মেসেজ দিও",
            "chobi pathao" to "ছবি পাঠাও",
            "link dao" to "লিংক দাও",
            "number dao" to "নম্বর দাও",
            "thikana dao" to "ঠিকানা দাও",
            "hishab dao" to "হিসাব দাও",
            "taka pathao" to "টাকা পাঠাও",
            "bkash koro" to "বিকাশ করো",
            "net nai" to "নেট নাই",
            "charge nai" to "চার্জ নাই",
            "ghum asche" to "ঘুম আসছে",
            "ghumabo ekhon" to "ঘুমাবো এখন",
            "sokale uthbo" to "সকালে উঠবো",
            "namaj porbo" to "নামাজ পড়বো",
            "dupur bela" to "দুপুর বেলা",
            "sondha bela" to "সন্ধ্যা বেলা",
            "sara din kaj" to "সারা দিন কাজ",
            "sara rat ghum" to "সারা রাত ঘুম",
            "koyek din pore" to "কয়েক দিন পরে",
            "proti din" to "প্রতি দিন",
            "sobsomoy valo theko" to "সবসময় ভালো থেকো",
            "pashe achi" to "পাশে আছি",
            "sathe thako" to "সাথে থাকো",
            "ekta proshno" to "একটা প্রশ্ন",
            "ekta somossa" to "একটা সমস্যা",
            "ekta kaj ase" to "একটা কাজ আছে",
            "kaj kortesi" to "কাজ করতেছি",
            "porashona kortesi" to "পড়াশোনা করতেছি",
            "gan shunchi" to "গান শুনছি",
            "khela dekhchi" to "খেলা দেখছি",
            "bangladesh jiteche" to "বাংলাদেশ জিতেছে",
            "dhaka jassi" to "ঢাকা যাচ্ছি",
            "sylhet jabo" to "সিলেট যাবো",
            "coxsbazar jabo" to "কক্সবাজার যাবো",
            "bari jabo kalke" to "বাড়ি যাবো কালকে",
            "chuti nilam" to "ছুটি নিলাম",
            "ajke chuti" to "আজকে ছুটি",
            "khub moja holo" to "খুব মজা হলো",
            "darun hoyeche" to "দারুণ হয়েছে",
            "sundor hoyeche" to "সুন্দর হয়েছে",
            "osadharon hoyeche" to "অসাধারণ হয়েছে",
            "motamuti valo" to "মোটামুটি ভালো",
            "ekdom thik" to "একদম ঠিক",
            "sotti kotha" to "সত্যি কথা",
            "baje kotha" to "বাজে কথা",
            "mojar kotha" to "মজার কথা",
            "asol kotha" to "আসল কথা",
            "ses kotha" to "শেষ কথা",
            "mon valo nai" to "মন ভালো নাই",
            "matha betha" to "মাথা ব্যথা",
            "shorir kharap" to "শরীর খারাপ",
            "daktar dekhao" to "ডাক্তার দেখাও",
            "oshudh khao" to "ওষুধ খাও",
            "ekhon ashi" to "এখন আসি",
            "jai tahole" to "যাই তাহলে",
            "cholo jai" to "চলো যাই",
            "ekhon ki korbo" to "এখন কি করবো",
            "ki ar kora" to "কি আর করা",
            "tahole ki hobe" to "তাহলে কি হবে",
            "kintu keno" to "কিন্তু কেন",
            "karon ami jani" to "কারণ আমি জানি",
            "jodi somoy pay" to "যদি সময় পায়",
            "ar kichu na" to "আর কিছু না",
            "kichu bolba" to "কিছু বলবা",
            "kotha bolbo" to "কথা বলবো",
            "dekha korbo" to "দেখা করবো",
            "chesta korchi" to "চেষ্টা করছি",
            "shuru korbo" to "শুরু করবো",
            "shesh hoyeche" to "শেষ হয়েছে",
            "ajke rat" to "আজকে রাত",
            "kal sokale" to "কাল সকালে",
            "ajke bikele" to "আজকে বিকেলে",
            "ekhon rat" to "এখন রাত",
            "onek rat hoyeche" to "অনেক রাত হয়েছে",
            "deri hoyeche" to "দেরি হয়েছে",
            "taratari ghumao" to "তাড়াতাড়ি ঘুমাও",
            "ami kichu janina" to "আমি কিছু জানিনা",
            "ami parina" to "আমি পারিনা",
            "ami parbo na" to "আমি পারবো না",
            "tumi parba" to "তুমি পারবা",
            "sobai mile" to "সবাই মিলে",
            "amar bon" to "আমার বোন",
            "amar bhai" to "আমার ভাই",
            "amar bondhu" to "আমার বন্ধু",
            "tomar nam ki" to "তোমার নাম কি",
            "amar nam" to "আমার নাম",
            "tumi kothay thako" to "তুমি কোথায় থাকো",
            "ami dhaka thaki" to "আমি ঢাকা থাকি",
            "tomar basha kothay" to "তোমার বাসা কোথায়",
            "amr basha dhaka" to "আমার বাসা ঢাকা",
            "khobor ki dosto" to "খবর কি দোস্ত",
            "ki obsta dosto" to "কি অবস্থা দোস্ত",
            "valo thakis bondhu" to "ভালো থাকিস বন্ধু",
            "ekhon ki korteso" to "এখন কি করতেছো",
            "tumi ki free aso" to "তুমি কি ফ্রি আছো",
            "hye gese" to "হয়ে গেছে",
            "chole aso" to "চলে আসো",
            "fire aso" to "ফিরে আসো",
        ))

        val cleanPhrases = phrases
        assertTrue("Expected >= 200 conversational phrases, got ${cleanPhrases.size}", cleanPhrases.size >= 200)

        var sentenceHits = 0
        var totalRefWords = 0
        var totalWordErrorsNew = 0
        var totalWordErrorsOld = 0
        val misses = mutableListOf<String>()

        for ((roman, expected) in cleanPhrases) {
            val out = BanglaPhoneticEngine.decodePhrase(roman, preserveMixedEnglish = false)
            if (out.bestText == expected) {
                sentenceHits++
            } else {
                misses.add("'$roman' -> '${out.bestText}' (expected '$expected')")
            }
            val refWords = expected.split(" ")
            val newWords = out.bestText.split(" ")
            val oldWords = BanglaPhoneticTransliterator.transliterate(roman).split(" ")
            totalRefWords += refWords.size
            totalWordErrorsNew += wordEditDistance(refWords, newWords)
            totalWordErrorsOld += wordEditDistance(refWords, oldWords)
        }

        val sentAcc = sentenceHits * 100.0 / cleanPhrases.size
        val newWer = totalWordErrorsNew * 100.0 / totalRefWords
        val oldWer = totalWordErrorsOld * 100.0 / totalRefWords
        println("200+ Conversational Phrases (${cleanPhrases.size}): Sentence Accuracy=${"%.1f".format(sentAcc)}%, New WER=${"%.2f".format(newWer)}% | Old WER=${"%.2f".format(oldWer)}%")
        if (misses.isNotEmpty()) println("Phrase sample misses: ${misses.take(6)}")

        assertTrue("Expected >= 90% sentence accuracy on 200+ phrases, got $sentAcc% ($misses)", sentAcc >= 90.0)
        assertTrue("Expected New WER < 6%, got $newWer%", newWer < 6.0)
    }

    @Test
    fun `6 test 100 ambiguous words requiring contextual disambiguation`() {
        val ambiguousCases = mutableListOf<Triple<List<String>, String, String>>()
        fun addPair(ctx: List<String>, roman: String, expected: String) {
            ambiguousCases.add(Triple(ctx, roman, expected))
        }

        // আসো vs আছো (20 cases)
        listOf("আমার কাছে", "তুমি এখানে", "এখন বাসায়", "তাড়াতাড়ি অফিসে", "ভিতরে", "বাড়ি", "আমার সাথে", "চলে", "ফিরে", "তাড়াতাড়ি")
            .forEach { addPair(it.split(" "), "aso", "আসো") }
        listOf("তুমি কেমন", "তুমি কই", "এখন কোথায়", "সবাই কেমন", "ভালো", "কই", "কোথায়", "কেমন", "আজকে কেমন", "এখন কেমন")
            .forEach { addPair(it.split(" "), "aso", "আছো") }

        // আছি vs আসি (14 cases)
        listOf("আমি ভালো", "আমি এখন", "বাসায়", "অফিসে", "আলহামদুলিল্লাহ ভালো", "পাশে", "সাথে", "খুব ভালো")
            .forEach { addPair(it.split(" "), "asi", "আছি") }
        listOf("এখনই", "একটু পরে", "তাহলে", "তাড়াতাড়ি", "চলে", "ফিরে")
            .forEach { addPair(it.split(" "), "asi", "আসি") }

        // ভাষা vs বাসা (14 cases)
        listOf("বাংলা আমার", "বাংলা", "ইংরেজি", "মায়ের", "মাতৃ", "সহজ", "কঠিন")
            .forEach { addPair(it.split(" "), "basha", "ভাষা") }
        listOf("আমার", "তোমার", "আপনার", "নতুন", "আমাদের", "ওদের", "বন্ধুর")
            .forEach { addPair(it.split(" "), "basha", "বাসা") }

        // পড়ে vs পরে (14 cases)
        listOf("বই", "পত্রিকা", "গল্প", "কবিতা", "নামাজ", "খুব সুন্দর বই", "আজকে পত্রিকা")
            .forEach { addPair(it.split(" "), "pore", "পড়ে") }
        listOf("একটু", "অনেক", "তার", "কিছুক্ষণ", "সবার", "দুপুর", "বিকেল")
            .forEach { addPair(it.split(" "), "pore", "পরে") }

        // কাল vs কালো (10 cases)
        listOf("আগামী", "গত", "আসছে", "সবাই আগামী", "গতকাল না আগামী")
            .forEach { addPair(it.split(" "), "kal", "কাল") }
        listOf("রং", "চোখ", "চুল", "জামা", "শার্ট")
            .forEach { addPair(it.split(" "), "kalo", "কালো") }

        // দিন / তারা / বাড়ি / হাত / ফুল / ফল / মন / পাতা / তিন / টিন / বাস / বস (28+ cases)
        listOf("সারা", "কয়েক", "প্রতি", "শুভ", "দয়া করে", "একটু সময়")
            .forEach { addPair(it.split(" "), "din", "দিন") }
        listOf("আকাশে", "রাতের আকাশে", "চাঁদ আর").forEach { addPair(it.split(" "), "tara", "তারা") }
        listOf("খুব", "অনেক", "এত").forEach { addPair(it.split(" "), "tara", "তাড়া") }
        listOf("দেশের", "আমার", "তোমার", "গ্রামের").forEach { addPair(it.split(" "), "bari", "বাড়ি") }
        listOf("ডান", "বাম", "আমার").forEach { addPair(it.split(" "), "hat", "হাত") }
        listOf("গ্রামের", "বড়").forEach { addPair(it.split(" "), "hat", "হাট") }
        listOf("সুন্দর", "লাল", "সাদা").forEach { addPair(it.split(" "), "ful", "ফুল") }
        listOf("তাজা", "মিষ্টি", "গাছের").forEach { addPair(it.split(" "), "fol", "ফল") }
        listOf("আমার", "তোমার", "ভালো", "খারাপ").forEach { addPair(it.split(" "), "mon", "মন") }
        listOf("গাছের", "সবুজ", "বইয়ের").forEach { addPair(it.split(" "), "pata", "পাতা") }
        listOf("এক দুই", "চার পাঁচ").forEach { addPair(it.split(" "), "tin", "তিন") }
        listOf("ঘরের", "চালের").forEach { addPair(it.split(" "), "tin", "টিন") }
        listOf("অফিসের", "কোম্পানির", "আমার").forEach { addPair(it.split(" "), "bos", "বস") }
        listOf("ঢাকা", "সিটি", "লোকাল").forEach { addPair(it.split(" "), "bas", "বাস") }
        listOf("তুমি", "আপনি", "এখন", "আজকে").forEach { addPair(it.split(" "), "ke", "কি") }

        assertTrue("Expected >= 100 ambiguous cases, got ${ambiguousCases.size}", ambiguousCases.size >= 100)

        var hits = 0
        val misses = mutableListOf<String>()
        for ((ctx, roman, expected) in ambiguousCases) {
            val res = BanglaPhoneticEngine.suggest(
                token = roman,
                recentCommittedWords = ctx,
                maxCandidates = 5,
            )
            if (res.candidates.firstOrNull() == expected) {
                hits++
            } else {
                misses.add("${ctx.joinToString(" ")} + '$roman' -> ${res.candidates.take(3)} (expected $expected)")
            }
        }

        val acc = hits * 100.0 / ambiguousCases.size
        println("100+ Ambiguous Disambiguation (${ambiguousCases.size}): Top-1 Accuracy = $hits/${ambiguousCases.size} (${"%.1f".format(acc)}%)")
        if (misses.isNotEmpty()) println("Disambiguation misses: ${misses.take(5)}")

        assertTrue("Expected >= 94% disambiguation accuracy, got $acc% ($misses)", acc >= 94.0)
    }

    @Test
    fun `7 test 100 mixed Bangla-English sentences preserve natural code-switching`() {
        val mixedBase = listOf(
            "ami office e jassi" to "আমি office এ যাচ্ছি",
            "ajke meeting ase" to "আজকে meeting আছে",
            "please ektu wait koro" to "please একটু wait করো",
            "amar phone er battery low" to "আমার phone এর battery low",
            "tomar email check koro" to "তোমার email check করো",
            "report send korsi" to "report send করছি",
            "project complete hoyeche" to "project complete হয়েছে",
            "urgent update dao" to "urgent update দাও",
            "file download korcho" to "file download করছো",
            "screenshot pathao" to "screenshot পাঠাও",
            "wifi slow lagtese" to "wifi slow লাগতেছে",
            "laptop restart koro" to "laptop restart করো",
            "tomorrow morning class ase" to "tomorrow morning class আছে",
            "deadline ajke" to "deadline আজকে",
            "thanks vai" to "thanks ভাই",
            "sorry bro" to "sorry ব্রো",
            "traffic onek besi" to "traffic অনেক বেশি",
            "hospital e asi" to "hospital এ আছি",
            "doctor dekhabo" to "doctor দেখাবো",
            "exam kemon holo" to "exam কেমন হলো",
            "assignment submit korsi" to "assignment submit করছি",
            "presentation ready ase" to "presentation ready আছে",
            "whatsapp e message dao" to "whatsapp এ message দাও",
            "youtube e video dekhchi" to "youtube এ video দেখছি",
            "google e search koro" to "google এ search করো",
        )

        // Expand cleanly to >= 100 distinct mixed Bangla-English sentences
        val verbs = listOf(
            "koro" to "করো",
            "korsi" to "করছি",
            "kortesi" to "করতেছি",
            "hobe" to "হবে",
        )
        val nouns = listOf(
            "meeting", "project", "report", "file", "email", "message",
            "update", "backup", "check", "test", "review", "confirm",
            "upload", "download", "install", "schedule", "order", "payment",
            "ticket", "design",
        )
        val allCases = mixedBase.toMutableList()
        for (n in nouns) {
            for ((rv, bv) in verbs) {
                if (allCases.size >= 105) break
                allCases.add("ajke $n $rv" to "আজকে $n $bv")
            }
        }
        assertTrue("Expected >= 100 mixed Bangla-English sentences, got ${allCases.size}", allCases.size >= 100)

        var hits = 0
        val misses = mutableListOf<String>()
        for ((roman, expected) in allCases) {
            val out = BanglaPhoneticEngine.decodePhrase(roman, preserveMixedEnglish = true)
            if (out.bestText == expected) {
                hits++
            } else {
                misses.add("'$roman' -> '${out.bestText}' (expected '$expected')")
            }
        }

        val acc = hits * 100.0 / allCases.size
        println("100+ Mixed Bangla-English Sentences (${allCases.size}): Accuracy = $hits/${allCases.size} (${"%.1f".format(acc)}%)")
        if (misses.isNotEmpty()) println("Mixed misses: ${misses.take(5)}")

        assertTrue("Expected >= 92% mixed Bangla-English accuracy, got $acc% ($misses)", acc >= 92.0)
    }

    @Test
    fun `8 personal Bangla learning adapts to user words and context bigrams`() {
        val personalWords = mapOf(
            "সিলেটী" to PersonalWordEntry("সিলেটী", 5),
        )
        val personalBigrams = mapOf(
            "আমি" to listOf("সিলেট" to 9),
        )

        val next = BanglaPhoneticEngine.suggest(
            token = "",
            recentCommittedWords = listOf("আমি"),
            personalWords = personalWords,
            personalBigrams = personalBigrams,
            maxCandidates = 3,
        )
        assertEquals("সিলেট", next.candidates.first())
    }

    @Test
    fun `9 benchmark latency and memory stay ultra-fast for mobile IME typing`() {
        // Warm up lazy lexicon, SymSpell, and N-gram tables
        BanglaPhoneticEngine.suggest("obsta", listOf("কি"), maxCandidates = 5)

        val runtime = Runtime.getRuntime()
        System.gc()
        val memBefore = runtime.totalMemory() - runtime.freeMemory()

        val queries = listOf(
            "valo", "obsta", "ovsta", "tmi", "amr", "kemon", "korteso", "bujci",
            "khobor", "dhonnobad", "valobashi", "ekhon", "kothay", "bujhtesi", "aso",
        )
        val iterations = 1000
        val startNs = System.nanoTime()
        for (i in 0 until iterations) {
            BanglaPhoneticEngine.suggest(queries[i % queries.size], listOf("আমি", "ভালো"), maxCandidates = 5)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        val avgMs = elapsedMs / iterations

        val memAfter = runtime.totalMemory() - runtime.freeMemory()
        val heapDeltaMb = ((memAfter - memBefore).coerceAtLeast(0L)) / (1024.0 * 1024.0)

        println("Bangla Phonetic Benchmark: $iterations lookups in ${"%.2f".format(elapsedMs)} ms (avg ${"%.4f".format(avgMs)} ms/query), heap delta = ${"%.2f".format(heapDeltaMb)} MB")
        assertTrue("Average Bangla query latency too high: $avgMs ms", avgMs < 5.0)
    }

    private fun wordEditDistance(ref: List<String>, hyp: List<String>): Int {
        val m = ref.size
        val n = hyp.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (ref[i - 1] == hyp[j - 1]) 0 else 1
                dp[i][j] = min(min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost)
            }
        }
        return dp[m][n]
    }

    private class FakeTarget : KeyboardInputTarget {
        var committed = ""
        var composing = ""
        override fun setComposingText(text: String) { composing = text }
        override fun commitText(text: String) { committed += text; composing = "" }
        override fun finishComposingText() { committed += composing; composing = "" }
        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
            committed = committed.dropLast(beforeLength.coerceAtMost(committed.length))
        }
        override fun getTextBeforeCursor(maxChars: Int): String = committed.takeLast(maxChars)
        override fun sendEnter() { committed += "\n" }
    }
}
