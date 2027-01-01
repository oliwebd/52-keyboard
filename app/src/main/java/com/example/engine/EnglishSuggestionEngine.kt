package com.example.engine

/**
 * Semantic classification of the current English typing token.
 */
enum class EnglishWordState {
    NEXT_WORD,
    INCOMPLETE,
    CORRECT_WORD,
    COMPLETED_WITH_ALTERNATIVES,
    MISSPELLED,
}

data class PersonalWordEntry(
    val displayWord: String,
    val frequency: Int,
)

/**
 * SymSpell + Prefix-Trie + Contextual N-Gram + Personal-Dictionary English predictive text
 * and spell-correction engine returning up to 3 deduplicated, context-ranked suggestions.
 */
object EnglishSuggestionEngine {

    private data class WeightedWord(
        val word: String,
        val lower: String,
        val weight: Int,
    )

    private class TrieNode {
        val children = HashMap<Char, TrieNode>()
        var wordWeight: Int = 0
        var fullWord: String? = null
    }

    data class EnglishResult(
        val candidates: List<String>,
        val autoCorrect: String?,
        val wordState: EnglishWordState = EnglishWordState.INCOMPLETE,
    )

    /**
     * Unambiguous non-word contractions & shorthand typos (never contains valid everyday words
     * like "ill", "its", "id", "were", "well", "wed").
     */
    private val nonWordTypos = mapOf(
        "teh" to "the",
        "hte" to "the",
        "adn" to "and",
        "taht" to "that",
        "wiht" to "with",
        "im" to "I'm",
        "ive" to "I've",
        "dont" to "don't",
        "doesnt" to "doesn't",
        "didnt" to "didn't",
        "cant" to "can't",
        "wont" to "won't",
        "isnt" to "isn't",
        "arent" to "aren't",
        "wasnt" to "wasn't",
        "werent" to "weren't",
        "havent" to "haven't",
        "hasnt" to "hasn't",
        "hadnt" to "hadn't",
        "wouldnt" to "wouldn't",
        "shouldnt" to "shouldn't",
        "couldnt" to "couldn't",
        "mustnt" to "mustn't",
        "youre" to "you're",
        "youve" to "you've",
        "youll" to "you'll",
        "theyre" to "they're",
        "theyve" to "they've",
        "theyll" to "they'll",
        "hes" to "he's",
        "shes" to "she's",
        "thats" to "that's",
        "whats" to "what's",
        "whos" to "who's",
        "wheres" to "where's",
        "heres" to "here's",
        "theres" to "there's",
        "lets" to "let's",
        "thx" to "thanks",
        "tnx" to "thanks",
        "pls" to "please",
        "plz" to "please",
        "hlw" to "hello",
        "helo" to "hello",
        "hlo" to "hello",
        "bcz" to "because",
        "becoz" to "because",
        "tmrw" to "tomorrow",
        "tody" to "today",
        "msg" to "message",
        "gud" to "good",
        "mrng" to "morning",
        "nite" to "night",
        "gr8" to "great",
        // Chatting typos & vowel-dropped shorthand (online common list)
        "abt" to "about",
        "bcoz" to "because",
        "coz" to "because",
        "becuase" to "because",
        "beacuse" to "because",
        "sry" to "sorry",
        "srry" to "sorry",
        "thnk" to "thank",
        "thnks" to "thanks",
        "thnku" to "thank you",
        "wlcm" to "welcome",
        "welcm" to "welcome",
        "tmw" to "tomorrow",
        "tomorow" to "tomorrow",
        "tommorow" to "tomorrow",
        "yestarday" to "yesterday",
        "tonite" to "tonight",
        "b4" to "before",
        "l8r" to "later",
        "2day" to "today",
        "gdmrng" to "good morning",
        "gdnyt" to "good night",
        "plss" to "please",
        "plzz" to "please",
        "okie" to "okay",
        "oky" to "okay",
        "frm" to "from",
        "wid" to "with",
        "wat" to "what",
        "wht" to "what",
        "whn" to "when",
        "whr" to "where",
        "frend" to "friend",
        "freind" to "friend",
        "pepole" to "people",
        "peaple" to "people",
        "realy" to "really",
        "alot" to "a lot",
        "wich" to "which",
        "thier" to "their",
        "alway" to "always",
        "serius" to "serious",
        "diffrent" to "different",
        "imporant" to "important",
        "importent" to "important",
        "suprise" to "surprise",
        "beautifull" to "beautiful",
        "wonderfull" to "wonderful",
        "intresting" to "interesting",
        "diffcult" to "difficult",
        "familar" to "familiar",
        "similiar" to "similar",
        "occassion" to "occasion",
        "adress" to "address",
        "busines" to "business",
        "buisness" to "business",
        // Academic & Wikipedia top common misspellings
        "accomodate" to "accommodate",
        "acommodate" to "accommodate",
        "acheive" to "achieve",
        "acknowlege" to "acknowledge",
        "aknowledge" to "acknowledge",
        "analyis" to "analysis",
        "analize" to "analyze",
        "apparantly" to "apparently",
        "appropiate" to "appropriate",
        "aproximate" to "approximate",
        "arguement" to "argument",
        "argumnt" to "argument",
        "basicly" to "basically",
        "begining" to "beginning",
        "beleive" to "believe",
        "bibliografy" to "bibliography",
        "calender" to "calendar",
        "classificaton" to "classification",
        "comitted" to "committed",
        "comprehensvie" to "comprehensive",
        "concensus" to "consensus",
        "conculsion" to "conclusion",
        "consequntly" to "consequently",
        "consistant" to "consistent",
        "correspondance" to "correspondence",
        "definately" to "definitely",
        "definitly" to "definitely",
        "dilemna" to "dilemma",
        "dissapoint" to "disappoint",
        "disertation" to "dissertation",
        "effecient" to "efficient",
        "effeciency" to "efficiency",
        "entrepeneur" to "entrepreneur",
        "enviroment" to "environment",
        "enviornment" to "environment",
        "enviromental" to "environmental",
        "equiptment" to "equipment",
        "evidnce" to "evidence",
        "exagerate" to "exaggerate",
        "existance" to "existence",
        "experimnt" to "experiment",
        "facinate" to "fascinate",
        "furthermor" to "furthermore",
        "goverment" to "government",
        "guaruntee" to "guarantee",
        "harasment" to "harassment",
        "harrass" to "harass",
        "heirarchy" to "hierarchy",
        "hypotheis" to "hypothesis",
        "implicaton" to "implication",
        "independant" to "independent",
        "interpretaion" to "interpretation",
        "introductoin" to "introduction",
        "knowlege" to "knowledge",
        "langauge" to "language",
        "liason" to "liaison",
        "limtation" to "limitation",
        "litrature" to "literature",
        "maintainance" to "maintenance",
        "maintanance" to "maintenance",
        "measurment" to "measurement",
        "methodolgy" to "methodology",
        "mispell" to "misspell",
        "moreovr" to "moreover",
        "neccessary" to "necessary",
        "necessery" to "necessary",
        "neverthless" to "nevertheless",
        "objectivly" to "objectively",
        "observeation" to "observation",
        "occured" to "occurred",
        "occurence" to "occurrence",
        "occurrance" to "occurrence",
        "ocured" to "occurred",
        "parrallel" to "parallel",
        "participent" to "participant",
        "particulary" to "particularly",
        "passtime" to "pastime",
        "percentge" to "percentage",
        "persistant" to "persistent",
        "personel" to "personnel",
        "phenomenom" to "phenomenon",
        "philisophy" to "philosophy",
        "plagarism" to "plagiarism",
        "playwrite" to "playwright",
        "prefered" to "preferred",
        "priviledge" to "privilege",
        "profesor" to "professor",
        "pronounciation" to "pronunciation",
        "psycology" to "psychology",
        "publically" to "publicly",
        "qualitive" to "qualitative",
        "qualiative" to "qualitative",
        "quantitive" to "quantitative",
        "questionaire" to "questionnaire",
        "realiability" to "reliability",
        "reasearch" to "research",
        "recieve" to "receive",
        "recomendation" to "recommendation",
        "referance" to "reference",
        "refered" to "referred",
        "refernce" to "reference",
        "relevent" to "relevant",
        "reserch" to "research",
        "responsable" to "responsible",
        "rhythem" to "rhythm",
        "rythm" to "rhythm",
        "schedual" to "schedule",
        "seperate" to "separate",
        "sieze" to "seize",
        "sigificant" to "significant",
        "significnt" to "significant",
        "specificaly" to "specifically",
        "statisitcs" to "statistics",
        "succesful" to "successful",
        "sustainablity" to "sustainability",
        "theoritical" to "theoretical",
        "threshhold" to "threshold",
        "transfered" to "transferred",
        "tyrany" to "tyranny",
        "untill" to "until",
        "vaccum" to "vacuum",
    )

