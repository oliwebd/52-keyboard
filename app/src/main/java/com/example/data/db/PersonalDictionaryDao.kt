package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonalDictionaryDao {
    @Query("SELECT * FROM personal_words ORDER BY frequency DESC, lastUsedAt DESC LIMIT 1000")
    fun observeWords(): Flow<List<PersonalWordEntity>>

    @Query("SELECT * FROM personal_words WHERE normalizedWord = :normalized LIMIT 1")
    suspend fun getWord(normalized: String): PersonalWordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWord(entity: PersonalWordEntity)

    @Query("DELETE FROM personal_words WHERE normalizedWord = :normalized")
    suspend fun deleteWord(normalized: String)

    @Query("DELETE FROM personal_words")
    suspend fun clearAllWords()

    @Query("SELECT * FROM personal_bigrams ORDER BY count DESC, lastUsedAt DESC LIMIT 1500")
    fun observeBigrams(): Flow<List<PersonalBigramEntity>>

    @Query("SELECT * FROM personal_bigrams WHERE contextKey = :contextKey AND nextWord = :nextWord LIMIT 1")
    suspend fun getBigram(contextKey: String, nextWord: String): PersonalBigramEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBigram(entity: PersonalBigramEntity)

    @Query("DELETE FROM personal_bigrams")
    suspend fun clearAllBigrams()
}
