package com.example

import com.example.data.clipboard.ClipboardEntry
import com.example.data.db.CustomPhraseDao
import com.example.data.db.CustomPhraseEntity
import com.example.data.db.PhraseObservationEntity
import com.example.data.prefs.KeyboardLanguage
import com.example.data.prefs.KeyboardSettings
import com.example.data.repository.PhraseRepository
import com.example.engine.BanglaPhoneticTransliterator
import com.example.engine.BornoSuggestionEngine
import com.example.ime.BanglaVoicePostProcessor
import com.example.ime.KeyboardInputTarget
import com.example.ime.KeyboardLayer
import com.example.ime.KeyboardSessionController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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

        controller.openVoiceTyping(buffer)
        assertEquals(KeyboardLayer.VOICE, controller.state.value.activeLayer)
        assertEquals("bn-BD", startedTag)

        controller.onVoicePartialText("আমি এখন", buffer)
        assertEquals("আমি এখন", buffer.composing)

        controller.onVoiceFinalText("আমি এখন বাসায় আছি", buffer)
        assertEquals("আমি এখন বাসায় আছি ", buffer.committed)
        assertEquals("", buffer.composing)

        // Tapping Bangla Dari in Voice mode trims trailing space and inserts clean punctuation
        controller.onKeyPress("।", buffer)
        assertEquals("আমি এখন বাসায় আছি। ", buffer.committed)

        controller.toggleVoiceLanguage()
        assertEquals("en-US", toggledTag)

        controller.closeVoiceTyping(buffer)
        assertTrue(cancelled)
        assertEquals(KeyboardLayer.LETTERS, controller.state.value.activeLayer)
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
