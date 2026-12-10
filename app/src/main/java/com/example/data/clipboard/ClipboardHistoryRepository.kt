package com.example.data.clipboard

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

data class ClipboardEntry(
    val id: Long,
    val text: String,
    val isPinned: Boolean = false,
    val isSensitive: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Observes Android's system ClipboardManager and maintains a deduplicated recent/pinned clip list
 * shared across BornoInputMethodService and the in-app Playground.
 */
class ClipboardHistoryRepository(private val context: Context) {

    private val clipboardManager: ClipboardManager? =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    private val nextId = AtomicLong(1L)
    private val _entries = MutableStateFlow<List<ClipboardEntry>>(emptyList())
    val entries: StateFlow<List<ClipboardEntry>> = _entries.asStateFlow()

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        refreshFromSystemClipboard()
    }

    init {
        runCatching {
            clipboardManager?.addPrimaryClipChangedListener(clipListener)
        }
        refreshFromSystemClipboard()
    }

    fun refreshFromSystemClipboard() {
        val cm = clipboardManager ?: return
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return
        if (clip.itemCount <= 0) return

        val text = runCatching {
            clip.getItemAt(0)?.coerceToText(context)?.toString()
        }.getOrNull().orEmpty()

        if (text.isBlank()) return

        val isSensitive = isClipSensitive(clip.description)
        addOrPromoteEntry(text = text, isSensitive = isSensitive)
    }

    fun addOrPromoteEntry(text: String, isSensitive: Boolean = false) {
        if (text.isBlank()) return
        _entries.update { current ->
            val existing = current.firstOrNull { it.text == text }
            val updatedEntry = if (existing != null) {
                existing.copy(
                    isSensitive = isSensitive,
                    timestampMs = System.currentTimeMillis(),
                )
            } else {
                ClipboardEntry(
                    id = nextId.getAndIncrement(),
                    text = text,
                    isPinned = false,
                    isSensitive = isSensitive,
                )
            }
            val remaining = current.filterNot { it.text == text }
            val combined = listOf(updatedEntry) + remaining
            val pinned = combined.filter { it.isPinned }
            val unpinned = combined.filterNot { it.isPinned }.take(MAX_UNPINNED_ITEMS)
            (pinned + unpinned).sortedWith(
                compareByDescending<ClipboardEntry> { it.isPinned }
                    .thenByDescending { it.timestampMs }
            )
        }
    }

    fun togglePin(id: Long) {
        _entries.update { current ->
            current.map { item ->
                if (item.id == id) item.copy(isPinned = !item.isPinned) else item
            }.sortedWith(
                compareByDescending<ClipboardEntry> { it.isPinned }
                    .thenByDescending { it.timestampMs }
            )
        }
    }

    fun removeEntry(id: Long) {
        _entries.update { current -> current.filterNot { it.id == id } }
    }

    fun clearUnpinned() {
        _entries.update { current -> current.filter { it.isPinned } }
    }

    companion object {
        private const val MAX_UNPINNED_ITEMS = 16

        private fun isClipSensitive(description: ClipDescription?): Boolean {
            if (description == null) return false
            val extras = description.extras ?: return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false)
            } else {
                extras.getBoolean("android.content.extra.IS_SENSITIVE", false)
            }
        }
    }
}
