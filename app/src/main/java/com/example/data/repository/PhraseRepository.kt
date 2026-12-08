package com.example.data.repository

import com.example.data.db.CustomPhraseDao
import com.example.data.db.CustomPhraseEntity
import com.example.data.db.PhraseObservationEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PhraseRepository(private val dao: CustomPhraseDao) {
    private val seedMutex = Mutex()
    @Volatile
    private var seeded = false

    val allPhrases: Flow<List<CustomPhraseEntity>> = dao.getAllPhrases()

    suspend fun ensureSeeded() {
        if (seeded) return
        seedMutex.withLock {
            if (seeded) return
            if (dao.count() == 0) {
                dao.insertAll(defaultSeedPhrases())
            }
            seeded = true
        }
    }

    suspend fun addPhrase(
        shortcut: String,
        expansion: String,
        category: String,
        isAutoLearned: Boolean = false,
    ) {
        val cleanShortcut = shortcut.trim().lowercase()
        val cleanExpansion = expansion.trim()
        if (cleanShortcut.isEmpty() || cleanExpansion.isEmpty()) return
        val existing = dao.findExisting(cleanShortcut, cleanExpansion)
        if (existing != null) {
            dao.update(
                existing.copy(
                    shortcut = cleanShortcut,
                    expansion = cleanExpansion,
                    category = category,
                    usageCount = existing.usageCount + 1,
                    isAutoLearned = existing.isAutoLearned && isAutoLearned,
                )
            )
        } else {
            dao.insert(
                CustomPhraseEntity(
                    shortcut = cleanShortcut,
                    expansion = cleanExpansion,
                    category = category,
                    usageCount = 1,
                    isAutoLearned = isAutoLearned,
                )
            )
        }
    }

    suspend fun updatePhrase(phrase: CustomPhraseEntity) {
        dao.update(
            phrase.copy(
                shortcut = phrase.shortcut.trim().lowercase(),
                expansion = phrase.expansion.trim(),
                isAutoLearned = false,
            )
        )
    }

    suspend fun deletePhrase(id: Int) {
        dao.deleteById(id)
    }

    suspend fun recordUsage(id: Int) {
        dao.incrementUsage(id)
    }

    /**
     * Tracks multi-word phrases typed by the user. Once a phrase is used at least
     * [AUTO_LEARN_THRESHOLD] times, it is automatically promoted into the Custom User Dictionary.
     */
    suspend fun observeCommittedPhrase(
        rawShortcut: String,
        expansion: String,
        category: String,
    ) {
        val cleanExpansion = expansion.trim()
        val wordCount = cleanExpansion.split(Regex("\\s+")).filter { it.isNotBlank() }.size
        if (wordCount < 2 || cleanExpansion.length < 4 || cleanExpansion.length > 80) return

        val cleanShortcut = rawShortcut.trim().lowercase().ifEmpty { cleanExpansion.lowercase() }
        val normalized = cleanExpansion.lowercase()

        // If already in dictionary, just bump usage
        val existing = dao.findExisting(cleanShortcut, cleanExpansion)
        if (existing != null) {
            dao.incrementUsage(existing.id)
            return
        }

        val currentObs = dao.getObservation(normalized)
        val nextCount = (currentObs?.count ?: 0) + 1
        val shouldPromote = nextCount >= AUTO_LEARN_THRESHOLD && currentObs?.promoted != true

        dao.upsertObservation(
            PhraseObservationEntity(
                normalizedPhrase = normalized,
                rawShortcut = cleanShortcut,
                category = category,
                count = nextCount,
                promoted = shouldPromote || (currentObs?.promoted == true),
                lastSeenAt = System.currentTimeMillis(),
            )
        )

        if (shouldPromote) {
            dao.insert(
                CustomPhraseEntity(
                    shortcut = cleanShortcut,
                    expansion = cleanExpansion,
                    category = category,
                    usageCount = nextCount,
                    isAutoLearned = true,
                )
            )
        }
    }

    companion object {
        const val AUTO_LEARN_THRESHOLD = 2

        fun defaultSeedPhrases(): List<CustomPhraseEntity> = listOf(
            CustomPhraseEntity(
                shortcut = "ami vlo aci",
                expansion = "আমি ভালো আছি।",
                category = "Bangla",
                usageCount = 12,
            ),
            CustomPhraseEntity(
                shortcut = "ki obsta",
                expansion = "কী অবস্থা?",
                category = "Bangla",
                usageCount = 10,
            ),
            CustomPhraseEntity(
                shortcut = "ki khbr",
                expansion = "কি খবর?",
                category = "Bangla",
                usageCount = 9,
            ),
            CustomPhraseEntity(
                shortcut = "slm",
                expansion = "আসসালামু আলাইকুম",
                category = "Greeting",
                usageCount = 8,
            ),
            CustomPhraseEntity(
                shortcut = "tnx",
                expansion = "অনেক ধন্যবাদ!",
                category = "Greeting",
                usageCount = 7,
            ),
            CustomPhraseEntity(
                shortcut = "kmn aco",
                expansion = "কেমন আছো?",
                category = "Bangla",
                usageCount = 6,
            ),
            CustomPhraseEntity(
                shortcut = "brb",
                expansion = "একটু পরে আসছি",
                category = "Bangla",
                usageCount = 5,
            ),
            CustomPhraseEntity(
                shortcut = "omw",
                expansion = "On my way!",
                category = "English",
                usageCount = 4,
            ),
            CustomPhraseEntity(
                shortcut = "gn",
                expansion = "শুভ রাত্রি 🌙",
                category = "Greeting",
                usageCount = 3,
            ),
            CustomPhraseEntity(
                shortcut = "gm",
                expansion = "শুভ সকাল ☀️",
                category = "Greeting",
                usageCount = 3,
            ),
        )
    }
}
