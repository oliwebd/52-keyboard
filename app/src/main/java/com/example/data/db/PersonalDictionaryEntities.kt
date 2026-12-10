package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "personal_words")
data class PersonalWordEntity(
    @PrimaryKey val normalizedWord: String,
    val displayWord: String,
    val frequency: Int = 1,
    val isCustomWord: Boolean = false,
    val lastUsedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "personal_bigrams",
    primaryKeys = ["contextKey", "nextWord"],
)
data class PersonalBigramEntity(
    val contextKey: String,
    val nextWord: String,
    val count: Int = 1,
    val lastUsedAt: Long = System.currentTimeMillis(),
)