    /**
     * Valid English words that commonly double as unpunctuated contractions.
     * Offered as alternative chips WITHOUT ever triggering autocorrect.
     */
    private val contractionAlternatives = mapOf(
        "ill" to "I'll",
        "its" to "it's",
        "id" to "I'd",
        "were" to "we're",
        "weve" to "we've",
        "well" to "we'll",
        "wed" to "we'd",
        "hell" to "he'll",
        "shell" to "she'll",
        "shed" to "she'd",
        "u" to "you",
        "ur" to "your",
        "r" to "are",
        "y" to "why",
    )

    private val vocabulary: List<WeightedWord> by lazy { loadVocabulary() }

    private val trieRoot: TrieNode by lazy {
        TrieNode().also { root ->
            for (entry in vocabulary) {
                var node = root
                for (ch in entry.lower) {
                    node = node.children.getOrPut(ch) { TrieNode() }
                }
                if (entry.weight > node.wordWeight) {
                    node.wordWeight = entry.weight
                    node.fullWord = entry.word
                }
            }
        }
    }

    private val symSpell: SymSpellIndex by lazy {
        SymSpellIndex(vocabulary.map { it.word to it.weight })
    }

    /**
     * Backward-compatible convenience overload.
     */
    fun suggest(
        token: String,
        previousWord: String?,
        autoCorrectEnabled: Boolean,
    ): EnglishResult = suggest(
        token = token,
        recentCommittedWords = listOfNotNull(previousWord),
        autoCorrectEnabled = autoCorrectEnabled,
    )

