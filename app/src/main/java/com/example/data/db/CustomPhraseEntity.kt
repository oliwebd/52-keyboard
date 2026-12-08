package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "custom_phrases")
data class CustomPhraseEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val shortcut: String,
    val expansion: String,
    val category: String = "Bangla",
    val usageCount: Int = 0,
    val isAutoLearned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "phrase_observations")
data class PhraseObservationEntity(
    @PrimaryKey val normalizedPhrase: String,
    val rawShortcut: String,
    val category: String,
    val count: Int = 1,
    val promoted: Boolean = false,
    val lastSeenAt: Long = System.currentTimeMillis(),
)
