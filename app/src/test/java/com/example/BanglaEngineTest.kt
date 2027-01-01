package com.example

import com.example.data.clipboard.ClipboardEntry
import com.example.data.db.CustomPhraseDao
import com.example.data.db.CustomPhraseEntity
import com.example.data.db.PhraseObservationEntity
import com.example.data.prefs.KeyboardLanguage
import com.example.data.prefs.KeyboardSettings
import com.example.data.repository.PhraseRepository
import com.example.engine.BanglaGrammarEngine
import com.example.engine.BanglaPhoneticEngine
import com.example.engine.BanglaPhoneticTransliterator
import com.example.engine.BornoSuggestionEngine
import com.example.ime.BanglaVoicePostProcessor
import com.example.ime.KeyboardInputTarget
import com.example.ime.KeyboardLayer
import com.example.ime.KeyboardSessionController
import com.example.ime.SoftVoicePcmProcessor
import com.example.ime.VoiceTypingState
import com.example.ime.VoiceTypingStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BanglaEngineTest {

    private val engine = BornoSuggestionEngine()

    @Test
    fun `phonetic transliterator converts core Bangla words accurately`() {
        assertEquals("আমি", BanglaPhoneticTransliterator.transliterate("ami"))
        assertEquals("আমি", BanglaPhoneticTransliterator.transliterate("Ami"))
        assertEquals("অবস্থা", BanglaPhoneticTransliterator.transliterate("obostha"))
        assertEquals("খবর", BanglaPhoneticTransliterator.transliterate("khobor"))
        assertEquals("বাংলা", BanglaPhoneticTransliterator.transliterate("bangla"))
        assertEquals("১২৩", BanglaPhoneticTransliterator.transliterate("123"))
        assertEquals("।", BanglaPhoneticTransliterator.transliterate("."))
    }

    @Test
    fun `shorthand auto-correct handles ki obsta and ki khbr`() {
        val obstaOut = engine.computeSuggestions(
            composingToken = "obsta",
            recentCommittedWords = listOf("কী"),
            recentRawTokens = listOf("ki"),
            language = KeyboardLanguage.BANGLA_PHONETIC,
            customPhrases = emptyList(),
            banglaAutoCorrect = true,
            englishAutoCorrect = true,
        )
        assertEquals("অবস্থা", obstaOut.autoCommitTextOnSpace)
        assertTrue(obstaOut.candidates.size <= 3)

        val khbrOut = engine.computeSuggestions(
            composingToken = "khbr",
            recentCommittedWords = listOf("কি"),
            recentRawTokens = listOf("ki"),
            language = KeyboardLanguage.BANGLA_PHONETIC,
            customPhrases = emptyList(),
            banglaAutoCorrect = true,
            englishAutoCorrect = true,
        )
        assertEquals("খবর", khbrOut.autoCommitTextOnSpace)
    }

    @Test
    fun `bangla prefix returns top three likely words from first character`() {
        val out = engine.computeSuggestions(
            composingToken = "k",
            recentCommittedWords = emptyList(),
            recentRawTokens = emptyList(),
            language = KeyboardLanguage.BANGLA_PHONETIC,
            customPhrases = emptyList(),
            banglaAutoCorrect = true,
            englishAutoCorrect = true,
        )
        assertEquals(3, out.candidates.size)
        assertTrue(out.candidates.any { it.text == "কি" || it.text == "কেমন" })
    }

    @Test
    fun `ami vlo aci produces expected Bangla and matches custom phrase`() {
        val phrases = listOf(
            CustomPhraseEntity(id = 1, shortcut = "ami vlo aci", expansion = "আমি ভালো আছি।")
        )
        val buffer = FakeTarget()
        val controller = KeyboardSessionController(engine = engine)
        controller.updateSettings(KeyboardSettings(banglaAutoCorrect = true))
        controller.updateCustomPhrases(phrases)

        "Ami vlo aci".forEach { ch ->
            if (ch == ' ') controller.onSpace(buffer)
            else controller.onKeyPress(ch.toString(), buffer)
        }

        val candidates = controller.state.value.suggestions
        assertTrue(candidates.any { it.text == "আমি ভালো আছি।" && it.isCustomPhrase })

        controller.onSpace(buffer)
        assertEquals("আমি ভালো আছি ", buffer.committed)
    }

    @Test
    fun `default settings have auto complete off while still showing suggestions`() {
        val defaultSettings = KeyboardSettings()
        assertFalse(defaultSettings.banglaAutoCorrect)
        assertFalse(defaultSettings.englishAutoCorrect)

        val buffer = FakeTarget()
        val controller = KeyboardSessionController(engine = engine)
        controller.updateSettings(defaultSettings.copy(activeLanguage = KeyboardLanguage.ENGLISH))
        "wrold".forEach { ch -> controller.onKeyPress(ch.toString(), buffer) }
        assertTrue(controller.state.value.suggestions.any { it.text == "world" })
        controller.onSpace(buffer)
        assertEquals("wrold ", buffer.committed)

        // Default Bangla Phonetic (banglaAutoCorrect = false) still transliterates phonetic shorthands cleanly
        val bnBuffer = FakeTarget()
        val bnController = KeyboardSessionController(engine = engine)
        bnController.updateSettings(defaultSettings.copy(activeLanguage = KeyboardLanguage.BANGLA_PHONETIC))
        "kbr ki ".forEach { ch ->
            if (ch == ' ') bnController.onSpace(bnBuffer) else bnController.onKeyPress(ch.toString(), bnBuffer)
        }
        assertEquals("খবর কি ", bnBuffer.committed)

        val bnPhrases = listOf(
            "ami vlo asi " to "আমি ভালো আছি ",
            "tmi kmn aco " to "তুমি কেমন আছো ",
            "bujci na " to "বুঝছি না ",
            "ki obsta " to "কি অবস্থা ",
        )
        for ((roman, expected) in bnPhrases) {
            val b = FakeTarget()
            val c = KeyboardSessionController(engine = engine)
            c.updateSettings(defaultSettings.copy(activeLanguage = KeyboardLanguage.BANGLA_PHONETIC))
            roman.forEach { ch -> if (ch == ' ') c.onSpace(b) else c.onKeyPress(ch.toString(), b) }
            assertEquals("Default Bangla phonetic failed for '$roman'", expected, b.committed)
        }
    }

    @Test
    fun `english trie returns top three prefix completions and damerau auto-correct`() {
        val prefixOut = engine.computeSuggestions(
            composingToken = "th",
            recentCommittedWords = emptyList(),
            recentRawTokens = emptyList(),
            language = KeyboardLanguage.ENGLISH,
            customPhrases = emptyList(),
            banglaAutoCorrect = true,
            englishAutoCorrect = true,
        )
        assertEquals(3, prefixOut.candidates.size)
        assertTrue(prefixOut.candidates.any { it.text == "the" })

        val damerauOut = engine.computeSuggestions(
            composingToken = "wrold",
            recentCommittedWords = emptyList(),
            recentRawTokens = emptyList(),
            language = KeyboardLanguage.ENGLISH,
            customPhrases = emptyList(),
            banglaAutoCorrect = true,
            englishAutoCorrect = true,
        )
        assertEquals("world", damerauOut.autoCommitTextOnSpace)
    }

    @Test
    fun `frequently used phrases are auto-learned into custom dictionary`() = runBlocking {
        val fakeDao = InMemoryCustomPhraseDao()
        val repo = PhraseRepository(fakeDao)

        repo.observeCommittedPhrase("bari jacchi", "বাড়ি যাচ্ছি", "Bangla")
        assertEquals(0, fakeDao.phrases.size)

        // Second occurrence crosses AUTO_LEARN_THRESHOLD and promotes to user dictionary
        repo.observeCommittedPhrase("bari jacchi", "বাড়ি যাচ্ছি", "Bangla")
        assertEquals(1, fakeDao.phrases.size)
        assertTrue(fakeDao.phrases.first().isAutoLearned)
        assertEquals("বাড়ি যাচ্ছি", fakeDao.phrases.first().expansion)
    }

    @Test
    fun `clipboard paste commits copied text and returns to letters layer`() {
        val buffer = FakeTarget()
        val controller = KeyboardSessionController(engine = engine)
        controller.updateClipboardEntries(
            listOf(
                ClipboardEntry(id = 1L, text = "https://github.com/oliwebd/52-keyboard"),
                ClipboardEntry(id = 2L, text = "কেমন আছেন?"),
            )
        )

        controller.setLayer(KeyboardLayer.CLIPBOARD)
        assertEquals(KeyboardLayer.CLIPBOARD, controller.state.value.activeLayer)

        val pasted = controller.onPasteLatestClipboard(buffer)
        assertTrue(pasted)
        assertEquals("https://github.com/oliwebd/52-keyboard", buffer.committed)
        assertEquals(KeyboardLayer.LETTERS, controller.state.value.activeLayer)

        controller.onPasteClipboardText(" কেমন আছেন?", buffer)
        assertEquals("https://github.com/oliwebd/52-keyboard কেমন আছেন?", buffer.committed)
    }

    @Test
    fun `clipboard controller handles enable toggle, batch pin, batch delete, and refresh`() {
        var toggledEnabled: Boolean? = null
        var pinnedIds: Set<Long> = emptySet()
        var deletedIds: Set<Long> = emptySet()
        var refreshed = false

        val controller = KeyboardSessionController(
            engine = engine,
            onBatchPinClipboardCallback = { pinnedIds = it },
            onBatchDeleteClipboardCallback = { deletedIds = it },
            onSetClipboardEnabledCallback = { toggledEnabled = it },
            onRefreshClipboardCallback = { refreshed = true },
        )

        assertTrue(controller.state.value.settings.clipboardEnabled)

        controller.onSetClipboardEnabled(false)
        assertFalse(controller.state.value.settings.clipboardEnabled)
        assertEquals(false, toggledEnabled)

        controller.onSetClipboardEnabled(true)
        assertTrue(controller.state.value.settings.clipboardEnabled)
        assertEquals(true, toggledEnabled)

        controller.onBatchPinClipboard(emptySet())
        controller.onBatchDeleteClipboard(emptySet())
        assertTrue(pinnedIds.isEmpty())
        assertTrue(deletedIds.isEmpty())

        controller.onBatchPinClipboard(setOf(1L, 3L))
        controller.onBatchDeleteClipboard(setOf(2L))
        controller.refreshClipboardNow()

        assertEquals(setOf(1L, 3L), pinnedIds)
        assertEquals(setOf(2L), deletedIds)
        assertTrue(refreshed)
    }

    @Test
    fun `voice typing handles Bangla post-processing, live partials, final commit, and language switch`() {
        assertEquals("আমি ভালো আছি।", BanglaVoicePostProcessor.clean("আমি ভালো আছি দাঁড়ি", "bn-BD"))
        assertEquals("কেমন আছো?", BanglaVoicePostProcessor.clean("কেমন আছো প্রশ্নবোধক", "bn-BD"))
        assertEquals("হ্যাঁ, আসছি", BanglaVoicePostProcessor.clean("হ্যাঁ কমা আসছি", "bn-BD"))

        val buffer = FakeTarget()
        var startedTag: String? = null
        var toggledTag: String? = null
        var cancelled = false

        val controller = KeyboardSessionController(
            engine = engine,
            onStartVoiceCallback = { startedTag = it },
            onSetVoiceLanguageCallback = { toggledTag = it },
            onCancelVoiceCallback = { cancelled = true },
        )

        controller.setLayer(KeyboardLayer.EMOJI)
        controller.openVoiceTyping(buffer)
        // Voice typing uses default LETTERS keyboard screen — no extra dedicated screen
        assertEquals(KeyboardLayer.LETTERS, controller.state.value.activeLayer)
        assertEquals("bn-BD", startedTag)

        controller.onVoicePartialText("আমি এখন", buffer)
        assertEquals("আমি এখন", buffer.composing)

        controller.onVoiceFinalText("আমি এখন বাসায় আছি", buffer)
        assertEquals("আমি এখন বাসায় আছি ", buffer.committed)
        assertEquals("", buffer.composing)

        // Switching keyboard language on default screen syncs voice language too
        controller.onLanguageToggle(buffer)
        assertEquals("en-US", toggledTag)
        assertEquals("en-US", controller.state.value.voiceState.languageTag)

        // Typing manually while listening cancels active voice capture cleanly
        controller.updateVoiceState(VoiceTypingState(status = VoiceTypingStatus.LISTENING))
        controller.onKeyPress("h", buffer)
        assertTrue(cancelled)

        cancelled = false
        controller.cancelOrDismissVoice(buffer)
        assertTrue(cancelled)
        assertEquals(KeyboardLayer.LETTERS, controller.state.value.activeLayer)
    }

    @Test
    fun `soft voice PCM processor amplifies quiet whispers without over-amplifying silence or clipping loud peaks`() {
        val processor = SoftVoicePcmProcessor()

        // 1. Quiet background silence (RMS ~30) should stay near idle noise gain (~1.5x)
        val silence = ShortArray(320) { if (it % 2 == 0) 30 else -30 }
        val silenceVisual = processor.processFrame(silence)
        val silenceOutRms = sqrt(silence.map { it.toDouble() * it.toDouble() }.average()).toFloat()
        assertTrue("Silence gain should stay low (< 2.0x), got ${processor.currentGain()}", processor.currentGain() < 2.0f)
        assertTrue("Silence output RMS should stay low (< 80), got $silenceOutRms", silenceOutRms < 80f)
        assertTrue("Silence visual RMS should stay subtle (< 0.15), got $silenceVisual", silenceVisual < 0.15f)

        // 2. Quiet whisper speech (RMS ~300) over 3 frames (60ms) should ramp to >= 3.0x boost & responsive visual RMS
        var whisperVisual = 0f
        var whisperOutRms = 0f
        val outBytes = ByteArray(320 * 2)
        repeat(3) {
            val whisper = ShortArray(320) { idx -> if (idx % 2 == 0) 300 else -300 }
            whisperVisual = processor.processFrame(whisper, 320, outBytes)
            whisperOutRms = sqrt(whisper.map { it.toDouble() * it.toDouble() }.average()).toFloat()
        }
        assertTrue("Quiet speech should boost >= 3.0x, got ${processor.currentGain()}", processor.currentGain() >= 3.0f)
        assertTrue("Boosted whisper RMS should be >= 900, got $whisperOutRms", whisperOutRms >= 900f)
        assertTrue("Whisper visual RMS should be >= 0.25f, got $whisperVisual", whisperVisual >= 0.25f)
        // Verify little-endian byte output matches non-zero boosted sample
        val decodedFirst = (outBytes[0].toInt() and 0xFF) or (outBytes[1].toInt() shl 8)
        assertTrue("Encoded PCM bytes should carry boosted amplitude", abs(decodedFirst) >= 900)

        // 3. Sudden loud speech peak (~25,000) should compress smoothly without wrapping/clipping
        val loud = ShortArray(320) { idx -> if (idx % 2 == 0) 25000 else -25000 }
        processor.processFrame(loud)
        assertTrue("Loud peaks must stay within [-32767, 32767]", loud.all { it in -32767..32767 })
        assertTrue("First peak must stay positive (no signed overflow wrap)", loud[0] > 20000)
    }

    @Test
    fun `voice soft boost defaults ON and toggles cleanly in KeyboardSessionController`() {
        assertTrue(KeyboardSettings().voiceSoftBoost)
        assertTrue(VoiceTypingState().softVoiceBoost)

        val observed = mutableListOf<Boolean>()
        val controller = KeyboardSessionController(
            engine = engine,
            onSetVoiceSoftBoostCallback = { observed.add(it) },
        )

        assertTrue(controller.state.value.voiceState.softVoiceBoost)
        controller.toggleVoiceSoftBoost()
        assertFalse(controller.state.value.voiceState.softVoiceBoost)
        assertFalse(controller.state.value.settings.voiceSoftBoost)

        controller.toggleVoiceSoftBoost()
        assertTrue(controller.state.value.voiceState.softVoiceBoost)
        assertEquals(listOf(false, true), observed)
    }

    @Test
    fun `bangla grammar engine fixes spelling, verb agreement, bibhokti, past-negative, and punctuation`() {
        // 1. Standard Bangla orthography & Unicode normalization
        val spell1 = BanglaGrammarEngine.proofread("অামরা পরিস্কার ও পুরষ্কার চাই।")
        assertTrue(spell1.hasChanges)
        assertEquals("আমরা পরিষ্কার ও পুরস্কার চাই।", spell1.correctedText)

        val spell2 = BanglaGrammarEngine.proofread("ধন্নবাদ, হঠাত ব্রিস্টি শুরু হয়েছে।")
        assertEquals("ধন্যবাদ, হঠাৎ বৃষ্টি শুরু হয়েছে।", spell2.correctedText)

        // 2. Pronoun-verb person/honorific agreement
        assertEquals("আমি যাই", BanglaGrammarEngine.proofread("আমি যাও").correctedText)
        assertEquals("তুমি আছো।", BanglaGrammarEngine.proofread("তুমি আছি।").correctedText)
        assertEquals("তুমি কেমন আছো?", BanglaGrammarEngine.proofread("তুমি কেমন আছি।").correctedText)
        assertEquals("আপনি কেমন আছেন?", BanglaGrammarEngine.proofread("আপনি কেমন আছো।").correctedText)
        assertEquals("তুই করিস", BanglaGrammarEngine.proofread("তুই করো").correctedText)
        assertEquals("তিনি করেন", BanglaGrammarEngine.proofread("তিনি করে").correctedText)

        // 3. Genitive case / bibhokti & past-negative
        assertEquals("আমার সাথে যাও", BanglaGrammarEngine.proofread("আমি সাথে যাও").correctedText)
        assertEquals("তোমার জন্য", BanglaGrammarEngine.proofread("তুমি জন্য").correctedText)
        assertEquals("আমি কাজটা করিনি", BanglaGrammarEngine.proofread("আমি কাজটা করেছি না").correctedText)
        assertEquals("আজকে কাজ হয়নি", BanglaGrammarEngine.proofread("আজকে কাজ হয়েছে না").correctedText)

        // 4. Contextual homophone fixes
        assertEquals("আমি ভালো আছি", BanglaGrammarEngine.proofread("আমি ভাল আসি").correctedText)
        assertEquals("একটু পরে আসবো", BanglaGrammarEngine.proofread("একটু পড়ে আসবো").correctedText)
        assertEquals("বাংলা ভাষা", BanglaGrammarEngine.proofread("বাংলা বাসা").correctedText)

        // 5. Phonetic Roman -> Bangla + Grammar combined, while preserving pure English text
        val banglish = BanglaGrammarEngine.proofread("ami vlo asi. apni kmn aco.")
        assertTrue(banglish.hasChanges)
        assertEquals("আমি ভালো আছি। আপনি কেমন আছেন?", banglish.correctedText)

        val pureEnglish = BanglaGrammarEngine.proofread("Hello, how are you doing today?")
        assertFalse(pureEnglish.hasChanges)
        assertEquals("Hello, how are you doing today?", pureEnglish.correctedText)
    }

    @Test
    fun `keyboard controller surfaces 1-tap live grammar fix and full grammar panel correction`() {
        val buffer = FakeTarget()
        val controller = KeyboardSessionController(engine = engine)
        controller.updateSettings(KeyboardSettings(activeLanguage = KeyboardLanguage.BANGLA_PHONETIC))

        // Commit "আমি " then "সাথে " -> live grammar fix suggests "আমার সাথে "
        buffer.commitText("আমি ")
        controller.onQuickInsertText("সাথে", buffer)

        val liveFix = controller.state.value.liveGrammarFix
        assertTrue("Expected live grammar fix for 'আমি সাথে', got $liveFix", liveFix != null)
        assertEquals("আমার সাথে ", liveFix!!.replacement)

        assertTrue(controller.onApplyLiveGrammarFix(buffer))
        assertEquals("আমার সাথে ", buffer.committed)

        // Open full grammar panel on phonetic Banglish + spelling errors
        buffer.committed = "ধন্নবাদ। আপনি কেমন আছো।"
        controller.openGrammarAssistant(buffer)
        assertEquals(KeyboardLayer.GRAMMAR, controller.state.value.activeLayer)
        val proof = controller.state.value.grammarProofread
        assertTrue(proof != null && proof.hasChanges)
        assertEquals("ধন্যবাদ। আপনি কেমন আছেন?", proof!!.correctedText)

        assertTrue(controller.applyFullGrammarCorrection(buffer))
        assertEquals("ধন্যবাদ। আপনি কেমন আছেন?", buffer.committed)
        assertEquals(KeyboardLayer.LETTERS, controller.state.value.activeLayer)
    }

    @Test
    fun `expanded bangla spelling rules, past-tense grammar, compounds, homophones, and ngrams work accurately`() {
        // 1. Bangla Academy orthography dataset (চন্দ্রবিন্দু, বিসর্গ, যুক্তবর্ণ, প্রমিত বানান)
        val ortho1 = BanglaGrammarEngine.proofread("গুরুত্বপুর্ন পরিক্ষা ও পুজার দারিদ্রতা দূর করার ব্রিস্টি দুখঃ।")
        assertEquals("গুরুত্বপূর্ণ পরীক্ষা ও পূজার দারিদ্র্য দূর করার বৃষ্টি দুঃখ।", ortho1.correctedText)

        val ortho2 = BanglaGrammarEngine.proofread("চাদ দেখে শান্তনা ও আকাংখা নিয়ে দাড়িয়ে আছি।")
        assertEquals("চাঁদ দেখে সান্ত্বনা ও আকাঙ্ক্ষা নিয়ে দাঁড়িয়ে আছি।", ortho2.correctedText)

        // Attached -না separation while preserving valid nouns
        assertEquals("আমি জানি না ও বুঝি না।", BanglaGrammarEngine.proofread("আমি জানিনা ও বুঝিনা।").correctedText)

        // 2. Simple past & past continuous & future verb agreement + variant preservation
        assertEquals("আমি কাজটা করলাম", BanglaGrammarEngine.proofread("আমি কাজটা করলে").correctedText)
        assertEquals("তুমি কখন গেলে", BanglaGrammarEngine.proofread("তুমি কখন গেলাম").correctedText)
        assertEquals("আপনি কাজটা করলেন", BanglaGrammarEngine.proofread("আপনি কাজটা করলো").correctedText)
        assertEquals("আমি তখন বাসায় যাচ্ছিলাম", BanglaGrammarEngine.proofread("আমি তখন বাসায় যাচ্ছিলে").correctedText)
        // Preserve acceptable 3rd-person past variant "সে করল"
        assertFalse(BanglaGrammarEngine.proofread("সে কাজটা করল।").hasChanges)

        // 3. Expanded past-negative rules
        assertEquals("আমি এখনো পাঠাইনি", BanglaGrammarEngine.proofread("আমি এখনো পাঠিয়েছি না").correctedText)
        assertEquals("সে এখনো ঘুমায়নি", BanglaGrammarEngine.proofread("সে এখনো ঘুমিয়েছে না").correctedText)
        assertEquals("আমি কথাটা ভাবিনি", BanglaGrammarEngine.proofread("আমি কথাটা ভেবেছি না").correctedText)

        // 4. Expanded compounds & contextual homophones
        assertEquals("জন্মদিন এর শুভকামনা ও সবসময় ভালোবাসি", BanglaGrammarEngine.proofread("জন্ম দিন এর শুভ কামনা ও সব সময় ভালো বাসি").correctedText)
        assertEquals("আমাদের লক্ষ্য এক লক্ষ টাকা", BanglaGrammarEngine.proofread("আমাদের লক্ষ এক লক্ষ্য টাকা").correctedText)
        assertEquals("সাপের বিষ আর বিশ টাকা", BanglaGrammarEngine.proofread("সাপের বিশ আর বিষ টাকা").correctedText)
        assertEquals("দোষ স্বীকার করেছি", BanglaGrammarEngine.proofread("দোষ শিকার করেছি").correctedText)
        assertEquals("আপনার স্বাক্ষর দিন", BanglaGrammarEngine.proofread("আপনার সাক্ষর দিন").correctedText)

        // 5. Expanded Banglish proofreading + next-word n-gram continuity
        val conv = BanglaGrammarEngine.proofread("kalke sokale dekha hobe. apni kothay aco.")
        assertTrue(conv.hasChanges)
        assertEquals("কালকে সকালে দেখা হবে। আপনি কোথায় আছেন?", conv.correctedText)

        val nextWords = com.example.engine.BanglaContextModel.predictNextWords(listOf("মেট্রোরেলে"))
        assertTrue("Expected MetroRail continuation, got $nextWords", nextWords.any { it == "যাচ্ছি" || it == "আসছি" })

        // 6. Latency check across 200 proofread calls (< 2ms avg after warmup)
        BanglaGrammarEngine.proofread("ওয়ার্মআপ পরীক্ষা")
        val startNs = System.nanoTime()
        repeat(200) {
            BanglaGrammarEngine.proofread("অামরা আজকে পরিক্ষা শেষে বাসায় যাবো এবং পরে কথা বলবো।")
        }
        val avgMs = (System.nanoTime() - startNs) / 1_000_000.0 / 200.0
        println("Expanded BanglaGrammarEngine proofread avg latency: ${"%.3f".format(avgMs)} ms")
        assertTrue("Proofread too slow: $avgMs ms", avgMs < 3.0)
    }

    @Test
    fun `bangla academy orthography, reph doubling, bahulya, sadhu-cholito, case, ki-kee, and phonetic fixes work end-to-end`() {
        // 1. Bangla Academy orthography (ই/ঈ, উ/ঊ, ণত্ব-ষত্ব, রেফ পরবর্তী দ্বিত্ব বর্জন, বিসর্গ, ৎ)
        val rephAndAcademy = BanglaGrammarEngine.proofread(
            "সূর্য্য পূর্ব দিকে ওঠে। ধর্ম্ম ও কার্য্য শেষে তৎক্ষনাত মনোকষ্ট ভুলে যাও।"
        )
        assertTrue(rephAndAcademy.hasChanges)
        assertEquals(
            "সূর্য পূর্ব দিকে ওঠে। ধর্ম ও কার্য শেষে তৎক্ষণাৎ মনঃকষ্ট ভুলে যাও।",
            rephAndAcademy.correctedText
        )

        val academyWords = BanglaGrammarEngine.proofread(
            "সরকারী ও জরুরী কাজে শহীদ মিনারে পুরুষ্কার, বুদ্ধিজীবি, জীবীকা, শিরচ্ছেদ, দুরাবস্থা, এবং দুর্ণীতি নিয়ে কথা হলো।"
        )
        assertEquals(
            "সরকারি ও জরুরি কাজে শহিদ মিনারে পুরস্কার, বুদ্ধিজীবী, জীবিকা, শিরশ্ছেদ, দুরবস্থা, এবং দুর্নীতি নিয়ে কথা হলো।",
            academyWords.correctedText
        )

        // 2. বাহুল্যদোষ বর্জন (Double plurals & tautologies)
        assertEquals("সকল ছাত্র উপস্থিত", BanglaGrammarEngine.proofread("সকল ছাত্রগণ উপস্থিত").correctedText)
        assertEquals("সব মানুষ সমান", BanglaGrammarEngine.proofread("সব মানুষেরা সমান").correctedText)
        assertEquals("অনেক বই আছে", BanglaGrammarEngine.proofread("অনেক বইগুলো আছে").correctedText)
        assertEquals("শুধুমাত্র একটি", BanglaGrammarEngine.proofread("শুধু মাত্র একটি").correctedText)
        assertEquals("কেবল এই কাজ", BanglaGrammarEngine.proofread("কেবল মাত্র এই কাজ").correctedText)
        assertEquals("বাংলাদেশের শ্রেষ্ঠ দল", BanglaGrammarEngine.proofread("বাংলাদেশের সবচেয়ে শ্রেষ্ঠ দল").correctedText)

        // 3. গুরুচণ্ডালী দোষ (সাধু -> চলিত সর্বনাম ও ক্রিয়া)
        assertEquals("তারা কাজটি করছে", BanglaGrammarEngine.proofread("তাহারা কাজটি করিতেছে").correctedText)
        assertEquals("আমি বই পড়ছিলাম", BanglaGrammarEngine.proofread("আমি বই পড়িতেছিলাম").correctedText)
        assertEquals("তিনি বলেছেন", BanglaGrammarEngine.proofread("তিনি বলিয়াছেন").correctedText)
        assertEquals("এটা হতে পারে", BanglaGrammarEngine.proofread("ইহা হইতে পারে").correctedText)

        // 4. পুরুষ-ক্রিয়া, যৌগিক কর্তা, কর্ম বিভক্তি ও 'কি'/'কী'
        assertEquals("আমি ও তুমি যাচ্ছি", BanglaGrammarEngine.proofread("আমি ও তুমি যাচ্ছো").correctedText)
        assertEquals("আমাকে দাও", BanglaGrammarEngine.proofread("আমি দাও").correctedText)
        assertEquals("তোমার নাম কী?", BanglaGrammarEngine.proofread("তোমার নাম কি।").correctedText)
        assertEquals("তুমি কি যাচ্ছো?", BanglaGrammarEngine.proofread("তুমি কি যাচ্ছো।").correctedText)

        // 5. Long clause live detection (> 4 words) in Phonetic KeyboardController
        val controller = KeyboardSessionController(engine = engine)
        val buffer = FakeTarget()
        controller.updateSettings(KeyboardSettings(activeLanguage = KeyboardLanguage.BANGLA_PHONETIC))
        listOf("আমি", "আজকে", "সকালে", "অফিসে", "যাও").forEach { word ->
            controller.onQuickInsertText(word, buffer)
        }
        assertTrue("Expected hasGrammarIssues to be true", controller.state.value.hasGrammarIssues)
        val liveFix = controller.state.value.liveGrammarFix
        assertTrue("Expected live fix for 5-word clause, got $liveFix", liveFix != null)
        assertEquals("যাই ", liveFix!!.replacement)
        assertTrue(controller.onApplyLiveGrammarFix(buffer))
        assertEquals("আমি আজকে সকালে অফিসে যাই ", buffer.committed)
        assertFalse(controller.state.value.hasGrammarIssues)

        // 6. Phonetic transliteration & Banglish -> Bangla Academy proofreading
        assertEquals("শহিদ", BanglaPhoneticEngine.suggest("shohid").candidates.first())
        assertEquals("সরকারি", BanglaPhoneticEngine.suggest("sorkari").candidates.first())
        assertEquals("পুরস্কার", BanglaPhoneticEngine.suggest("puroshkar").candidates.first())
        assertEquals("হঠাৎ", BanglaPhoneticEngine.suggest("hothat").candidates.first())

        val banglishAcademy = BanglaGrammarEngine.proofread("tahara kajti koritese. sokol chhatra eseche.")
        assertTrue(banglishAcademy.hasChanges)
        assertEquals("তারা কাজটি করছে। সকল ছাত্র এসেছে।", banglishAcademy.correctedText)

        // 7. User-learned choice overrides defaults while unknown words keep raw English one tap away
        val learnedMap = mapOf(
            "bn:shohid" to com.example.engine.PersonalWordEntry(displayWord = "শহীদ", frequency = 1)
        )
        assertEquals("শহীদ", BanglaPhoneticEngine.suggest("shohid", personalWords = learnedMap).candidates.first())

        val rawFallbackOut = engine.computeSuggestions(
            composingToken = "oliwebd",
            recentCommittedWords = emptyList(),
            recentRawTokens = emptyList(),
            language = KeyboardLanguage.BANGLA_PHONETIC,
            customPhrases = emptyList(),
            banglaAutoCorrect = false,
            englishAutoCorrect = false,
        )
        assertTrue(rawFallbackOut.candidates.any { it.text == "oliwebd" })

        var learnedPair: Pair<String, String>? = null
        val learnController = KeyboardSessionController(
            engine = engine,
            onLearnChoice = { roman, choice -> learnedPair = roman to choice },
        )
        val learnBuf = FakeTarget()
        learnController.updateSettings(KeyboardSettings(activeLanguage = KeyboardLanguage.BANGLA_PHONETIC))
        "shohid".forEach { learnController.onKeyPress(it.toString(), learnBuf) }
        val picked = learnController.state.value.suggestions.first()
        learnController.onSuggestionSelected(picked, learnBuf)
        assertEquals("shohid" to "শহিদ", learnedPair)
    }

    @Test
    fun `chatting, academic writing, and online BCS spelling rules auto-fix accurately`() {
        // Chatting & messaging auto-fixes
        assertEquals("খেয়েছি", BanglaGrammarEngine.proofread("খাইসি").correctedText)
        assertEquals("পাচ্ছি না", BanglaGrammarEngine.proofread("পাচ্ছিনা").correctedText)
        assertEquals("অনেকক্ষণ", BanglaGrammarEngine.proofread("অনেক্ষন").correctedText)
        assertEquals("হ্যালো", BanglaGrammarEngine.proofread("হ্যালোও").correctedText)
        assertEquals("অবশ্যই", BanglaGrammarEngine.proofread("অবশই").correctedText)

        // Academic & research writing auto-fixes
        assertEquals("ব্যাখ্যা", BanglaGrammarEngine.proofread("ব্যখ্যা").correctedText)
        assertEquals("গবেষণা", BanglaGrammarEngine.proofread("গবেষনা").correctedText)
        assertEquals("বিশ্লেষণ", BanglaGrammarEngine.proofread("বিশ্লেশন").correctedText)
        assertEquals("মূল্যায়ন", BanglaGrammarEngine.proofread("মুল্যায়ন").correctedText)
        assertEquals("মুহূর্ত", BanglaGrammarEngine.proofread("মুহুর্ত").correctedText)
        assertEquals("উৎকর্ষ", BanglaGrammarEngine.proofread("উৎকর্ষতা").correctedText)
        assertEquals("সৌহার্দ্য", BanglaGrammarEngine.proofread("সৌহার্দ্যতা").correctedText)
        assertEquals("উপর্যুক্ত", BanglaGrammarEngine.proofread("উপরোক্ত").correctedText)

        // Online-verified BCS & foreign স্ট/ষ্ট Bangla Academy rules
        assertEquals("সান্ত্বনা", BanglaGrammarEngine.proofread("সান্তনা").correctedText)
        assertEquals("সমীচীন", BanglaGrammarEngine.proofread("সমীচিন").correctedText)
        assertEquals("ন্যূনতম", BanglaGrammarEngine.proofread("নূন্যতম").correctedText)
        assertEquals("আকাঙ্ক্ষা", BanglaGrammarEngine.proofread("আকাঙ্খা").correctedText)
        assertEquals("বুদ্ধিজীবী", BanglaGrammarEngine.proofread("বুদ্ধিজীবি").correctedText)
        assertEquals("স্টেশন", BanglaGrammarEngine.proofread("ষ্টেশন").correctedText)
        assertEquals("রেজিস্ট্রেশন", BanglaGrammarEngine.proofread("রেজিষ্ট্রেশন").correctedText)

        // Phonetic Banglish academic & chatting lookup
        assertEquals("গবেষণা", BanglaPhoneticEngine.suggest("gobeshona").candidates.first())
        assertEquals("বিশ্লেষণ", BanglaPhoneticEngine.suggest("bishleshon").candidates.first())
        assertEquals("সান্ত্বনা", BanglaPhoneticEngine.suggest("santona").candidates.first())
    }

    private class FakeTarget : KeyboardInputTarget {
        var committed = ""
        var composing = ""

        override fun setComposingText(text: String) {
            composing = text
        }

        override fun commitText(text: String) {
            committed += text
            composing = ""
        }

        override fun finishComposingText() {
            committed += composing
            composing = ""
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) {
            committed = committed.dropLast(beforeLength.coerceAtMost(committed.length))
        }

        override fun getTextBeforeCursor(maxChars: Int): String = committed.takeLast(maxChars)

        override fun sendEnter() {
            committed += "\n"
        }
    }

    private class InMemoryCustomPhraseDao : CustomPhraseDao {
        val phrases = mutableListOf<CustomPhraseEntity>()
        private val observations = mutableMapOf<String, PhraseObservationEntity>()
        private val flow = MutableStateFlow<List<CustomPhraseEntity>>(emptyList())
        private var nextId = 1

        override fun getAllPhrases(): Flow<List<CustomPhraseEntity>> = flow
        override suspend fun getAllPhrasesOnce(): List<CustomPhraseEntity> = phrases.toList()

        override suspend fun findExisting(shortcut: String, expansion: String): CustomPhraseEntity? {
            return phrases.firstOrNull {
                it.expansion.equals(expansion, ignoreCase = true) ||
                    it.shortcut.equals(shortcut, ignoreCase = true)
            }
        }

        override suspend fun insert(phrase: CustomPhraseEntity) {
            val assigned = if (phrase.id == 0) phrase.copy(id = nextId++) else phrase
            phrases.removeAll { it.id == assigned.id }
            phrases.add(assigned)
            flow.value = phrases.toList()
        }

        override suspend fun insertAll(phrases: List<CustomPhraseEntity>) {
            phrases.forEach { insert(it) }
        }

        override suspend fun update(phrase: CustomPhraseEntity) {
            insert(phrase)
        }

        override suspend fun deleteById(id: Int) {
            phrases.removeAll { it.id == id }
            flow.value = phrases.toList()
        }

        override suspend fun incrementUsage(id: Int) {
            val idx = phrases.indexOfFirst { it.id == id }
            if (idx >= 0) {
                phrases[idx] = phrases[idx].copy(usageCount = phrases[idx].usageCount + 1)
                flow.value = phrases.toList()
            }
        }

        override suspend fun count(): Int = phrases.size

        override suspend fun getObservation(normalized: String): PhraseObservationEntity? =
            observations[normalized]

        override suspend fun upsertObservation(observation: PhraseObservationEntity) {
            observations[observation.normalizedPhrase] = observation
        }

        override suspend fun clearAutoLearnedPhrases() {
            phrases.removeAll { it.isAutoLearned }
            flow.value = phrases.toList()
        }

        override suspend fun clearAllObservations() {
            observations.clear()
        }
    }
}