    fun suggest(
        token: String,
        recentCommittedWords: List<String> = emptyList(),
        autoCorrectEnabled: Boolean = false,
        personalWords: Map<String, PersonalWordEntry> = emptyMap(),
        personalBigrams: Map<String, List<Pair<String, Int>>> = emptyMap(),
    ): EnglishResult {
        if (token.isEmpty()) {
            val next = EnglishContextModel.predictNextWords(
                recentCommittedWords = recentCommittedWords,
                personalBigrams = personalBigrams,
                limit = 3,
            )
            return EnglishResult(
                candidates = next,
                autoCorrect = null,
                wordState = EnglishWordState.NEXT_WORD,
            )
        }

        val lower = token.lowercase()
        val isCapitalized = token.firstOrNull()?.isUpperCase() == true
        val sentenceWords = EnglishContextModel.extractSentenceWords(recentCommittedWords)
        val contextScores = EnglishContextModel.computeContextScores(sentenceWords, personalBigrams)

        val isKnownDictWord = symSpell.containsExact(lower)
        val isKnownPersonalWord = personalWords.containsKey(lower)
        val isKnownWord = isKnownDictWord || isKnownPersonalWord

        // Gather prefix completions from both base trie and personal dictionary
        val rawPrefixHits = queryCombinedPrefixes(lower, personalWords)
        val strictCompletions = rawPrefixHits
            .filter { it.lower != lower }
            .sortedByDescending { item ->
                val ctxBoost = contextScores[item.lower] ?: 0.0
                val pFreq = personalWords[item.lower]?.frequency ?: 0
                val personalBonus = (pFreq * 4.5).coerceAtMost(45.0)
                val extraLen = (item.lower.length - lower.length).coerceAtLeast(1)
                val concisenessBonus = 4.0 / (1.0 + extraLen * 0.35)
                item.weight + ctxBoost * 0.9 + personalBonus + concisenessBonus
            }

        val exactTypo = if (!isKnownWord) nonWordTypos[lower] else null

        // Case 1: Correctly spelled word (or learned personal word) -> NEVER aggressively autocorrect!
        if (isKnownWord) {
            val formattedOrdered = ArrayList<String>(4)
            val seen = HashSet<String>(8)

            fun addUnique(rawWord: String) {
                val formatted = applyCase(rawWord, isCapitalized, lower)
                val key = formatted.lowercase()
                if (seen.add(key)) {
                    formattedOrdered.add(formatted)
                }
            }

            // Offer contraction alternative first if contextual/relevant (e.g. "its" -> "it's", "ill" -> "I'll")
            contractionAlternatives[lower]?.let { addUnique(it) }

            // Prioritize useful completions / inflections over echoing the exact typed word
            for (completion in strictCompletions) {
                if (formattedOrdered.size >= 3) break
                addUnique(completion.word)
            }

            // If still < 3 useful alternatives, include canonical/neighbor alternatives before exact echo
            if (formattedOrdered.size < 3 && lower.length >= 3) {
                val personalFreqMap = personalWords.mapValues { it.value.frequency }
                val neighbors = symSpell.lookup(
                    inputLower = lower,
                    maxSuggestions = 4,
                    personalWords = personalFreqMap,
                    contextBoosts = contextScores,
                ).filter { it.editDistance == 1 && !it.word.equals(lower, ignoreCase = true) }
                for (n in neighbors) {
                    if (formattedOrdered.size >= 3) break
                    addUnique(n.word)
                }
            }

            // Include the canonical word itself only as a fallback when < 3 alternatives exist
            if (formattedOrdered.size < 3) {
                val canonical = personalWords[lower]?.displayWord ?: symSpell.canonicalFor(lower) ?: token
                addUnique(canonical)
            }

            val state = if (strictCompletions.isNotEmpty() || contractionAlternatives.containsKey(lower)) {
                EnglishWordState.COMPLETED_WITH_ALTERNATIVES
            } else {
                EnglishWordState.CORRECT_WORD
            }

            return EnglishResult(
                candidates = formattedOrdered.take(3),
                autoCorrect = null,
                wordState = state,
            )
        }

        // Case 2: Non-word token that matches a high-confidence contraction/shorthand typo (e.g. "im", "dont", "teh")
        if (exactTypo != null) {
            val formattedOrdered = ArrayList<String>(4)
            val seen = HashSet<String>(8)

            fun addUnique(rawWord: String) {
                val formatted = applyCase(rawWord, isCapitalized, lower)
                if (seen.add(formatted.lowercase())) {
                    formattedOrdered.add(formatted)
                }
            }

            addUnique(exactTypo)
            for (completion in strictCompletions) {
                if (formattedOrdered.size >= 3) break
                addUnique(completion.word)
            }
            if (formattedOrdered.size < 3) {
                val personalFreqMap = personalWords.mapValues { it.value.frequency }
                val fuzzy = symSpell.lookup(lower, maxSuggestions = 4, personalWords = personalFreqMap, contextBoosts = contextScores)
                for (cand in fuzzy) {
                    if (formattedOrdered.size >= 3) break
                    addUnique(cand.word)
                }
            }

            val autoCommit = if (autoCorrectEnabled) formattedOrdered.firstOrNull() else null
            return EnglishResult(
                candidates = formattedOrdered.take(3),
                autoCorrect = autoCommit,
                wordState = EnglishWordState.MISSPELLED,
            )
        }

        // Case 3: Incomplete prefix with valid vocabulary / personal completions (e.g. "sug", "def", "tomor")
        if (strictCompletions.isNotEmpty()) {
            val formattedOrdered = ArrayList<String>(3)
            val seen = HashSet<String>(6)
            for (completion in strictCompletions) {
                if (formattedOrdered.size >= 3) break
                val formatted = applyCase(completion.word, isCapitalized, lower)
                if (seen.add(formatted.lowercase())) {
                    formattedOrdered.add(formatted)
                }
            }
            // Only fill remaining slots via SymSpell if fewer than 3 prefix completions exist
            if (formattedOrdered.size < 3 && lower.length >= 3) {
                val personalFreqMap = personalWords.mapValues { it.value.frequency }
                val fuzzy = symSpell.lookup(lower, maxSuggestions = 4, personalWords = personalFreqMap, contextBoosts = contextScores)
                for (cand in fuzzy) {
                    if (formattedOrdered.size >= 3) break
                    val formatted = applyCase(cand.word, isCapitalized, lower)
                    if (seen.add(formatted.lowercase())) {
                        formattedOrdered.add(formatted)
                    }
                }
            }
            return EnglishResult(
                candidates = formattedOrdered.take(3),
                autoCorrect = null,
                wordState = EnglishWordState.INCOMPLETE,
            )
        }

        // Case 4: Misspelled word (no valid prefix completions -> SymSpell lookup)
        val personalFreqMap = personalWords.mapValues { it.value.frequency }
        val spellCandidates = if (lower.length >= 2) {
            symSpell.lookup(
                inputLower = lower,
                maxSuggestions = 5,
                personalWords = personalFreqMap,
                contextBoosts = contextScores,
            )
        } else {
            emptyList()
        }

        if (spellCandidates.isNotEmpty()) {
            val formattedOrdered = ArrayList<String>(4)
            val seen = HashSet<String>(8)

            fun addUnique(rawWord: String) {
                val formatted = applyCase(rawWord, isCapitalized, lower)
                if (seen.add(formatted.lowercase())) {
                    formattedOrdered.add(formatted)
                }
            }

            for (cand in spellCandidates) {
                if (formattedOrdered.size >= 3) break
                addUnique(cand.word)
            }

            // Fill remaining slots with morphological / prefix relatives of top correction
            if (formattedOrdered.size < 3) {
                val topLower = spellCandidates.first().word.lowercase()
                val relatedPrefix = queryCombinedPrefixes(topLower.take(4.coerceAtMost(topLower.length)), personalWords)
                    .filter { it.lower != topLower }
                    .sortedByDescending { it.weight + (contextScores[it.lower] ?: 0.0) }
                for (rel in relatedPrefix) {
                    if (formattedOrdered.size >= 3) break
                    addUnique(rel.word)
                }
            }

            // Raw token only as last-resort 3rd option if still < 3 candidates
            if (formattedOrdered.size < 3 && seen.add(token.lowercase())) {
                formattedOrdered.add(token)
            }

            val topCorrection = formattedOrdered.firstOrNull()
            val shouldAutoCorrect = autoCorrectEnabled && topCorrection != null && (
                spellCandidates.first().editDistance == 1 ||
                    (lower.length >= 5 && spellCandidates.first().editDistance == 2 && spellCandidates.first().frequency >= 65)
                )

            return EnglishResult(
                candidates = formattedOrdered.take(3),
                autoCorrect = if (shouldAutoCorrect) topCorrection else null,
                wordState = EnglishWordState.MISSPELLED,
            )
        }

        // Case 5: Unknown OOV / custom proper name (preserve raw token without autocorrecting)
        return EnglishResult(
            candidates = listOf(token),
            autoCorrect = null,
            wordState = EnglishWordState.INCOMPLETE,
        )
    }

