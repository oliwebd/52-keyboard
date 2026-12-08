package com.example

import com.example.data.db.CustomPhraseDao
import com.example.data.db.CustomPhraseEntity
import com.example.data.db.PhraseObservationEntity
import com.example.data.prefs.KeyboardLanguage
import com.example.data.repository.PhraseRepository
import com.example.engine.BanglaPhoneticTransliterator
import com.example.engine.BornoSuggestionEngine
import com.example.ime.KeyboardInputTarget
import com.example.ime.KeyboardSessionController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
    }
}
