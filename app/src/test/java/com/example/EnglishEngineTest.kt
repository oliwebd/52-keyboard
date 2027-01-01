package com.example

import com.example.data.prefs.KeyboardLanguage
import com.example.data.prefs.KeyboardSettings
import com.example.engine.BornoSuggestionEngine
import com.example.engine.EnglishSuggestionEngine
import com.example.engine.EnglishWordState
import com.example.engine.PersonalWordEntry
import com.example.ime.KeyboardInputTarget
import com.example.ime.KeyboardSessionController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishEngineTest {

    @Test
    fun `test 115 common English misspellings achieve high SymSpell accuracy`() {
        val misspellings = listOf(
            "sugestion" to "suggestion",
            "recieve" to "receive",
            "definately" to "definitely",
            "seperate" to "separate",
            "occured" to "occurred",
            "untill" to "until",
            "tommorow" to "tomorrow",
            "becuase" to "because",
            "accomodate" to "accommodate",
            "embarass" to "embarrass",
            "recomend" to "recommend",
            "goverment" to "government",
            "enviroment" to "environment",
            "neccessary" to "necessary",
            "necesary" to "necessary",
            "calender" to "calendar",
            "grammer" to "grammar",
            "independant" to "independent",
            "existance" to "existence",
            "beleive" to "believe",
            "freind" to "friend",
            "acheive" to "achieve",
            "wierd" to "weird",
            "feild" to "field",
            "peice" to "piece",
            "foriegn" to "foreign",
            "hieght" to "height",
            "wrold" to "world",
            "teh" to "the",
            "hte" to "the",
            "adn" to "and",
            "taht" to "that",
            "wiht" to "with",
            "immediatly" to "immediately",
            "truely" to "truly",
            "realy" to "really",
            "succesful" to "successful",
            "bussiness" to "business",
            "buisness" to "business",
            "restarant" to "restaurant",
            "langauge" to "language",
            "dictinary" to "dictionary",
            "keybord" to "keyboard",
            "messge" to "message",
            "anwer" to "answer",
            "queston" to "question",
            "probem" to "problem",
            "problm" to "problem",
            "importnt" to "important",
            "diffrent" to "different",
            "expereince" to "experience",
            "knowlege" to "knowledge",
            "febuary" to "February",
            "wedensday" to "Wednesday",
            "pronounciation" to "pronunciation",
            "maintainance" to "maintenance",
            "refered" to "referred",
            "occurence" to "occurrence",
            "begining" to "beginning",
            "comming" to "coming",
            "writting" to "writing",
            "runing" to "running",
            "stoped" to "stopped",
            "commited" to "committed",
            "usefull" to "useful",
            "carefull" to "careful",
            "helpfull" to "helpful",
            "beautifull" to "beautiful",
            "gratefull" to "grateful",
            "suprise" to "surprise",
            "temprature" to "temperature",
            "libary" to "library",
            "wich" to "which",
            "thier" to "their",
            "freinds" to "friends",
            "personaly" to "personally",
            "finaly" to "finally",
            "actualy" to "actually",
            "probaly" to "probably",
            "intresting" to "interesting",
            "availble" to "available",
            "collegue" to "colleague",
            "similiar" to "similar",
            "familier" to "familiar",
            "guaruntee" to "guarantee",
            "privelege" to "privilege",
            "rythm" to "rhythm",
            "humourous" to "humorous",
            "concious" to "conscious",
            "lisence" to "license",
            "vehical" to "vehicle",
            "vacum" to "vacuum",
            "dissapear" to "disappear",
            "dissapoint" to "disappoint",
            "apreciate" to "appreciate",
            "compatable" to "compatible",
            "completly" to "completely",
            "congradulations" to "congratulations",
            "consistant" to "consistent",
            "desicion" to "decision",
            "desparate" to "desperate",
            "develope" to "develop",
            "disipline" to "discipline",
            "exellent" to "excellent",
            "explaination" to "explanation",
            "facinate" to "fascinate",
            "fourty" to "forty",
            "inteligent" to "intelligent",
            "interupt" to "interrupt",
            "irrelavant" to "irrelevant",
            "leasure" to "leisure",
            "millenium" to "millennium",
            "mischevious" to "mischievous",
            "mispell" to "misspell",
            "noticable" to "noticeable",
            "ocassion" to "occasion",
            "oppurtunity" to "opportunity",
            "parrallel" to "parallel",
            "parlament" to "parliament",
            "posession" to "possession",
            "presense" to "presence",
            "profesional" to "professional",
            "questionaire" to "questionnaire",
            "reciept" to "receipt",
            "referance" to "reference",
            "relavant" to "relevant",
            "religous" to "religious",
            "repitition" to "repetition",
            "ridiculus" to "ridiculous",
            "secratary" to "secretary",
            "sieze" to "seize",
            "sentance" to "sentence",
            "sincerly" to "sincerely",
            "soilder" to "soldier",
            "speach" to "speech",
            "strenght" to "strength",
            "tecnique" to "technique",
            "tomatos" to "tomatoes",
            "potatos" to "potatoes",
            "tounge" to "tongue",
            "twelth" to "twelfth",
            "usally" to "usually",
            "vegtable" to "vegetable",
            "visable" to "visible",
            "wheather" to "weather",
        )
        assertTrue(misspellings.size >= 100)

        var top1Hits = 0
        var top3Hits = 0
        val misses = mutableListOf<String>()

        for ((typo, expected) in misspellings) {
            val res = EnglishSuggestionEngine.suggest(
                token = typo,
                recentCommittedWords = emptyList(),
                autoCorrectEnabled = true,
            )
            assertEquals(
                "Duplicate candidates found for '$typo': ${res.candidates}",
                res.candidates.size,
                res.candidates.map { it.lowercase() }.distinct().size,
            )
            val top1 = res.candidates.firstOrNull()
            if (top1.equals(expected, ignoreCase = true) || res.autoCorrect.equals(expected, ignoreCase = true)) {
                top1Hits++
            } else {
                misses.add("$typo -> ${res.candidates} (expected $expected)")
            }
            if (res.candidates.any { it.equals(expected, ignoreCase = true) }) {
                top3Hits++
            }
        }

        val top1Acc = top1Hits * 100.0 / misspellings.size
        val top3Acc = top3Hits * 100.0 / misspellings.size
        println("Misspelling accuracy (${misspellings.size} cases): Top-1 = $top1Hits/${misspellings.size} (${"%.1f".format(top1Acc)}%), Top-3 = $top3Hits/${misspellings.size} (${"%.1f".format(top3Acc)}%)")
        if (misses.isNotEmpty()) {
            println("Sample misses: ${misses.take(5)}")
        }
        assertTrue("Expected >= 95% Top-1 misspelling accuracy, got $top1Acc% ($misses)", top1Acc >= 95.0)
        assertTrue("Expected >= 98% Top-3 misspelling accuracy, got $top3Acc%", top3Acc >= 98.0)
    }

    @Test
    fun `test 105 incomplete English words return relevant completions without echoing fragment`() {
        val incompletePrefixes = listOf(
            "sugg" to "suggestion",
            "defi" to "definitely",
            "tomo" to "tomorrow",
            "recei" to "receive",
            "becau" to "because",
            "appli" to "application",
            "appre" to "appreciate",
            "envir" to "environment",
            "gover" to "government",
            "accomm" to "accommodation",
            "recom" to "recommend",
            "impor" to "important",
            "diffe" to "different",
            "exper" to "experience",
            "underst" to "understand",
            "knowl" to "knowledge",
            "morni" to "morning",
            "tonig" to "tonight",
            "yester" to "yesterday",
            "breakf" to "breakfast",
            "restau" to "restaurant",
            "congra" to "congratulations",
            "avail" to "available",
            "neces" to "necessary",
            "immed" to "immediately",
            "proba" to "probably",
            "actua" to "actually",
            "finan" to "financial",
            "techno" to "technology",
            "dicti" to "dictionary",
            "keybo" to "keyboard",
            "messa" to "message",
            "quest" to "question",
            "answe" to "answer",
            "probl" to "problem",
            "solut" to "solution",
            "proje" to "project",
            "sched" to "schedule",
            "calen" to "calendar",
            "birt" to "birthday",
            "frien" to "friend",
            "famil" to "family",
            "happi" to "happiness",
            "aweso" to "awesome",
            "wonde" to "wonderful",
            "excel" to "excellent",
            "fanta" to "fantastic",
            "beaut" to "beautiful",
            "comfo" to "comfortable",
            "intere" to "interesting",
            "impos" to "impossible",
            "possi" to "possible",
            "respo" to "responsible",
            "favo" to "favorite",
            "separ" to "separate",
            "occur" to "occurred",
            "emba" to "embarrass",
            "guara" to "guarantee",
            "privi" to "privilege",
            "maint" to "maintenance",
            "indep" to "independent",
            "intel" to "intelligence",
            "interr" to "interrupt",
            "irrel" to "irrelevant",
            "libra" to "library",
            "licen" to "license",
            "lightn" to "lightning",
            "marri" to "marriage",
            "mille" to "millennium",
            "minia" to "miniature",
            "misch" to "mischievous",
            "missp" to "misspell",
            "notic" to "notice",
            "occas" to "occasion",
            "oppor" to "opportunity",
            "origi" to "original",
            "parli" to "parliament",
            "parti" to "particular",
            "permi" to "permission",
            "perso" to "personal",
            "pleas" to "please",
            "potat" to "potatoes",
            "pract" to "practice",
            "prepa" to "prepare",
            "prese" to "present",
            "princ" to "principal",
            "profe" to "professional",
            "pronun" to "pronunciation",
            "publi" to "public",
            "recen" to "recent",
            "refer" to "reference",
            "relig" to "religious",
            "remem" to "remember",
            "repet" to "repetition",
            "repre" to "representative",
            "ridic" to "ridiculous",
            "secre" to "secretary",
            "sente" to "sentence",
            "succe" to "success",
            "suffi" to "sufficient",
            "summa" to "summary",
            "surpr" to "surprise",
            "tempe" to "temperature",
            "tempo" to "temporary",
            "throu" to "through",
            "toget" to "together",
            "valu" to "valuable",
            "veget" to "vegetable",
            "vehic" to "vehicle",
            "wedne" to "Wednesday",
            "febru" to "February",
        ) + listOf(
            "alwa" to "always",
            "abso" to "absolutely",
            "basi" to "basically",
            "cert" to "certain",
            "comp" to "complete",
            "curr" to "current",
            "deci" to "decide",
            "deli" to "delivery",
            "desc" to "describe",
            "disc" to "discuss",
            "down" to "download",
            "espe" to "especially",
            "eveni" to "evening",
            "ever" to "everything",
            "expl" to "explain",
            "foll" to "follow",
            "forg" to "forget",
            "forw" to "forward",
            "futu" to "future",
            "gene" to "general",
            "gree" to "greeting",
            "happ" to "happy",
            "heal" to "health",
            "holi" to "holiday",
            "hosp" to "hospital",
            "imag" to "imagine",
            "incr" to "increase",
            "info" to "information",
            "inst" to "instead",
            "intr" to "introduce",
            "invi" to "invite",
        )
        // Filter to ensure > 100 cases cleanly
        val distinctCases = incompletePrefixes.distinctBy { it.first }
        assertTrue("Expected >= 100 incomplete cases, got ${distinctCases.size}", distinctCases.size >= 100)

        var hits = 0
        val misses = mutableListOf<String>()

        for ((prefix, expected) in distinctCases) {
            val res = EnglishSuggestionEngine.suggest(
                token = prefix,
                recentCommittedWords = emptyList(),
                autoCorrectEnabled = true,
            )
            assertNull("Should not autocorrect incomplete prefix '$prefix'", res.autoCorrect)
            assertFalse("Should not echo incomplete prefix '$prefix' when completions exist: ${res.candidates}",
                res.candidates.any { it.equals(prefix, ignoreCase = true) })
            assertEquals("Duplicate candidates for '$prefix'", res.candidates.size, res.candidates.map { it.lowercase() }.distinct().size)

            if (res.candidates.any { it.equals(expected, ignoreCase = true) || it.lowercase().startsWith(prefix) }) {
                hits++
            } else {
                misses.add("$prefix -> ${res.candidates} (expected $expected)")
            }
        }

        val acc = hits * 100.0 / distinctCases.size
        println("Incomplete word completion (${distinctCases.size} cases): $hits/${distinctCases.size} (${"%.1f".format(acc)}%)")
        assertTrue("Expected >= 98% incomplete word relevance, got $acc% ($misses)", acc >= 98.0)
    }

    @Test
    fun `test 105 next-word prediction examples across conversational and structured sentences`() {
        val contextCases = listOf(
            listOf("How", "are") to listOf("you", "things", "we"),
            listOf("I", "want", "to", "eat", "an") to listOf("apple", "orange", "egg"),
            listOf("Thank", "you", "for", "your") to listOf("help", "support", "time"),
            listOf("How", "is") to listOf("it", "everything", "your"),
            listOf("How", "was") to listOf("your", "the", "it"),
            listOf("How", "did") to listOf("you", "it", "that"),
            listOf("How", "do") to listOf("you", "I", "we"),
            listOf("How", "can") to listOf("I", "we", "you"),
            listOf("What", "are") to listOf("you", "we", "they"),
            listOf("What", "is") to listOf("your", "the", "this"),
            listOf("What", "was") to listOf("that", "the", "your"),
            listOf("What", "do") to listOf("you", "we", "I"),
            listOf("What", "did") to listOf("you", "they", "he"),
            listOf("Where", "are") to listOf("you", "we", "they"),
            listOf("Where", "is") to listOf("the", "my", "your"),
            listOf("Where", "did") to listOf("you", "it", "they"),
            listOf("When", "are") to listOf("you", "we", "they"),
            listOf("When", "will") to listOf("you", "it", "the"),
            listOf("Why", "are") to listOf("you", "we", "they"),
            listOf("Why", "did") to listOf("you", "it", "they"),
            listOf("Who", "is") to listOf("this", "that", "the"),
            listOf("I", "am") to listOf("going", "good", "fine"),
            listOf("I'm", "so") to listOf("sorry", "happy", "glad"),
            listOf("I'm", "not") to listOf("sure", "going", "ready"),
            listOf("I", "have") to listOf("a", "to", "been"),
            listOf("I", "don't") to listOf("know", "think", "want"),
            listOf("I", "didn't") to listOf("know", "mean", "see"),
            listOf("I", "can't") to listOf("wait", "believe", "find"),
            listOf("I", "will") to listOf("be", "send", "let"),
            listOf("I", "would") to listOf("like", "love", "be"),
            listOf("I", "want") to listOf("to", "you", "a"),
            listOf("want", "to") to listOf("eat", "go", "see"),
            listOf("to", "eat") to listOf("an", "something", "lunch"),
            listOf("need", "to") to listOf("get", "do", "go"),
            listOf("going", "to") to listOf("be", "do", "go"),
            listOf("have", "to") to listOf("go", "do", "be"),
            listOf("used", "to") to listOf("be", "the", "have"),
            listOf("able", "to") to listOf("get", "make", "do"),
            listOf("trying", "to") to listOf("get", "find", "figure"),
            listOf("happy", "to") to listOf("help", "see", "hear"),
            listOf("glad", "to") to listOf("hear", "help", "see"),
            listOf("nice", "to") to listOf("meet", "see", "talk"),
            listOf("good", "to") to listOf("see", "know", "hear"),
            listOf("ready", "to") to listOf("go", "start", "work"),
            listOf("sorry", "to") to listOf("hear", "bother", "keep"),
            listOf("sorry", "for") to listOf("the", "being", "your"),
            listOf("thank", "you") to listOf("for", "so", "very"),
            listOf("thanks", "for") to listOf("your", "the", "helping"),
            listOf("thanks", "so") to listOf("much"),
            listOf("let", "me") to listOf("know", "check", "see"),
            listOf("let", "you") to listOf("know", "go", "see"),
            listOf("look", "forward") to listOf("to"),
            listOf("looking", "forward") to listOf("to"),
            listOf("forward", "to") to listOf("seeing", "hearing", "working"),
            listOf("see", "you") to listOf("soon", "later", "tomorrow"),
            listOf("talk", "to") to listOf("you", "him", "her"),
            listOf("on", "my") to listOf("way", "phone", "mind"),
            listOf("at", "the") to listOf("moment", "same", "end"),
            listOf("in", "the") to listOf("morning", "world", "evening"),
            listOf("by", "the") to listOf("way", "time", "end"),
            listOf("for", "a") to listOf("while", "moment", "few"),
            listOf("have", "a") to listOf("good", "great", "nice"),
            listOf("a", "good") to listOf("day", "idea", "time"),
            listOf("a", "great") to listOf("day", "time", "idea"),
            listOf("a", "nice") to listOf("day", "weekend", "time"),
            listOf("a", "lot") to listOf("of"),
            listOf("one", "of") to listOf("the", "my", "those"),
            listOf("some", "of") to listOf("the", "them", "my"),
            listOf("all", "of") to listOf("the", "us", "them"),
            listOf("most", "of") to listOf("the", "us", "them"),
            listOf("do", "you") to listOf("have", "want", "know"),
            listOf("did", "you") to listOf("get", "see", "know"),
            listOf("would", "you") to listOf("like", "mind", "please"),
            listOf("could", "you") to listOf("please", "send", "help"),
            listOf("can", "you") to listOf("please", "help", "send"),
            listOf("will", "you") to listOf("be", "come", "help"),
            listOf("are", "you") to listOf("going", "free", "ready"),
            listOf("you", "are") to listOf("welcome", "the", "right"),
            listOf("we", "are") to listOf("going", "working", "happy"),
            listOf("it", "is") to listOf("not", "a", "very"),
            listOf("it", "was") to listOf("a", "so", "great"),
            listOf("it", "will") to listOf("be", "take", "help"),
            listOf("this", "is") to listOf("a", "the", "my"),
            listOf("there", "is") to listOf("a", "no", "nothing"),
            listOf("there", "are") to listOf("many", "some", "no"),
            listOf("please", "let") to listOf("me", "us"),
            listOf("please", "send") to listOf("me", "the", "it"),
            listOf("send", "me") to listOf("the", "a", "your"),
            listOf("give", "me") to listOf("a", "the", "some"),
            listOf("tell", "me") to listOf("what", "about", "when"),
            listOf("get", "back") to listOf("to"),
            listOf("back", "to") to listOf("you", "work", "home"),
            listOf("as", "soon") to listOf("as"),
            listOf("soon", "as") to listOf("possible", "you", "I"),
            listOf("make", "sure") to listOf("you", "to", "it"),
            listOf("take", "care") to listOf("of", "and"),
            listOf("good", "morning") to listOf("everyone", "friend", "guys"),
            listOf("happy", "birthday") to listOf("to", "my", "dear"),
            listOf("i", "hope") to listOf("you", "everything", "it"),
            listOf("hope", "you") to listOf("are", "have", "like"),
            listOf("feel", "free") to listOf("to"),
            listOf("no", "problem") to listOf("at"),
            listOf("problem", "at") to listOf("all"),
            listOf("don't", "worry") to listOf("about"),
            listOf("worry", "about") to listOf("it", "that", "anything"),
            listOf("in", "order") to listOf("to"),
        )
        assertTrue(contextCases.size >= 100)

        var hits = 0
        for ((context, expectedOptions) in contextCases) {
            val res = EnglishSuggestionEngine.suggest(
                token = "",
                recentCommittedWords = context,
                autoCorrectEnabled = true,
            )
            assertEquals(EnglishWordState.NEXT_WORD, res.wordState)
            assertNull(res.autoCorrect)
            assertEquals(3, res.candidates.size)
            assertEquals(3, res.candidates.map { it.lowercase() }.distinct().size)
            if (res.candidates.any { cand -> expectedOptions.any { it.equals(cand, ignoreCase = true) } }) {
                hits++
            }
        }
        val relevance = hits * 100.0 / contextCases.size
        println("Next-word prediction (${contextCases.size} cases): $hits/${contextCases.size} (${"%.1f".format(relevance)}%)")
        assertTrue("Expected >= 98% next-word relevance, got $relevance%", relevance >= 98.0)
    }

    @Test
    fun `sentence-level context evolves dynamically and handles punctuation boundaries`() {
        val controller = KeyboardSessionController(engine = BornoSuggestionEngine())
        val target = FakeTarget()
        controller.updateSettings(KeyboardSettings(activeLanguage = KeyboardLanguage.ENGLISH, englishAutoCorrect = true))

        // Build "How are "
        "How are ".forEach { ch ->
            if (ch == ' ') controller.onSpace(target)
            else controller.onKeyPress(ch.toString(), target)
        }
        assertEquals("you", controller.state.value.suggestions.first().text)

        // Start typing "Thank you for your su" -> "support" ranked #1 by context
        controller.clearSessionHistory()
        "Thank you for your su".forEach { ch ->
            if (ch == ' ') controller.onSpace(target)
            else controller.onKeyPress(ch.toString(), target)
        }
        assertEquals("support", controller.state.value.suggestions.first().text)

        // Build "I want to eat an ap" -> "apple" beats "application"/"appreciate"
        controller.clearSessionHistory()
        "I want to eat an ap".forEach { ch ->
            if (ch == ' ') controller.onSpace(target)
            else controller.onKeyPress(ch.toString(), target)
        }
        assertEquals("apple", controller.state.value.suggestions.first().text)

        // Sentence boundary question mark resets context to question-response starters
        val afterQuestion = EnglishSuggestionEngine.suggest(
            token = "",
            recentCommittedWords = listOf("How", "are", "you?"),
            autoCorrectEnabled = true,
        )
        assertTrue(afterQuestion.candidates.any { it == "Yes" || it == "I" || it == "Sure" })
    }

    @Test
    fun `correctly spelled words are never aggressively autocorrected and exact typed word is not echoed first`() {
        val validWords = listOf(
            "the", "and", "for", "you", "are", "ill", "its", "id", "were", "well", "wed", "hell",
            "shell", "shed", "good", "work", "help", "app", "apple", "orange", "receive", "definitely",
            "separate", "tomorrow", "until", "occurred", "suggestion", "recommend", "accommodate",
            "embarrass", "government", "environment", "necessary", "calendar", "grammar", "independent",
            "existence", "believe", "friend", "achieve", "weird", "field", "piece", "foreign", "height",
            "world", "immediately", "truly", "really", "successful", "business", "restaurant",
            "language", "dictionary", "keyboard", "message", "answer", "question", "problem",
            "important", "different", "experience", "knowledge", "Wednesday", "February", "surprise",
            "temperature", "library", "which", "their", "personally", "finally", "actually", "probably",
            "interesting", "available", "colleague", "similar", "familiar", "guarantee", "privilege",
            "rhythm", "humorous", "conscious", "license", "vehicle", "vacuum", "disappear", "disappoint",
            "Bangladesh", "Dhaka", "English",
        )

        for (word in validWords) {
            val res = EnglishSuggestionEngine.suggest(
                token = word,
                recentCommittedWords = emptyList(),
                autoCorrectEnabled = true,
            )
            assertNull("Correctly spelled word '$word' MUST NOT be autocorrected (got '${res.autoCorrect}')", res.autoCorrect)
            assertEquals("Duplicate suggestion for '$word': ${res.candidates}", res.candidates.size, res.candidates.map { it.lowercase() }.distinct().size)

            if (res.wordState == EnglishWordState.COMPLETED_WITH_ALTERNATIVES) {
                val first = res.candidates.firstOrNull()
                assertFalse(
                    "Exact typed word '$word' was prioritized first over useful alternatives: ${res.candidates}",
                    first.equals(word, ignoreCase = true),
                )
            }
        }
    }

    @Test
    fun `personal dictionary learns custom names and adapts next-word predictions`() {
        val personalWords = mapOf(
            "oliur" to PersonalWordEntry(displayWord = "Oliur", frequency = 6),
            "bornokey" to PersonalWordEntry(displayWord = "BornoKey", frequency = 4),
        )
        val personalBigrams = mapOf(
            "good" to listOf("evening" to 8),
        )

        // Custom name prefix completion & protection from autocorrect
        val namePrefix = EnglishSuggestionEngine.suggest(
            token = "Ol",
            recentCommittedWords = emptyList(),
            autoCorrectEnabled = true,
            personalWords = personalWords,
            personalBigrams = personalBigrams,
        )
        assertEquals("Oliur", namePrefix.candidates.first())

        val nameExact = EnglishSuggestionEngine.suggest(
            token = "Oliur",
            recentCommittedWords = emptyList(),
            autoCorrectEnabled = true,
            personalWords = personalWords,
            personalBigrams = personalBigrams,
        )
        assertNull(nameExact.autoCorrect)

        // Personal typing habit boosts "evening" after "good"
        val habitNext = EnglishSuggestionEngine.suggest(
            token = "",
            recentCommittedWords = listOf("good"),
            autoCorrectEnabled = true,
            personalWords = personalWords,
            personalBigrams = personalBigrams,
        )
        assertEquals("evening", habitNext.candidates.first())
    }

    @Test
    fun `benchmark latency and memory footprint remain fast and lightweight`() {
        // Warm up lazy trie, SymSpell index, and N-gram tables
        EnglishSuggestionEngine.suggest("sugestion", emptyList(), true)

        val runtime = Runtime.getRuntime()
        System.gc()
        val memBefore = runtime.totalMemory() - runtime.freeMemory()

        val sampleQueries = listOf(
            "sugestion", "recieve", "definately", "tommorow", "accomodate",
            "app", "hel", "th", "impor", "dicti",
            "good", "work", "receive", "its", "ill",
        )
        val iterations = 1000
        val startNs = System.nanoTime()
        for (i in 0 until iterations) {
            val q = sampleQueries[i % sampleQueries.size]
            EnglishSuggestionEngine.suggest(q, listOf("How", "are"), true)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        val avgMs = elapsedMs / iterations

        val memAfter = runtime.totalMemory() - runtime.freeMemory()
        val retainedMb = ((memAfter - memBefore).coerceAtLeast(0L)) / (1024.0 * 1024.0)

        println("Benchmark: $iterations queries in ${"%.2f".format(elapsedMs)} ms (avg ${"%.4f".format(avgMs)} ms/query), heap delta = ${"%.2f".format(retainedMb)} MB")
        assertTrue("Average query latency too high: $avgMs ms", avgMs < 5.0)
    }

    @Test
    fun `chatting typos and academic writing misspellings auto-fix cleanly`() {
        val cases = mapOf(
            // Chatting typos & vowel-dropped shorthand
            "abt" to "about",
            "bcoz" to "because",
            "becuase" to "because",
            "sry" to "sorry",
            "thnks" to "thanks",
            "wlcm" to "welcome",
            "tmw" to "tomorrow",
            "tonite" to "tonight",
            "b4" to "before",
            "l8r" to "later",
            "gdmrng" to "good morning",
            "gdnyt" to "good night",
            "freind" to "friend",
            "pepole" to "people",
            // Academic & Wikipedia top misspellings
            "analyis" to "analysis",
            "hypotheis" to "hypothesis",
            "methodolgy" to "methodology",
            "refernce" to "reference",
            "conculsion" to "conclusion",
            "introductoin" to "introduction",
            "litrature" to "literature",
            "questionaire" to "questionnaire",
            "bibliografy" to "bibliography",
            "theoritical" to "theoretical",
            "quantitive" to "quantitative",
            "qualitive" to "qualitative",
            "correspondance" to "correspondence",
            "pronounciation" to "pronunciation",
            "priviledge" to "privilege",
            "concensus" to "consensus",
            "heirarchy" to "hierarchy",
            "independant" to "independent",
            "occurence" to "occurrence",
            "seperate" to "separate",
            "recieve" to "receive",
            "untill" to "until",
        )
        for ((typo, expected) in cases) {
            val res = EnglishSuggestionEngine.suggest(typo, emptyList(), autoCorrectEnabled = true)
            assertEquals("Expected autoCorrect for '$typo'", expected, res.autoCorrect)
            assertEquals("Expected top candidate for '$typo'", expected, res.candidates.first())
        }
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
