package com.example.engine

/**
 * Curated Bangladeshi conversational Bangla lexicon with shorthand/phonetic aliases,
 * normalized phonetic-key index, consonant-skeleton index, prefix trie, and
 * SymSpell alias correction index for rapid, typo-tolerant Bangla typing.
 */
object BanglaLexicon {

    data class LexEntry(
        val bangla: String,
        val aliases: List<String>,
        val weight: Int = 10,
    )

    private class TrieNode {
        val children = HashMap<Char, TrieNode>()
        val hits = ArrayList<Pair<String, LexEntry>>(2) // (aliasLower, entry)
    }

    val entries: List<LexEntry> by lazy { loadVocabulary() }

    val entryByBangla: Map<String, LexEntry> by lazy {
        val map = HashMap<String, LexEntry>(entries.size * 2)
        for (e in entries) {
            val existing = map[e.bangla]
            if (existing == null || e.weight > existing.weight) {
                map[e.bangla] = e
            }
        }
        map
    }

    val aliasIndex: Map<String, List<LexEntry>> by lazy {
        val map = HashMap<String, MutableList<LexEntry>>(entries.size * 3)
        for (entry in entries) {
            for (alias in entry.aliases) {
                val list = map.getOrPut(alias.lowercase()) { ArrayList(2) }
                if (list.none { it.bangla == entry.bangla }) {
                    list.add(entry)
                }
            }
        }
        map.mapValues { (_, list) -> list.sortedByDescending { it.weight } }
    }

    val phoneticKeyIndex: Map<String, List<LexEntry>> by lazy {
        val map = HashMap<String, MutableList<LexEntry>>(entries.size * 2)
        for (entry in entries) {
            if (' ' in entry.bangla) continue
            for (alias in entry.aliases) {
                val key = BanglaPhoneticNormalizer.phoneticKey(alias)
                if (key.isEmpty()) continue
                val list = map.getOrPut(key) { ArrayList(2) }
                if (list.none { it.bangla == entry.bangla }) {
                    list.add(entry)
                }
            }
        }
        map.mapValues { (_, list) -> list.sortedByDescending { it.weight } }
    }

    // Consonant skeleton index for vowel-dropped fuzzy matching (e.g. "khbr" -> "খবর", "tmi" -> "তুমি")
    fun consonantSkeleton(roman: String): String = BanglaPhoneticNormalizer.phoneticSkeleton(roman)

    val skeletonIndex: Map<String, List<LexEntry>> by lazy {
        val map = HashMap<String, MutableList<LexEntry>>(entries.size * 2)
        for (entry in entries) {
            if (' ' in entry.bangla) continue
            for (alias in entry.aliases) {
                val skel = BanglaPhoneticNormalizer.phoneticSkeleton(alias)
                if (skel.length >= 2) {
                    val list = map.getOrPut(skel) { ArrayList(2) }
                    if (list.none { it.bangla == entry.bangla }) {
                        list.add(entry)
                    }
                }
                val rawSkel = BanglaPhoneticNormalizer.rawConsonantSkeleton(alias)
                if (rawSkel.length >= 3 && rawSkel != skel) {
                    val list = map.getOrPut(rawSkel) { ArrayList(2) }
                    if (list.none { it.bangla == entry.bangla }) {
                        list.add(entry)
                    }
                }
            }
        }
        map.mapValues { (_, list) -> list.sortedByDescending { it.weight } }
    }

    private val prefixTrieRoot: TrieNode by lazy {
        TrieNode().also { root ->
            for (entry in entries) {
                if (' ' in entry.bangla) continue
                for (alias in entry.aliases) {
                    val al = alias.lowercase()
                    if (al.isEmpty()) continue
                    var node = root
                    for (ch in al) {
                        node = node.children.getOrPut(ch) { TrieNode() }
                    }
                    if (node.hits.none { it.second.bangla == entry.bangla }) {
                        node.hits.add(al to entry)
                    }
                }
            }
        }
    }

    val aliasSymSpell: SymSpellIndex by lazy {
        val pairs = ArrayList<Pair<String, Int>>(entries.size * 3)
        for (entry in entries) {
            if (' ' in entry.bangla) continue
            for (alias in entry.aliases) {
                if (alias.length >= 2 && alias.all { it in 'a'..'z' || it in 'A'..'Z' }) {
                    pairs.add(alias.lowercase() to entry.weight)
                }
            }
        }
        SymSpellIndex(pairs, maxEditDistance = 2, maxKeyPrefixLength = 12)
    }

    fun lookupPrefix(prefixLower: String, limit: Int = 12): List<Pair<String, LexEntry>> {
        if (prefixLower.isEmpty()) return emptyList()
        var node: TrieNode? = prefixTrieRoot
        for (ch in prefixLower) {
            node = node?.children?.get(ch)
            if (node == null) return emptyList()
        }
        val collected = HashMap<String, Pair<String, LexEntry>>(16)
        fun dfs(cur: TrieNode) {
            for ((alias, entry) in cur.hits) {
                val existing = collected[entry.bangla]
                if (existing == null || entry.weight > existing.second.weight) {
                    collected[entry.bangla] = alias to entry
                }
            }
            for (child in cur.children.values) {
                dfs(child)
            }
        }
        if (node != null) dfs(node)
        return collected.values
            .sortedByDescending { it.second.weight }
            .take(limit)
    }

