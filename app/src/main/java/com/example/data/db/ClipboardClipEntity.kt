package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "clipboard_clips")
data class ClipboardClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val text: String,
    val isPinned: Boolean = false,
    val isSensitive: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)
