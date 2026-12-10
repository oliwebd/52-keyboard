package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipboardClipDao {
    @Query("SELECT * FROM clipboard_clips ORDER BY isPinned DESC, timestampMs DESC")
    fun observeAll(): Flow<List<ClipboardClipEntity>>

    @Query("SELECT * FROM clipboard_clips WHERE text = :text LIMIT 1")
    suspend fun findByText(text: String): ClipboardClipEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(clip: ClipboardClipEntity): Long

    @Query("UPDATE clipboard_clips SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE clipboard_clips SET isPinned = NOT isPinned WHERE id = :id")
    suspend fun togglePinned(id: Long)

    @Query("DELETE FROM clipboard_clips WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM clipboard_clips WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE clipboard_clips SET isPinned = 1 WHERE id IN (:ids)")
    suspend fun pinByIds(ids: List<Long>)

    @Query("DELETE FROM clipboard_clips WHERE isPinned = 0")
    suspend fun clearUnpinned()

    @Query(
        """
        DELETE FROM clipboard_clips
        WHERE isPinned = 0 AND id NOT IN (
            SELECT id FROM clipboard_clips WHERE isPinned = 0 ORDER BY timestampMs DESC LIMIT :keepLimit
        )
        """
    )
    suspend fun trimUnpinned(keepLimit: Int = 24)
}