    val nextWordPredictions: Map<String, List<String>> = mapOf(
        "কি" to listOf("অবস্থা", "খবর", "করছো", "হয়েছে", "ব্যাপার"),
        "কী" to listOf("অবস্থা", "খবর", "করছো", "ব্যাপার", "ভাবে"),
        "আমি" to listOf("ভালো", "এখন", "বাসায়", "আছি", "করছি"),
        "ভালো" to listOf("আছি", "আছো", "লাগছে", "থেকো", "খুব"),
        "তুমি" to listOf("কেমন", "কোথায়", "কি", "ভালো", "কখন"),
        "আপনি" to listOf("কেমন", "কোথায়", "কি", "ভালো"),
        "কেমন" to listOf("আছো", "আছেন", "লাগছে", "হয়েছে"),
        "শুভ" to listOf("সকাল", "রাত্রি", "বিকাল", "সন্ধ্যা", "জন্মদিন"),
        "অনেক" to listOf("ধন্যবাদ", "ভালো", "সুন্দর", "কাজ"),
        "খুব" to listOf("ভালো", "সুন্দর", "খুশি", "দরকার"),
        "আসসালামু" to listOf("আলাইকুম"),
        "ওয়ালাইকুম" to listOf("আসসালাম"),
        "এখন" to listOf("কোথায়", "বাসায়", "কাজ", "করছি"),
        "কী অবস্থা" to listOf("?", "ভাই", "বন্ধু", "তোমার"),
        "আমি ভালো" to listOf("আছি", "আছি।", "নেই"),
    )

    // Backward-compatible contextual phrase override
    fun contextualOverride(prevBangla: String?, currentRomanLower: String): String? {
        if (prevBangla == null) return null
        val prev = prevBangla.trim()
        return when {
            (prev == "কি" || prev == "কী") && currentRomanLower in setOf("obostha", "obsta", "obosta", "obstha", "ovsta") -> "অবস্থা"
            (prev == "কি" || prev == "কী") && currentRomanLower in setOf("khobor", "khbr", "khbor", "kobor") -> "খবর"
            prev == "আমি" && currentRomanLower in setOf("vlo", "valo", "bhalo") -> "ভালো"
            prev == "ভালো" && currentRomanLower in setOf("aci", "achi", "asi") -> "আছি"
            prev == "ভাল" && currentRomanLower in setOf("aci", "achi", "asi") -> "আছি"
            prev == "কেমন" && currentRomanLower in setOf("aco", "acho", "aso") -> "আছো"
            prev == "কেমন" && currentRomanLower in setOf("acen", "achen", "asen") -> "আছেন"
            prev in setOf("কাছে", "এখানে", "বাসায়", "ভিতরে", "বাড়ি") && currentRomanLower in setOf("aso", "asho") -> "আসো"
            prev in setOf("কই", "কোথায়", "কেমন") && currentRomanLower in setOf("aso", "aco", "acho") -> "আছো"
            else -> null
        }
    }

    private fun loadVocabulary(): List<LexEntry> {
        val stream = BanglaLexicon::class.java.classLoader?.getResourceAsStream("bangla_vocab.txt")
            ?: return fallbackCoreEntries()
        val dedup = LinkedHashMap<String, LexEntry>(900)
        stream.bufferedReader().useLines { lines ->
            for (raw in lines) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val parts = line.split('|')
                if (parts.size < 3) continue
                val bangla = parts[0].trim()
                val weight = parts[1].trim().toIntOrNull() ?: continue
                val aliases = parts[2].split(',')
                    .map { it.trim().lowercase() }
                    .filter { it.isNotEmpty() }
                if (bangla.isEmpty() || aliases.isEmpty()) continue
                val existing = dedup[bangla]
                if (existing == null) {
                    dedup[bangla] = LexEntry(bangla, aliases.distinct(), weight)
                } else {
                    val mergedAliases = (existing.aliases + aliases).distinct()
                    dedup[bangla] = LexEntry(bangla, mergedAliases, maxOf(existing.weight, weight))
                }
            }
        }
        return if (dedup.isNotEmpty()) dedup.values.toList() else fallbackCoreEntries()
    }

    private fun fallbackCoreEntries(): List<LexEntry> = listOf(
        LexEntry("আমি", listOf("ami", "am"), 100),
        LexEntry("কি", listOf("ki", "k"), 99),
        LexEntry("কী", listOf("ki", "kee", "kI"), 95),
        LexEntry("অবস্থা", listOf("obostha", "obsta", "ovsta", "obosta"), 99),
        LexEntry("খবর", listOf("khobor", "khbr", "khbor"), 99),
        LexEntry("ভালো", listOf("valo", "vlo", "bhalo"), 100),
        LexEntry("আছি", listOf("aci", "achi", "asi"), 99),
        LexEntry("আছো", listOf("aco", "acho", "aso"), 98),
        LexEntry("কেমন", listOf("kemon", "kmn"), 99),
        LexEntry("তুমি", listOf("tumi", "tmi"), 99),
    )
}
