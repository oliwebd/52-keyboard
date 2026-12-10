package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomPhraseDao {
    @Query("SELECT * FROM custom_phrases ORDER BY usageCount DESC, createdAt DESC")
    fun getAllPhrases(): Flow<List<CustomPhraseEntity>>

    @Query("SELECT * FROM custom_phrases ORDER BY usageCount DESC, createdAt DESC")
    suspend fun getAllPhrasesOnce(): List<CustomPhraseEntity>

    @Query("SELECT * FROM custom_phrases WHERE LOWER(expansion) = LOWER(:expansion) OR LOWER(shortcut) = LOWER(:shortcut) LIMIT 1")
    suspend fun findExisting(shortcut: String, expansion: String): CustomPhraseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(phrase: CustomPhraseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(phrases: List<CustomPhraseEntity>)

    @Update
    suspend fun update(phrase: CustomPhraseEntity)

    @Query("DELETE FROM custom_phrases WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("UPDATE custom_phrases SET usageCount = usageCount + 1 WHERE id = :id")
    suspend fun incrementUsage(id: Int)

    @Query("SELECT COUNT(*) FROM custom_phrases")
    suspend fun count(): Int

    // Frequent-phrase observation queries
    @Query("SELECT * FROM phrase_observations WHERE normalizedPhrase = :normalized LIMIT 1")
    suspend fun getObservation(normalized: String): PhraseObservationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertObservation(observation: PhraseObservationEntity)

    @Query("DELETE FROM custom_phrases WHERE isAutoLearned = 1")
    suspend fun clearAutoLearnedPhrases()

    @Query("DELETE FROM phrase_observations")
    suspend fun clearAllObservations()
}