    private fun queryCombinedPrefixes(
        prefixLower: String,
        personalWords: Map<String, PersonalWordEntry>,
    ): List<WeightedWord> {
        val merged = HashMap<String, WeightedWord>(32)

        var node: TrieNode? = trieRoot
        for (ch in prefixLower) {
            node = node?.children?.get(ch)
            if (node == null) break
        }
        if (node != null) {
            fun dfs(cur: TrieNode) {
                val w = cur.fullWord
                if (w != null) {
                    val wl = w.lowercase()
                    merged[wl] = WeightedWord(w, wl, cur.wordWeight)
                }
                for (child in cur.children.values) {
                    dfs(child)
                }
            }
            dfs(node)
        }

        if (personalWords.isNotEmpty()) {
            for ((pLower, pEntry) in personalWords) {
                if (pLower.startsWith(prefixLower)) {
                    val existing = merged[pLower]
                    val boostedWeight = (existing?.weight ?: 74) + (pEntry.frequency * 4).coerceAtMost(30)
                    val display = existing?.word ?: pEntry.displayWord
                    merged[pLower] = WeightedWord(display, pLower, boostedWeight)
                }
            }
        }

        return merged.values.toList()
    }

    private fun loadVocabulary(): List<WeightedWord> {
        val stream = EnglishSuggestionEngine::class.java.classLoader?.getResourceAsStream("english_vocab.txt")
            ?: return fallbackCoreVocabulary()
        val dedup = LinkedHashMap<String, WeightedWord>(4096)
        stream.bufferedReader().useLines { lines ->
            for (raw in lines) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val comma = line.lastIndexOf(',')
                if (comma <= 0 || comma >= line.lastIndex) continue
                val word = line.substring(0, comma).trim()
                val weight = line.substring(comma + 1).trim().toIntOrNull() ?: continue
                if (word.isEmpty()) continue
                val lower = word.lowercase()
                val existing = dedup[lower]
                if (existing == null || weight > existing.weight) {
                    dedup[lower] = WeightedWord(word, lower, weight)
                }
            }
        }
        return if (dedup.isNotEmpty()) dedup.values.toList() else fallbackCoreVocabulary()
    }

    private fun fallbackCoreVocabulary(): List<WeightedWord> = listOf(
        "the" to 100, "I" to 99, "you" to 99, "to" to 99, "and" to 98, "a" to 98,
        "is" to 97, "in" to 97, "are" to 95, "hello" to 88, "thanks" to 87, "please" to 87,
        "good" to 88, "morning" to 84, "receive" to 79, "definitely" to 79, "suggestion" to 78,
    ).map { (w, freq) -> WeightedWord(w, w.lowercase(), freq) }

    private fun applyCase(word: String, capitalizeFirst: Boolean, rawLower: String): String {
        if (word == "I" || word.startsWith("I'") || word == "I don't know") return word
        // Preserve canonical proper nouns like Monday, English, Dhaka, BornoKey
        if (word.firstOrNull()?.isUpperCase() == true) return word
        return if (capitalizeFirst && rawLower != word.lowercase()) {
            word.replaceFirstChar { it.uppercaseChar() }
        } else {
            word
        }
    }
}
